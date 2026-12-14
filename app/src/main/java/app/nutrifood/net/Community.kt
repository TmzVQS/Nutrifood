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
import java.util.UUID

/**
 * Recettes partagées entre utilisateurs, sur Supabase (offre gratuite) : comptes e-mail + pseudo, recettes en JSON,
 * photos compressées (~150 Ko). Schéma et règles d'accès : tools/supabase/schema.sql. Sans adresse de projet
 * (gradle.properties : nutrifoodSupabaseUrl / nutrifoodSupabaseKey), la fonction est simplement absente.
 */
class Community(context: Context) {
    private val base = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val key = BuildConfig.SUPABASE_KEY
    private val prefs = context.getSharedPreferences("community", Context.MODE_PRIVATE)
    private val resolver = context.contentResolver

    val available: Boolean get() = base.startsWith("https://") && key.isNotBlank()

    data class Account(val id: String, val email: String, val pseudo: String)
    data class Shared(val id: String, val author: String, val pseudo: String, val recipe: Recipe, val photo: String?, val mine: Boolean)

    val account: Account?
        get() = prefs.getString("uid", null)?.let { Account(it, prefs.getString("email", "")!!, prefs.getString("pseudo", "")!!) }

    // ------------------------------------------------------------------ Comptes

    /** Crée le compte. Renvoie false si Supabase demande d'abord de confirmer l'adresse (lien reçu par e-mail). */
    suspend fun signUp(email: String, password: String, pseudo: String): Boolean = io {
        require(Regex("""^[\p{L}\p{N}_.\- ]{3,24}$""").matches(pseudo)) { "Pseudo : 3 à 24 lettres, chiffres, espace, _ . -" }
        if (pseudoTaken(pseudo)) throw IOException("Ce pseudo est déjà pris.")
        val r = call("POST", "/auth/v1/signup", JSONObject().put("email", email).put("password", password).put("data", JSONObject().put("pseudo", pseudo)), auth = false)
        if (r.optString("access_token").isEmpty()) false else { session(r); true }
    }

    suspend fun signIn(email: String, password: String) = io {
        session(call("POST", "/auth/v1/token?grant_type=password", JSONObject().put("email", email).put("password", password), auth = false))
    }

    fun signOut() = prefs.edit().clear().apply()

    private fun pseudoTaken(p: String): Boolean =
        JSONArray(raw("GET", "/rest/v1/profiles?select=id&pseudo=ilike.${enc(p)}", null, auth = false)).length() > 0

    private fun session(r: JSONObject) {
        val user = r.getJSONObject("user")
        val uid = user.getString("id")
        prefs.edit().putString("access", r.getString("access_token")).putString("refresh", r.getString("refresh_token"))
            .putLong("expires", System.currentTimeMillis() / 1000 + r.optLong("expires_in", 3600) - 60)
            .putString("uid", uid).putString("email", user.optString("email")).apply()
        // Le profil (pseudo) est créé à la première connexion, avec le pseudo choisi à l'inscription
        val existing = JSONArray(raw("GET", "/rest/v1/profiles?select=pseudo&id=eq.$uid", null))
        val pseudo = if (existing.length() > 0) existing.getJSONObject(0).getString("pseudo") else {
            val p = user.optJSONObject("user_metadata")?.optString("pseudo").orEmpty().ifBlank { "cuisinier-" + uid.take(6) }
            raw("POST", "/rest/v1/profiles", JSONObject().put("id", uid).put("pseudo", p).toString()); p
        }
        prefs.edit().putString("pseudo", pseudo).apply()
    }

    private fun token(): String? {
        val access = prefs.getString("access", null) ?: return null
        if (System.currentTimeMillis() / 1000 < prefs.getLong("expires", 0)) return access
        val r = runCatching { call("POST", "/auth/v1/token?grant_type=refresh_token", JSONObject().put("refresh_token", prefs.getString("refresh", "")), auth = false) }
            .getOrElse { signOut(); throw IOException("Session expirée : reconnecte-toi.") }
        prefs.edit().putString("access", r.getString("access_token")).putString("refresh", r.getString("refresh_token"))
            .putLong("expires", System.currentTimeMillis() / 1000 + r.optLong("expires_in", 3600) - 60).apply()
        return r.getString("access_token")
    }

    // ------------------------------------------------------------------ Recettes

    suspend fun list(query: String = "", offset: Int = 0): List<Shared> = io {
        val q = query.trim().takeIf { it.length >= 2 }?.let { "&title=ilike.${enc("*$it*")}" }.orEmpty()
        val arr = JSONArray(raw("GET", "/rest/v1/recipes?select=id,author,pseudo,data,photo&order=created_at.desc&limit=30&offset=$offset$q", null, auth = token() != null))
        val me = account?.id
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            runCatching {
                val photo = o.optString("photo").takeIf { it.startsWith("https://") }
                val r = RecipeJson.decode(o.getJSONObject("data")).copy(id = "c-" + o.getString("id"), image = photo, own = false, source = "Partagée par ${o.getString("pseudo")}")
                Shared(o.getString("id"), o.getString("author"), o.getString("pseudo"), r, photo, o.getString("author") == me)
            }.getOrNull()
        }
    }

    /** Publie une de ses recettes, avec une photo facultative (réduite à 1080 px, JPEG). */
    suspend fun publish(recipe: Recipe, photo: Uri?) = io {
        val me = account ?: throw IOException("Connecte-toi d'abord.")
        val url = photo?.let { uri ->
            val path = "${me.id}/${UUID.randomUUID()}.jpg"
            raw("POST", "/storage/v1/object/photos/$path", null, body = jpeg(uri).toRequestBody("image/jpeg".toMediaType()))
            "$base/storage/v1/object/public/photos/$path"
        }
        val data = RecipeJson.encode(recipe.copy(own = false, image = null, source = null)).apply { remove("own"); remove("src") }
        raw("POST", "/rest/v1/recipes", JSONObject().put("pseudo", me.pseudo).put("title", recipe.title).put("data", data).apply { url?.let { put("photo", it) } }.toString())
        Unit
    }

    suspend fun delete(id: String) = io { raw("DELETE", "/rest/v1/recipes?id=eq.$id", null); Unit }

    suspend fun report(id: String, reason: String) = io {
        raw("POST", "/rest/v1/reports", JSONObject().put("recipe", id).put("reason", reason.take(300)).toString()); Unit
    }

    // ------------------------------------------------------------------ Outils

    private fun jpeg(uri: Uri): ByteArray {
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
            if (out.size() < 200_000 || q <= 40) return out.toByteArray()
            q -= 15
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) {
        if (!available) throw IOException("Partage de recettes pas encore activé.")
        block()
    }

    private fun call(method: String, path: String, body: JSONObject?, auth: Boolean = true) = JSONObject(raw(method, path, body?.toString(), auth))

    private fun raw(method: String, path: String, json: String?, auth: Boolean = true, body: RequestBody? = null): String {
        val b = Request.Builder().url(base + path).header("apikey", key).header("User-Agent", Http.userAgent)
            .header("Authorization", "Bearer " + ((if (auth) token() else null) ?: key))
        if (path.startsWith("/rest/")) b.header("Prefer", "return=minimal")
        val payload = body ?: json?.toRequestBody("application/json".toMediaType())
        b.method(method, payload ?: if (method == "GET" || method == "DELETE") null else ByteArray(0).toRequestBody())
        Http.client.newCall(b.build()).execute().use { r ->
            val text = r.body.string()
            if (!r.isSuccessful) throw IOException(message(r.code, text))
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
            "Password should be" in m -> "Mot de passe trop court (6 caractères au moins)."
            "duplicate key" in m && "pseudo" in m -> "Ce pseudo est déjà pris."
            code == 429 -> "Trop de tentatives, réessaie dans un moment."
            else -> "Erreur du serveur ($code)" + (if (m.isNotBlank()) " : $m" else "")
        }
    }
}
