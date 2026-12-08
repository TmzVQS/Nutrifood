package app.nutrifood.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Ajouter à Open Food Facts un produit qu'il ne connaît pas (API d'écriture officielle) : fiche, valeurs
 * pour 100 g et photos. Il faut un compte Open Food Facts (gratuit) : les ajouts sont publics, signés de
 * son nom d'utilisateur, sous licence libre (ODbL).
 */
object OffContribute {
    private const val BASE = "https://world.openfoodfacts.org"

    /** Ce que l'utilisateur a rempli. Les valeurs sont pour 100 g (null : pas indiquée). */
    data class NewProduct(
        val barcode: String, val name: String, val brand: String, val quantity: String,
        val kcal: Double?, val fat: Double?, val saturated: Double?, val carbs: Double?, val sugars: Double?,
        val fiber: Double?, val proteins: Double?, val salt: Double?,
        /** Correction d'une fiche existante (et non un ajout). */
        val correction: Boolean = false,
    )

    class Rejected(message: String) : IOException(message)

    /** Champs envoyés pour la fiche (sans les identifiants). */
    fun fields(p: NewProduct): List<Pair<String, String>> {
        val out = mutableListOf("code" to p.barcode, "lang" to "fr", "product_name_fr" to p.name.trim(), "product_name" to p.name.trim(),
            "nutrition_data_per" to "100g", "comment" to if (p.correction) "Corrigé avec Nutrifood" else "Ajouté avec Nutrifood")
        if (p.brand.isNotBlank()) out += "brands" to p.brand.trim()
        if (p.quantity.isNotBlank()) out += "quantity" to p.quantity.trim()
        fun n(key: String, v: Double?, unit: String = "g") {
            if (v == null) return
            out += "nutriment_$key" to (if (v == Math.floor(v)) v.toLong().toString() else v.toString())
            out += "nutriment_${key}_unit" to unit
        }
        n("energy-kcal", p.kcal, "kcal"); n("fat", p.fat); n("saturated-fat", p.saturated); n("carbohydrates", p.carbs)
        n("sugars", p.sugars); n("fiber", p.fiber); n("proteins", p.proteins); n("salt", p.salt)
        return out
    }

    private val client by lazy { Http.client.newBuilder().writeTimeout(60, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build() }

    private fun check(text: String, ok: (JSONObject) -> Boolean) {
        val o = runCatching { JSONObject(text) }.getOrNull() ?: throw Rejected("Réponse inattendue d'Open Food Facts")
        if (!ok(o)) {
            val why = o.optString("status_verbose").ifBlank { o.optString("error") }
            throw Rejected(when {
                why.contains("password", true) || why.contains("user", true) -> "Nom d'utilisateur ou mot de passe Open Food Facts incorrect"
                why.isNotBlank() -> "Open Food Facts a refusé : $why"
                else -> "Open Food Facts a refusé l'envoi"
            })
        }
    }

    /** Envoie la fiche et ses valeurs nutritionnelles. */
    suspend fun saveProduct(p: NewProduct, user: String, password: String) = withContext(Dispatchers.IO) {
        val body = FormBody.Builder().apply {
            fields(p).forEach { (k, v) -> add(k, v) }
            add("user_id", user); add("password", password)
        }.build()
        client.newCall(Request.Builder().url("$BASE/cgi/product_jqm2.pl").header("User-Agent", Http.userAgent).post(body).build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            check(r.body.string()) { it.optInt("status") == 1 }
        }
    }

    /** Une photo : « front_fr » (le devant), « ingredients_fr » ou « nutrition_fr » (tableau). */
    suspend fun uploadPhoto(barcode: String, field: String, photo: File, user: String, password: String) = withContext(Dispatchers.IO) {
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("code", barcode).addFormDataPart("imagefield", field)
            .addFormDataPart("user_id", user).addFormDataPart("password", password)
            .addFormDataPart("imgupload_$field", "$field.jpg", photo.asRequestBody("image/jpeg".toMediaType()))
            .build()
        client.newCall(Request.Builder().url("$BASE/cgi/product_image_upload.pl").header("User-Agent", Http.userAgent).post(body).build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            // Une photo déjà connue (même image envoyée deux fois) n'est pas une erreur
            check(r.body.string()) { it.optString("status") == "status ok" || it.optString("error").contains("already", true) }
        }
    }
}
