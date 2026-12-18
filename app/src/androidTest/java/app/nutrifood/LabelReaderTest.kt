package app.nutrifood

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.nutrifood.ocr.LabelReader
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Tesseract sur le téléphone : une photo d'étiquette (JPEG réduit, comme un appareil photo moyen) → valeurs pour 100 g. */
@RunWith(AndroidJUnit4::class)
class LabelReaderTest {
    @Test fun readsLabelPhoto(): Unit = runBlocking {
        val ins = InstrumentationRegistry.getInstrumentation()
        val app = ins.targetContext
        val photo = File(app.cacheDir, "test-etiquette.jpg")
        ins.context.assets.open("etiquette.jpg").use { i -> photo.outputStream().use { i.copyTo(it) } }
        val t0 = System.currentTimeMillis()
        val r = LabelReader.read(app, photo)!!
        val ms = System.currentTimeMillis() - t0
        android.util.Log.i("LabelReaderTest", "lu en $ms ms : $r")
        assertTrue(r.usable)
        assertEquals(372.0, r.per100.kcal!!, 0.5)
        assertEquals(9.0, r.per100.proteins!!, 0.05)
        assertEquals(76.0, r.per100.carbs!!, 0.05)
        assertEquals(0.85, r.per100.salt!!, 0.01)
        assertTrue("trop lent : $ms ms", ms < 15000)
        photo.delete()
    }
}
