package app.nutrifood.data

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.runtime.mutableStateListOf
import androidx.core.app.NotificationCompat
import app.nutrifood.MainActivity
import app.nutrifood.R

/** Un minuteur lancé depuis une étape de recette. */
class CookTimer(val id: Int, val label: String, val end: Long) {
    /** Secondes restantes (arrondies au-dessus : « 10 min » s'affiche au départ, 0 quand ça sonne). */
    val left: Int get() = ((end - System.currentTimeMillis() + 999) / 1000).toInt().coerceAtLeast(0)
}

/**
 * Minuteurs du mode cuisine. Android les fait sonner à l'heure (alarme exacte) : on peut quitter la recette,
 * changer d'appli ou éteindre l'écran, et rien ne tourne pendant l'attente.
 */
class CookTimers(private val context: Context) {
    val running = mutableStateListOf<CookTimer>()
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private var next = (System.currentTimeMillis() / 1000 % 1_000_000).toInt() * 100

    fun start(step: String, recipe: String, seconds: Int) {
        val t = CookTimer(next++, step, System.currentTimeMillis() + seconds * 1000L)
        running += t
        val i = pending(t.id, "$step · $recipe")
        runCatching { alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t.end, i) }
            .onFailure { alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t.end, i) }
    }

    fun stop(t: CookTimer) {
        running.remove(t)
        alarms.cancel(pending(t.id, ""))
        context.getSystemService(NotificationManager::class.java).cancel(t.id)
    }

    private fun pending(id: Int, text: String) = PendingIntent.getBroadcast(context, id,
        Intent(context, CookTimerReceiver::class.java).putExtra("id", id).putExtra("texte", text),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

/** L'heure d'un minuteur : notification avec la sonnerie d'alarme (ou la sonnerie seule si les notifications sont refusées). */
class CookTimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val waves = longArrayOf(0, 500, 300, 500, 300, 500)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Minuteurs de cuisine", NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(sound, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            enableVibration(true); vibrationPattern = waves
        })
        if (!nm.areNotificationsEnabled()) {
            runCatching {
                context.getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createWaveform(waves, -1))
                RingtoneManager.getRingtone(context.applicationContext, sound)?.play()
            }
            return
        }
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        nm.notify(intent.getIntExtra("id", 1), NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_timer).setContentTitle("Minuteur terminé").setContentText(intent.getStringExtra("texte"))
            .setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open).setAutoCancel(true).build())
    }

    private companion object { const val CHANNEL = "minuteurs" }
}
