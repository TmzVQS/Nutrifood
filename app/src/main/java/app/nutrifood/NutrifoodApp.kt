package app.nutrifood

import android.app.Application
import okio.Path.Companion.toPath
import kotlinx.coroutines.launch
import app.nutrifood.ai.MealVision
import app.nutrifood.data.Db
import app.nutrifood.data.Foods
import app.nutrifood.data.Goals
import app.nutrifood.data.RecipeStore

class NutrifoodApp : Application(), coil3.SingletonImageLoader.Factory {
    /**
     * Images (photos des recettes, produits) : Wikimedia refuse les requêtes sans nom d'appli (403),
     * d'où l'en-tête User-Agent. Gardées sur le disque (100 Mo au plus) pour ne pas les retélécharger.
     */
    override fun newImageLoader(context: coil3.PlatformContext): coil3.ImageLoader {
        val client = okhttp3.OkHttpClient.Builder()
            // Le serveur de photos d'Open Food Facts met parfois plus de 20 s à répondre (10 s par défaut : photo jamais affichée)
            .readTimeout(45, java.util.concurrent.TimeUnit.SECONDS)
            .addInterceptor { chain ->
                // Il coupe aussi parfois la connexion sans répondre : un deuxième essai
                try { chain.proceed(chain.request()) } catch (e: java.io.IOException) {
                    if (chain.call().isCanceled() || chain.request().url.host != "images.openfoodfacts.org") throw e
                    chain.proceed(chain.request())
                }
            }
            .addInterceptor { chain -> chain.proceed(chain.request().newBuilder().header("User-Agent", app.nutrifood.net.Http.userAgent).build()) }
            .addInterceptor { chain ->
                // Vignette directe absente (photo plus petite que demandé, renommée) : deuxième essai par l'adresse générale de Commons
                val r = chain.proceed(chain.request())
                val m = if (r.code in 400..404) Regex("""^https://thumb\.wikimedia\.org/wikipedia/commons/thumb/\w/\w\w/([^/]+)/(\d+)px-""").find(chain.request().url.toString()) else null
                if (m == null) r else {
                    r.close()
                    chain.proceed(chain.request().newBuilder().url("https://commons.wikimedia.org/wiki/Special:FilePath/${m.groupValues[1]}?width=${m.groupValues[2]}").build())
                }
            }
            .build()
        return coil3.ImageLoader.Builder(context)
            .components { add(coil3.network.okhttp.OkHttpNetworkFetcherFactory(callFactory = { client })) }
            .diskCache { coil3.disk.DiskCache.Builder().directory(cacheDir.resolve("images").absolutePath.toPath()).maxSizeBytes(100L * 1024 * 1024).build() }
            .build()
    }

    val updater by lazy { app.nutrifood.update.Updater(this) }
    val recipes by lazy { RecipeStore(this) }
    val foods by lazy { Foods(this) }
    val db by lazy { Db(this) }
    val community by lazy { app.nutrifood.net.Community(this) }
    val goals by lazy { Goals(this) }
    val vision by lazy { MealVision(this) }
    val profile by lazy { app.nutrifood.data.ProfileStore(this) }
    val shops by lazy { app.nutrifood.data.Shops(this) }
    val facts by lazy { app.nutrifood.data.RecipeFactsStore(this, recipes, foods) }
    val prefs by lazy { getSharedPreferences("reglages", MODE_PRIVATE) }
    val backup by lazy { app.nutrifood.data.Backup(this, db, recipes, profile, goals) }
    val sync by lazy { app.nutrifood.data.Sync(this, community, backup) }
    val health by lazy { app.nutrifood.data.Health(this) }

    val timers by lazy { app.nutrifood.data.CookTimers(this) }
    private var opened = false

    /**
     * À l'ouverture de l'écran seulement : Android réveille aussi l'appli en arrière-plan (sauvegarde), et charger
     * les recettes à ce moment-là userait la batterie pour rien.
     */
    fun onOpened() {
        if (opened) return
        opened = true
        // Recettes chargées dès le lancement, avant même l'écran (la suite est demandée par AppViewModel)
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { recipes.load() }
        // Ancienne préparation en arrière-plan (valeurs désormais livrées avec l'appli) : annulée
        runCatching { androidx.work.WorkManager.getInstance(this).cancelUniqueWork("preparation") }
        // Sauvegarde du jour (si elle manque) : planifiée toutes les 6 h et vérifiée maintenant
        if (backup.folder != null) app.nutrifood.data.BackupWorker.schedule(this, true)
    }
}
