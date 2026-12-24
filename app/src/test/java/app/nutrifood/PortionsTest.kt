package app.nutrifood

import app.nutrifood.data.Portions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PortionsTest {
    @Test fun aLaPiece() {
        assertEquals(120.0, Portions.piece("Banane, pulpe, crue")!!, 0.0)
        assertEquals(150.0, Portions.piece("Pomme, pulpe et peau, crue")!!, 0.0)
        assertEquals(55.0, Portions.piece("Oeuf, dur")!!, 0.0)
    }
    @Test fun pasALaPiece() {
        for (n in listOf("Jus de pomme, pur jus", "Compote de pomme", "Riz blanc, cuit", "Pomme de terre, purée", "Banane, séchée", "Farine de blé", "Oeuf, blanc (blanc d'oeuf), cru"))
            assertNull(n, Portions.piece(n))
    }
}
