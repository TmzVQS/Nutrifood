package app.nutrifood.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.nutrifood.NutrifoodApp

/**
 * Disponibilité habituelle des articles de la liste de courses, cherchée en arrière-plan dès qu'on
 * en ajoute (seulement si « Où faire mes courses ? » a déjà servi : une position est enregistrée).
 */
class ShopsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as NutrifoodApp
        if (app.shops.place == null) return Result.success()
        val items = app.db.shopping().filter { !it.checked }.map { it.text }
        return if (runCatching { app.shops.fetch(items) }.isSuccess) Result.success() else Result.retry()
    }

    companion object {
        fun enqueue(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork("disponibilite", ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<ShopsWorker>().setConstraints(Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build()).build())
        }
    }
}
