package app.nutrifood.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import app.nutrifood.data.NutritionLabel
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Lit le tableau nutritionnel ou le ticket de caisse d'une photo, sur le téléphone (Tesseract, modèle français léger, sans Internet).
 * Le moteur est créé pour une photo puis libéré aussitôt : rien ne reste en mémoire ni ne tourne ensuite.
 */
object LabelReader {
    /** Le modèle français, copié une fois des ressources de l'appli vers ses fichiers (Tesseract lit un dossier). */
    private fun dataDir(context: Context): File {
        val dir = File(context.filesDir, "ocr")
        val file = File(dir, "tessdata/fra.traineddata")
        if (!file.exists() || file.length() == 0L) {
            file.parentFile!!.mkdirs()
            val tmp = File(file.parentFile, "fra.tmp")
            context.assets.open("tessdata/fra.traineddata").use { i -> tmp.outputStream().use { i.copyTo(it) } }
            tmp.renameTo(file)
        }
        return dir
    }

    /** Photo du fichier, réduite ([max] px au plus, 2 000 pour une étiquette : assez pour lire, pas plus de calcul que nécessaire) et en gris. */
    fun load(file: File, max: Int = 2000): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, o)
        var sample = 1
        while (maxOf(o.outWidth, o.outHeight) / sample > max) sample *= 2
        val src = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val rotated = rotate(file, src)
        val out = Bitmap.createBitmap(rotated.width, rotated.height, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(rotated, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) }) })
        if (rotated !== src) rotated.recycle()
        src.recycle()
        return out
    }

    private fun rotate(file: File, b: Bitmap): Bitmap {
        val deg = runCatching {
            when (android.media.ExifInterface(file.path).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) {
                6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f
            }
        }.getOrDefault(0f)
        if (deg == 0f) return b
        return Bitmap.createBitmap(b, 0, 0, b.width, b.height, android.graphics.Matrix().apply { postRotate(deg) }, true)
    }

    /** Texte lu sur la photo, puis les valeurs pour 100 g qu'on a pu en tirer. Hors du fil principal. */
    suspend fun read(context: Context, photo: File): NutritionLabel.Result? = text(context, photo)?.let { NutritionLabel.parse(it) }

    /** Texte de la photo. [receipt] : long ticket étroit, lu comme un seul bloc pour garder l'article et son prix sur la même ligne. */
    suspend fun text(context: Context, photo: File, receipt: Boolean = false): String? = withContext(Dispatchers.Default) {
        val bmp = load(photo, if (receipt) 3600 else 2000) ?: return@withContext null
        val api = TessBaseAPI()
        try {
            if (!api.init(dataDir(context).path, "fra")) return@withContext null
            api.pageSegMode = if (receipt) TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK else TessBaseAPI.PageSegMode.PSM_AUTO
            if (receipt) api.setVariable("preserve_interword_spaces", "1")
            api.setImage(bmp)
            api.utF8Text.orEmpty()
        } finally {
            api.recycle()
            bmp.recycle()
        }
    }
}
