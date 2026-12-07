package app.nutrifood

import app.nutrifood.net.OffContribute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class OffContributeTest {
    @Test fun formFields() {
        val f = OffContribute.fields(OffContribute.NewProduct("3560070000000", " Yaourt nature ", "Marque", "4 × 125 g",
            62.0, 3.2, 2.1, 4.5, 4.5, null, 3.8, 0.12)).toMap()
        assertEquals("Yaourt nature", f["product_name_fr"])
        assertEquals("100g", f["nutrition_data_per"])
        assertEquals("62", f["nutriment_energy-kcal"]); assertEquals("kcal", f["nutriment_energy-kcal_unit"])
        assertEquals("3.8", f["nutriment_proteins"]); assertEquals("0.12", f["nutriment_salt"])
        assertFalse("nutriment_fiber" in f)
    }
}
