package app.nutrifood.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Compte Open Food Facts de l'utilisateur, pour ajouter des produits. Le mot de passe est chiffré par une
 * clé du Keystore d'Android (elle ne quitte jamais le téléphone), jamais gardé en clair.
 */
class OffAccount(context: Context) {
    private val sp = context.getSharedPreferences("off-compte", Context.MODE_PRIVATE)
    private val alias = "nutrifood-off"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        return gen.generateKey()
    }

    val user: String? get() = sp.getString("utilisateur", null)

    val password: String?
        get() = runCatching {
            val blob = Base64.decode(sp.getString("mdp", null) ?: return null, Base64.NO_WRAP)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, blob.copyOfRange(0, 12)))
            String(c.doFinal(blob, 12, blob.size - 12))
        }.getOrNull()

    fun save(user: String, password: String) {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        sp.edit().putString("utilisateur", user.trim()).putString("mdp", Base64.encodeToString(c.iv + c.doFinal(password.toByteArray()), Base64.NO_WRAP)).apply()
    }

    fun forget() = sp.edit().clear().apply()
}
