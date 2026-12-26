package app.nutrifood.data

import android.content.Context

/**
 * Compte Open Food Facts de l'utilisateur, pour ajouter des produits. Le mot de passe est chiffré par une
 * clé du Keystore d'Android (elle ne quitte jamais le téléphone), jamais gardé en clair.
 */
class OffAccount(context: Context) {
    private val sp = context.getSharedPreferences("off-compte", Context.MODE_PRIVATE)
    private val vault = Vault("nutrifood-off")

    val user: String? get() = sp.getString("utilisateur", null)

    val password: String? get() = vault.open(sp.getString("mdp", null))

    fun save(user: String, password: String) = sp.edit().putString("utilisateur", user.trim()).putString("mdp", vault.seal(password)).apply()

    fun forget() = sp.edit().clear().apply()
}
