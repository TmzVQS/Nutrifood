package app.nutrifood

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.nutrifood.data.Receipt
import app.nutrifood.ocr.LabelReader
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Tickets inventés (aucun vrai ticket), en image nette, en photo de travers et ombrée, et en photo difficile → articles proposés. */
@RunWith(AndroidJUnit4::class)
class ReceiptReaderTest {
    private val wanted = mapOf(
        "a" to setOf("Bananes", "Tomates", "Pommes de terre", "Carottes", "Lait", "Yaourt", "Œufs", "Beurre", "Emmental", "Pâtes", "Huile d'olive", "Farine"),
        "b" to setOf("Steak haché", "Jambon", "Crème fraîche", "Fromage blanc", "Haricots verts", "Pois chiches", "Pâte feuilletée", "Riz", "Lentilles", "Courgettes", "Saumon fumé", "Chocolat"),
        "c" to setOf("Pommes", "Poires", "Oignons", "Champignons", "Salade", "Poulet", "Yaourt", "Moutarde", "Miel"))
    private val never = listOf("shamp", "lessive", "eponge", "gel", "croq", "total", "visa", "tva", "rendu", "vaisselle", "remise")

    @Test fun readsReceipts(): Unit = runBlocking {
        val ins = InstrumentationRegistry.getInstrumentation(); val app = ins.targetContext
        val found = HashMap<String, Int>()
        for (kind in listOf("net", "photo", "dur")) for ((k, names) in wanted) {
            val photo = File(app.cacheDir, "test-ticket.jpg")
            ins.context.assets.open("ticket-$k-$kind.jpg").use { i -> photo.outputStream().use { i.copyTo(it) } }
            val t0 = System.currentTimeMillis()
            val text = LabelReader.text(app, photo, receipt = true).orEmpty()
            val ms = System.currentTimeMillis() - t0; photo.delete()
            val r = Receipt.parse(text); val checked = r.items.filter { it.checked }.map { it.name }.toSet()
            found[kind] = (found[kind] ?: 0) + checked.count { it in names }
            android.util.Log.i("ReceiptTest", "$k-$kind $ms ms : cochés ${checked.size}, justes ${checked.count { it in names }}/${names.size}, manquent ${names - checked}, faux ${checked - names}, proposés ${r.items.filter { !it.checked }.map { it.name + " (" + it.note + ")" }}")
            text.lines().filter { it.isNotBlank() }.forEach { android.util.Log.d("ReceiptText", "$k-$kind| $it") }
            assertTrue("$k-$kind coche à tort ${checked - names}", (checked - names).isEmpty())
            assertTrue("$k-$kind propose un article non alimentaire", r.items.none { i -> i.checked && never.any { it in i.raw.lowercase() } })
            assertTrue("trop lent : $ms ms", ms < 20000)
        }
        assertTrue("$found", found.getValue("net") >= 31 && found.getValue("photo") >= 27)
    }
}
