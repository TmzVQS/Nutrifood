package app.nutrifood.net

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import app.nutrifood.BuildConfig
import app.nutrifood.data.Recipe
import app.nutrifood.data.RecipeJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URLEncoder
import java.time.Instant
import java.time.OffsetDateTime
import java.util.UUID

/**
 * Comptes et recettes partagées entre utilisateurs, sur Supabase (offre gratuite) : comptes e-mail + pseudo, recettes,
 * jusqu'à 6 photos compressées (~150 Ko), j'aime, notes, commentaires, signalements. Schéma et règles d'accès :
 * tools/supabase/schema.sql. Sans adresse de projet (gradle.properties : nutrifoodSupabaseUrl / nutrifoodSupabaseKey),
 * la fonction est simplement absente.
 */
class Community(context: Context) {
    private val base = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val key = BuildConfig.SUPABASE_KEY
    private val prefs = context.getSharedPreferences("community", Context.MODE_PRIVATE)
    private val published = context.getSharedPreferences("community-published", Context.MODE_PRIVATE)   // id local -> id sur le serveur
    private val resolver = context.contentResolver
    private val vault = app.nutrifood.data.Vault("nutrifood-session")

    /** Jetons de connexion : chiffrés sur le téléphone, gardés en clair en mémoire seulement. */
    @Volatile private var tokens: Pair<String, String>? = null

    private fun tokens(): Pair<String, String>? {
        tokens?.let { return it }
        // Jusqu'à 2.3.0 : gardés en clair. Repris une fois, puis chiffrés
        val oldAccess = prefs.getString("access", null); val oldRefresh = prefs.getString("refresh", null)
        if (oldAccess != null && oldRefresh != null) keepTokens(oldAccess, oldRefresh, prefs.getLong("expires", 0))
        else tokens = (vault.open(prefs.getString("access2", null)) ?: return null) to (vault.open(prefs.getString("refresh2", null)) ?: return null)
        return tokens
    }

    private fun keepTokens(access: String, refresh: String, expires: Long) {
        prefs.edit().putString("access2", vault.seal(access)).putString("refresh2", vault.seal(refresh)).putLong("expires", expires)
            .remove("access").remove("refresh").apply()
        tokens = access to refresh
    }

    /** Refus du serveur, avec son code (les autres [IOException] : pas de réseau). */
    private class Refused(val code: Int, message: String) : IOException(message)

    companion object {
        /** Version des conditions d'utilisation (web/confidentialite.html), la même que public.terms_version() dans la base. */
        const val TERMS_VERSION = 1
        /** Longueur demandée pour un nouveau mot de passe (les anciens, plus courts, marchent toujours pour se connecter). */
        const val PASSWORD_MIN = 10
        val PSEUDO = Regex("^[\\p{L}\\p{N}_.\\- ]{3,24}$")
        private const val CARD = "id,author,pseudo,status,created_at,data,photos,likes,rating,ratings,comments,liked,my_stars"
    }

    // Version de test : un serveur Supabase local (http://127.0.0.1) est aussi accepté
    val available: Boolean get() = (base.startsWith("https://") || (BuildConfig.DEBUG && base.startsWith("http://127.0.0.1:"))) && key.isNotBlank()

    data class Account(val id: String, val email: String, val pseudo: String, val role: String, val terms: Int, val bannedUntil: String?, val banReason: String?) {
        val staff get() = role == "moderator" || role == "admin"
        val needsTerms get() = terms < TERMS_VERSION
        val banned get() = bannedUntil != null
    }
    data class Shared(
        val id: String, val author: String, val pseudo: String, val recipe: Recipe, val photos: List<String>, val mine: Boolean,
        val likes: Int, val rating: Double?, val ratings: Int, val comments: Int, val liked: Boolean, val myStars: Int?, val status: String, val at: String,
    ) { val photo get() = photos.firstOrNull() }
    data class Comment(val id: String, val author: String, val pseudo: String, val body: String, val status: String, val at: String, val edited: Boolean)
    data class Connection(val kind: String, val ip: String?, val client: String?, val userAgent: String?, val at: String)

    val account: Account?
        get() = prefs.getString("uid", null)?.let {
            Account(it, prefs.getString("email", "")!!, prefs.getString("pseudo", "")!!, prefs.getString("role", "user")!!, prefs.getInt("terms", 0),
                prefs.getString("banned", null), prefs.getString("banReason", null))
        }

    // ------------------------------------------------------------------ Comptes

    /** Crée le compte. Renvoie false si Supabase demande d'abord de confirmer l'adresse (lien reçu par e-mail). */
    suspend fun signUp(email: String, password: String, pseudo: String): Boolean = io {
        require(PSEUDO.matches(pseudo)) { "Pseudo : 3 à 24 lettres, chiffres, espace, _ . -" }
        if (pseudoTaken(pseudo)) throw IOException("Ce pseudo est déjà pris.")
        // Seulement les messageries reconnues (liste sur le serveur : allowed_email_domains), pas d'adresses jetables
        if (raw("POST", "/rest/v1/rpc/email_allowed", JSONObject().put("email", email.trim()).toString(), auth = false).trim() != "true")
            throw IOException("Adresse e-mail non acceptée : utilise une messagerie reconnue (Gmail, Outlook, iCloud, Proton, Orange…), pas une adresse jetable.")
        val meta = JSONObject().put("pseudo", pseudo).put("terms", TERMS_VERSION.toString())
        val r = call("POST", "/auth/v1/signup", JSONObject().put("email", email).put("password", password).put("data", meta), auth = false)
        if (r.optString("access_token").isEmpty()) false else { session(r, "signup"); true }
    }

    suspend fun signIn(email: String, password: String) = io {
        session(call("POST", "/auth/v1/token?grant_type=password", JSONObject().put("email", email).put("password", password), auth = false), "login")
    }

    /** Envoie le lien « mot de passe oublié ». */
    suspend fun resetPassword(email: String) = io { call("POST", "/auth/v1/recover", JSONObject().put("email", email), auth = false); Unit }

    /** Oublie la session sur ce téléphone. */
    private fun signOut() { tokens = null; prefs.edit().clear().apply() }

    /**
     * Se déconnecter : la session est aussi fermée sur le serveur (un jeton copié ne sert plus).
     * [everywhere] : tous les appareils ; échoue alors si le serveur n'a pas répondu, pour que l'utilisateur le sache.
     */
    suspend fun logout(everywhere: Boolean = false) {
        if (everywhere) io { raw("POST", "/auth/v1/logout?scope=global", null) }
        else kotlinx.coroutines.withTimeoutOrNull(4000) { runCatching { kotlinx.coroutines.runInterruptible(Dispatchers.IO) { raw("POST", "/auth/v1/logout?scope=local", null) } } }
        signOut()
    }

    private fun pseudoTaken(p: String): Boolean {
        val arr = JSONArray(raw("GET", "/rest/v1/profiles?select=id&pseudo=ilike.${enc(p.replace(Regex("[%_*]"), ""))}", null, auth = false))
        return (0 until arr.length()).any { arr.getJSONObject(it).getString("id") != account?.id }
    }

    private fun session(r: JSONObject, kind: String) {
        val user = r.getJSONObject("user")
        keepTokens(r.getString("access_token"), r.getString("refresh_token"), System.currentTimeMillis() / 1000 + r.optLong("expires_in", 3600) - 60)
        prefs.edit().putString("uid", user.getString("id")).putString("email", user.optString("email")).apply()
        loadProfile()
        // Connexion notée sur le serveur (IP lue par le serveur : sécurité, gardée 12 mois)
        // En arrière-plan : la connexion n'attend pas cet envoi
        Thread { runCatching { rpc("note_connexion", JSONObject().put("kind", kind).put("client", "android")) } }.start()
    }

    /** Relit mon profil (pseudo, rôle, conditions acceptées, suspension). Le profil est créé par le serveur à l'inscription. */
    private fun loadProfile() {
        val uid = prefs.getString("uid", null) ?: return
        var arr = JSONArray(rpc("my_profile", JSONObject()))
        if (arr.length() == 0) {
            raw("POST", "/rest/v1/profiles", JSONObject().put("id", uid).put("pseudo", "cuisinier-" + uid.take(6)).toString())
            arr = JSONArray(rpc("my_profile", JSONObject()))
        }
        val p = arr.getJSONObject(0)
        val until = p.str("banned_until")?.takeIf { runCatching { OffsetDateTime.parse(it).toInstant() > Instant.now() }.getOrDefault(true) }
        prefs.edit().putString("pseudo", p.getString("pseudo")).putString("role", p.optString("role", "user"))
            .putInt("terms", if (p.isNull("terms_version")) 0 else p.getInt("terms_version"))
            .putString("banned", until).putString("banReason", if (until != null) p.str("ban_reason") else null).apply()
    }

    /** À l'ouverture de l'appli : profil à jour, visite notée (au plus une fois par heure, décidé par le serveur). */
    suspend fun opened() {
        if (!available || account == null) return
        runCatching { io { loadProfile(); rpc("note_connexion", JSONObject().put("kind", "open").put("client", "android")) } }
    }

    suspend fun acceptTerms() = io { rpc("accept_terms", JSONObject()); loadProfile() }

    suspend fun setPseudo(pseudo: String) = io {
        val p = pseudo.trim()
        require(PSEUDO.matches(p)) { "Pseudo : 3 à 24 lettres, chiffres, espace, _ . -" }
        if (pseudoTaken(p)) throw IOException("Ce pseudo est déjà pris.")
        raw("PATCH", "/rest/v1/profiles?id=eq.${account!!.id}", JSONObject().put("pseudo", p).toString())
        loadProfile()
    }

    /** Mes dernières connexions (date, IP, appareil). */
    suspend fun myConnections(): List<Connection> = io {
        val arr = JSONArray(raw("GET", "/rest/v1/login_events?select=kind,ip,client,user_agent,created_at&order=created_at.desc&limit=20", null))
        (0 until arr.length()).map { arr.getJSONObject(it).run { Connection(getString("kind"), str("ip"), str("client"), str("user_agent"), getString("created_at")) } }
    }

    /** Supprime le compte : photos, puis le compte (profil, recettes, j'aime, notes, commentaires, données partent avec lui). */
    suspend fun deleteAccount() = io {
        val me = account ?: return@io
        runCatching {
            val files = JSONArray(raw("POST", "/storage/v1/object/list/photos", JSONObject().put("prefix", me.id).put("limit", 1000).toString()))
            val names = (0 until files.length()).map { files.getJSONObject(it).getString("name") }
            // Les photos proposées et acceptées restent : elles illustrent des recettes de tout le monde
            val kept = mutableSetOf<String>()
            if (names.any { it.startsWith("sugg-") }) {
                val o = JSONArray(raw("GET", "/rest/v1/base_overrides?select=photo", null, auth = false))
                for (k in 0 until o.length()) o.getJSONObject(k).str("photo")?.let { kept += it }
                val p = JSONArray(raw("GET", "/rest/v1/recipe_photos?select=path&path=like.${me.id}/sugg-*", null))
                for (k in 0 until p.length()) kept += p.getJSONObject(k).getString("path")
            }
            val gone = names.map { "${me.id}/$it" }.filter { it !in kept }
            if (gone.isNotEmpty()) raw("DELETE", "/storage/v1/object/photos", JSONObject().put("prefixes", JSONArray(gone)).toString())
        }
        rpc("delete_my_account", JSONObject())
        published.edit().clear().apply()
        signOut()
    }

    /** Une seule demande à la fois : réutiliser un jeton de renouvellement ferait fermer la session par le serveur. */
    @Synchronized
    private fun token(): String? {
        val (access, refresh) = tokens() ?: return null
        if (System.currentTimeMillis() / 1000 < prefs.getLong("expires", 0)) return access
        val r = try { call("POST", "/auth/v1/token?grant_type=refresh_token", JSONObject().put("refresh_token", refresh), auth = false) } catch (e: Refused) {
            // Hors ligne ou serveur en panne : on reste connecté ; seul un vrai refus ferme la session
            if (e.code !in setOf(400, 401, 403)) throw e
            signOut(); throw IOException("Session expirée : reconnecte-toi.")
        }
        keepTokens(r.getString("access_token"), r.getString("refresh_token"), System.currentTimeMillis() / 1000 + r.optLong("expires_in", 3600) - 60)
        return r.getString("access_token")
    }

    // ------------------------------------------------------------------ Recettes

    enum class Sort(val label: String) { RECENT("Récentes"), POPULAR("Populaires"), RATED("Top notes"), MINE("Miennes") }

    suspend fun list(query: String = "", sort: Sort = Sort.RECENT, offset: Int = 0): List<Shared> = io {
        val me = account?.id
        val sb = StringBuilder("/rest/v1/recipe_cards?select=$CARD&limit=30&offset=$offset")
        sb.append(if (sort == Sort.MINE && me != null) "&author=eq.$me" else "&status=eq.published")
        query.trim().takeIf { it.length >= 2 }?.let { sb.append("&search=wfts(fr).").append(enc(it)) }
        sb.append(when (sort) {
            Sort.POPULAR -> "&order=likes.desc,created_at.desc"
            Sort.RATED -> "&order=rating.desc.nullslast,ratings.desc,created_at.desc"
            else -> "&order=created_at.desc"
        })
        val arr = JSONArray(raw("GET", sb.toString(), null, auth = token() != null))
        (0 until arr.length()).mapNotNull { runCatching { card(arr.getJSONObject(it), me) }.getOrNull() }
    }

    private fun card(o: JSONObject, me: String?): Shared {
        val paths = o.optJSONArray("photos")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
        val photos = paths.map { "$base/storage/v1/object/public/photos/$it" }
        val pseudo = o.getString("pseudo")
        val r = RecipeJson.decode(o.getJSONObject("data")).copy(id = "c-" + o.getString("id"), image = photos.firstOrNull(), own = false, source = "Partagée par $pseudo")
        return Shared(o.getString("id"), o.getString("author"), pseudo, r, photos, o.getString("author") == me,
            o.optInt("likes"), if (o.isNull("rating")) null else o.optDouble("rating"), o.optInt("ratings"), o.optInt("comments"),
            o.optBoolean("liked"), if (o.isNull("my_stars")) null else o.optInt("my_stars"), o.optString("status", "published"), o.optString("created_at"))
    }

    /** Id sur le serveur d'une de mes recettes déjà publiée depuis cet appareil. */
    fun publishedId(localId: String): String? = published.getString(localId, null)

    /** Publie (ou met à jour) une de mes recettes, avec jusqu'à 6 photos (réduites à 1080 px, JPEG). */
    suspend fun publish(recipe: Recipe, photos: List<Uri>, draft: Boolean = false): String = io {
        val me = account ?: throw IOException("Connecte-toi d'abord.")
        val data = RecipeJson.encode(recipe.copy(own = false, image = null, source = null)).apply { remove("own"); remove("src"); remove("id") }
        var id = publishedId(recipe.id)
        if (id != null && JSONArray(raw("GET", "/rest/v1/recipes?select=id&id=eq.$id", null)).length() == 0) id = null
        if (id != null) rpc("update_recipe", JSONObject().put("recipe_id", id).put("data", data).put("draft", draft))
        else {
            id = rpc("publish_recipe", JSONObject().put("data", data).put("draft", draft)).trim().trim('"')
            published.edit().putString(recipe.id, id).apply()
        }
        if (photos.isNotEmpty()) {
            val last = JSONArray(raw("GET", "/rest/v1/recipe_photos?select=position&recipe=eq.$id&order=position.desc&limit=1", null))
            var pos = if (last.length() > 0) last.getJSONObject(0).getInt("position") + 1 else 0
            for (uri in photos.take(6)) {
                val (bytes, w, h) = jpeg(uri)
                val path = "${me.id}/${UUID.randomUUID()}.jpg"
                raw("POST", "/storage/v1/object/photos/$path", null, body = bytes.toRequestBody("image/jpeg".toMediaType()))
                raw("POST", "/rest/v1/recipe_photos", JSONObject().put("recipe", id).put("path", path).put("position", pos++).put("width", w).put("height", h).toString())
            }
        }
        id
    }

    // ------------------------------------------------------------------ Propositions de correction

    /** Corrections acceptées des recettes de base (lisibles sans compte), avec l'adresse complète des photos. */
    suspend fun overrides(): JSONArray = io {
        val a = JSONArray(raw("GET", "/rest/v1/base_overrides?select=recipe,data,photo", null, auth = false))
        for (i in 0 until a.length()) a.getJSONObject(i).let { o ->
            o.str("photo")?.let { p -> o.put("photo", if (p.startsWith("http")) p else "$base/storage/v1/object/public/photos/$p") }
        }
        a
    }

    /** Propose une correction : [data] (champs t, d, i, s, tip au format de l'appli) ou une [photo], pour une recette de base ou partagée. */
    suspend fun suggest(recipeId: String, data: JSONObject?, photo: Uri?, note: String) = io {
        val me = account ?: throw IOException("Connecte-toi d'abord.")
        val o = JSONObject()
        if (recipeId.startsWith("c-")) o.put("recipe", recipeId.removePrefix("c-")) else o.put("base_recipe", recipeId)
        var path: String? = null
        if (photo != null) {
            val (bytes, _, _) = jpeg(photo)
            path = "${me.id}/sugg-${UUID.randomUUID()}.jpg"
            raw("POST", "/storage/v1/object/photos/$path", null, body = bytes.toRequestBody("image/jpeg".toMediaType()))
            o.put("kind", "photo").put("photo", path)
        } else o.put("kind", "text").put("data", data ?: throw IOException("Rien à proposer."))
        note.trim().take(500).ifBlank { null }?.let { o.put("note", it) }
        try { raw("POST", "/rest/v1/suggestions", o.toString()) } catch (e: IOException) {
            path?.let { runCatching { raw("DELETE", "/storage/v1/object/photos", JSONObject().put("prefixes", JSONArray().put(it)).toString()) } }
            throw e
        }
        Unit
    }

    /** Retire une recette publiée (et ses photos). */
    suspend fun delete(id: String) = io {
        val ph = runCatching { JSONArray(raw("GET", "/rest/v1/recipe_photos?select=path&recipe=eq.$id", null)) }.getOrDefault(JSONArray())
        raw("DELETE", "/rest/v1/recipes?id=eq.$id", null)
        if (ph.length() > 0) runCatching {
            raw("DELETE", "/storage/v1/object/photos", JSONObject().put("prefixes", JSONArray((0 until ph.length()).map { ph.getJSONObject(it).getString("path") })).toString())
        }
        published.all.filterValues { it == id }.keys.forEach { published.edit().remove(it).apply() }
    }

    // ------------------------------------------------------------------ J'aime, notes, commentaires, signalements

    suspend fun like(id: String, on: Boolean) = io {
        if (on) runCatching { raw("POST", "/rest/v1/recipe_likes", JSONObject().put("recipe", id).toString()) }.onFailure { if (it.message != "Déjà fait.") throw it }
        else raw("DELETE", "/rest/v1/recipe_likes?recipe=eq.$id&user_id=eq.${account!!.id}", null)
        Unit
    }

    suspend fun rate(id: String, stars: Int?) = io {
        if (stars != null) raw("POST", "/rest/v1/recipe_ratings?on_conflict=recipe,user_id",
            JSONObject().put("recipe", id).put("user_id", account!!.id).put("stars", stars).toString(), prefer = "resolution=merge-duplicates,return=minimal")
        else raw("DELETE", "/rest/v1/recipe_ratings?recipe=eq.$id&user_id=eq.${account!!.id}", null)
        Unit
    }

    suspend fun comments(id: String): List<Comment> = io {
        val arr = JSONArray(raw("GET", "/rest/v1/comment_cards?select=id,author,pseudo,body,status,created_at,updated_at&recipe=eq.$id&order=created_at.asc&limit=200", null, auth = token() != null))
        (0 until arr.length()).map {
            arr.getJSONObject(it).run {
                Comment(getString("id"), getString("author"), getString("pseudo"), getString("body"), getString("status"), getString("created_at"), getString("updated_at") > getString("created_at"))
            }
        }
    }

    suspend fun comment(id: String, body: String) = io { raw("POST", "/rest/v1/recipe_comments", JSONObject().put("recipe", id).put("body", body.trim().take(1000)).toString()); Unit }
    suspend fun deleteComment(commentId: String) = io { raw("DELETE", "/rest/v1/recipe_comments?id=eq.$commentId", null); Unit }

    /** Signale une recette ou un commentaire (3 signalements : masqué en attendant la modération). */
    suspend fun report(id: String, reason: String, comment: Boolean = false) = io {
        runCatching { raw("POST", "/rest/v1/reports", JSONObject().put(if (comment) "comment" else "recipe", id).put("reason", reason.take(300)).toString()) }
            .onFailure { if (it.message != "Déjà fait.") throw it }
        Unit
    }

    /** Modération (modérateurs et administrateur) : « hide », « restore » ou « remove » une recette ou un commentaire. */
    suspend fun moderate(type: String, id: String, action: String) = io {
        rpc("moderate", JSONObject().put("target_type", type).put("target_id", id).put("action", action)); Unit
    }

    // ------------------------------------------------------------------ Mes données (facultatif, voir data/Sync.kt)

    data class UserData(val updatedAt: String, val device: String?, val data: JSONObject?)

    /** Ma copie sur le serveur (sans le contenu si [withData] est faux), ou null s'il n'y en a pas. */
    suspend fun userData(withData: Boolean): UserData? = io {
        val me = account ?: return@io null
        val arr = JSONArray(raw("GET", "/rest/v1/user_data?select=${if (withData) "data," else ""}updated_at,device&id=eq.${me.id}", null))
        if (arr.length() == 0) null else arr.getJSONObject(0).run { UserData(getString("updated_at"), str("device"), optJSONObject("data")) }
    }

    /** Remplace ma copie sur le serveur ; renvoie sa date (serveur). */
    suspend fun pushUserData(data: JSONObject, device: String): String = io {
        val me = account ?: throw IOException("Connecte-toi d'abord.")
        val body = JSONObject().put("id", me.id).put("data", data).put("device", device).put("updated_at", Instant.now().toString())
        val arr = JSONArray(raw("POST", "/rest/v1/user_data?on_conflict=id&select=updated_at", body.toString(), prefer = "resolution=merge-duplicates,return=representation"))
        arr.optJSONObject(0)?.optString("updated_at") ?: Instant.now().toString()
    }

    suspend fun eraseUserData() = io {
        val me = account ?: return@io
        raw("DELETE", "/rest/v1/user_data?id=eq.${me.id}", null)
        raw("DELETE", "/rest/v1/user_data_history?user_id=eq.${me.id}", null)
        Unit
    }

    // ------------------------------------------------------------------ Outils

    private fun jpeg(uri: Uri): Triple<ByteArray, Int, Int> {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1080) sample *= 2
        val bmp = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
            ?: throw IOException("Photo illisible")
        val scale = 1080f / maxOf(bmp.width, bmp.height)
        val img = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
        var q = 85
        while (true) {
            val out = ByteArrayOutputStream(); img.compress(Bitmap.CompressFormat.JPEG, q, out)
            if (out.size() < 200_000 || q <= 40) return Triple(out.toByteArray(), img.width, img.height)
            q -= 15
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun JSONObject.str(k: String): String? = if (isNull(k)) null else optString(k).ifBlank { null }
    private fun rpc(name: String, args: JSONObject) = raw("POST", "/rest/v1/rpc/$name", args.toString())

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) {
        if (!available) throw IOException("Partage de recettes pas encore activé.")
        block()
    }

    private fun call(method: String, path: String, body: JSONObject?, auth: Boolean = true) = JSONObject(raw(method, path, body?.toString(), auth))

    private fun raw(method: String, path: String, json: String?, auth: Boolean = true, body: RequestBody? = null, prefer: String? = null, retried: Boolean = false): String {
        val tok = if (auth) token() else null
        val b = Request.Builder().url(base + path).header("apikey", key).header("User-Agent", Http.userAgent)
            .header("Authorization", "Bearer " + (tok ?: key))
        if (prefer != null) b.header("Prefer", prefer)
        else if (path.startsWith("/rest/") && method != "GET" && "/rpc/" !in path) b.header("Prefer", "return=minimal")
        val payload = body ?: json?.toRequestBody("application/json".toMediaType())
        b.method(method, payload ?: if (method == "GET" || method == "DELETE") null else ByteArray(0).toRequestBody())
        Http.client.newCall(b.build()).execute().use { r ->
            val text = r.body.string()
            // Jeton refusé (mot de passe changé ailleurs, session fermée) : on renouvelle une fois, sinon on déconnecte proprement
            if (r.code == 401 && tok != null) {
                if (!retried) { prefs.edit().putLong("expires", 0).apply(); return raw(method, path, json, auth, body, prefer, retried = true) }
                signOut(); throw IOException("Session expirée : reconnecte-toi.")
            }
            if (!r.isSuccessful && auth && tok == null && (r.code == 401 || "permission denied" in text)) throw IOException("Connecte-toi d'abord.")
            if (!r.isSuccessful) throw Refused(r.code, message(r.code, text))
            return text.ifBlank { "{}" }
        }
    }

    private fun message(code: Int, text: String): String {
        val o = runCatching { JSONObject(text) }.getOrNull()
        val m = (o?.optString("msg")?.ifBlank { null } ?: o?.optString("error_description")?.ifBlank { null } ?: o?.optString("message")).orEmpty()
        return when {
            "Invalid login" in m -> "E-mail ou mot de passe incorrect."
            "already registered" in m -> "Un compte existe déjà avec cet e-mail."
            "Email not confirmed" in m -> "Confirme d'abord ton adresse (lien reçu par e-mail)."
            "Password should be" in m -> "Mot de passe trop court ou trop simple ($PASSWORD_MIN caractères au moins)."
            "duplicate key" in m && "pseudo" in m -> "Ce pseudo est déjà pris."
            "duplicate key" in m -> "Déjà fait."
            code == 401 || "permission denied" in m -> "Connexion expirée : reconnecte-toi."
            "row-level security" in m -> when {
                account?.needsTerms == true -> "Accepte d'abord les conditions d'utilisation : Mon compte › « J'accepte »."
                account?.banned == true -> "Ton compte est suspendu : tu ne peux pas faire ça pour le moment."
                else -> "Action refusée : ce contenu n'est pas à toi."
            }
            "Réservé" in m || "non acceptée" in m -> m
            code == 429 -> "Trop de tentatives, réessaie dans un moment."
            else -> "Erreur du serveur ($code)" + (if (m.isNotBlank()) " : $m" else "")
        }
    }
}
