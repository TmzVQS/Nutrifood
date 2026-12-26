package app.nutrifood.data

import android.content.Context
import android.os.Build
import app.nutrifood.net.Community
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/**
 * Mes données sur mon compte (facultatif), comme sur le site : une copie de tout (format du fichier de sauvegarde)
 * est envoyée après chaque changement, et reprise à l'ouverture si elle a changé ailleurs (autre appareil, site).
 * La plus récente gagne ; l'état remplacé reste dans l'appli (avant-restauration.json). Arrêtable, effaçable.
 */
class Sync(private val context: Context, private val community: Community, private val backup: Backup) {
    private val prefs = context.getSharedPreferences("synchro", Context.MODE_PRIVATE)
    val device = "Android (${Build.MODEL})".take(60)

    init {
        // Choix fait avant que le compte soit noté (jusqu'à 2.3.0) : celui connecté maintenant
        if (prefs.getBoolean("on", false) && !prefs.contains("uid")) community.account?.let { prefs.edit().putString("uid", it.id).apply() }
    }

    /** Actif seulement pour le compte qui l'a choisi : jamais envoyer les données de quelqu'un sur le compte d'un autre. */
    val on: Boolean get() = prefs.getBoolean("on", false) && community.account?.let { it.id == prefs.getString("uid", null) } == true
    /** Date (serveur) de la dernière copie connue de cet appareil. */
    val last: String? get() = prefs.getString("stamp", null)
    val dirty: Boolean get() = prefs.getBoolean("dirty", false)
    var lastError: String? = null; private set
    @Volatile var applying = false; private set

    fun markDirty() { if (on && !applying) prefs.edit().putBoolean("dirty", true).apply() }

    /** Envoie la copie de cet appareil (remplace celle du serveur). */
    suspend fun push() {
        if (!on) return
        runCatching {
            val data = withContext(Dispatchers.IO) { JSONObject(backup.export()) }
            community.pushUserData(data, device) to fingerprint(data)
        }.onSuccess { (stamp, f) -> prefs.edit().putString("stamp", stamp).putInt("empreinte", f).putBoolean("dirty", false).apply(); lastError = null }
            .onFailure { lastError = it.message }
    }

    /** Contenu de la copie, sans la date à laquelle elle a été faite. */
    private fun fingerprint(o: JSONObject): Int { val date = o.remove("date"); return o.toString().hashCode().also { o.put("date", date) } }

    /** En quittant l'appli : envoie la copie seulement si quelque chose a changé depuis le dernier envoi. */
    suspend fun pushIfChanged() {
        if (!on) return
        val same = !dirty && withContext(Dispatchers.IO) { runCatching { fingerprint(JSONObject(backup.export())) == prefs.getInt("empreinte", 0) }.getOrDefault(false) }
        if (!same) push()
    }

    /** Reprend la copie du serveur si elle a changé ailleurs ; sinon envoie ce qui attend. Renvoie true si les données ont été remplacées. */
    suspend fun pull(): Boolean {
        if (!on) return false
        val r = runCatching { community.userData(false) }.getOrElse { lastError = it.message; return false }
        if (r == null) { push(); return false }
        val stamp = last
        if (!changedElsewhere(r.updatedAt, stamp)) { if (dirty) push(); return false }
        val full = community.userData(true) ?: return false
        apply(full)
        return true
    }

    companion object {
        /**
         * La copie du serveur a-t-elle été changée par un autre appareil ? Égalité avec la dernière date connue, pas ordre :
         * la date vient de l'horloge de l'appareil qui envoie, et un téléphone en retard enverrait une date « plus ancienne ».
         */
        fun changedElsewhere(server: String, known: String?): Boolean = known == null || server != known
    }

    private suspend fun apply(r: Community.UserData) {
        applying = true
        try { withContext(Dispatchers.IO) { backup.restore(BackupFormat.decode(r.data!!.toString())) } } finally { applying = false }
        prefs.edit().putString("stamp", r.updatedAt).putBoolean("dirty", false).apply()
    }

    /** Active l'envoi. S'il existe déjà une copie sur le serveur, la renvoie pour demander laquelle garder (puis [choose]). */
    suspend fun enable(): Community.UserData? {
        val r = community.userData(false)
        prefs.edit().putBoolean("on", true).putString("uid", community.account?.id).remove("stamp").putBoolean("dirty", false).apply()
        if (r != null) return r
        push(); return null
    }

    suspend fun choose(server: Boolean) {
        if (server) community.userData(true)?.let { apply(it) } else push()
    }

    fun disable() = prefs.edit().clear().apply()

    /** Efface mes données du serveur (et leurs versions précédentes), et arrête l'envoi. */
    suspend fun erase() { community.eraseUserData(); disable() }

    /** L'état remplacé par la dernière reprise, gardé au cas où. */
    val undoFile get() = File(context.filesDir, "avant-restauration.json")
}
