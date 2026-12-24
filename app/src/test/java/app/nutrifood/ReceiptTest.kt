package app.nutrifood

import app.nutrifood.data.Receipt
import org.junit.Assert.*
import org.junit.Test

/** Tickets de caisse (inventés, dans le style des grandes enseignes) : ce qui est coché, proposé, écarté. */
class ReceiptTest {
    private fun checked(t: String) = Receipt.parse(t).items.filter { it.checked }.map { it.name }
    private fun one(l: String) = Receipt.parse(l).items.singleOrNull()

    private val market = """
        SUPER MARCHE DU CENTRE
        12 RUE DES LILAS 75000 PARIS
        TEL 01 02 03 04 05
        LE 12/12/2026 A 18:42 CAISSE 04
        >>> FRUITS ET LEGUMES
        BANANES CAT 1
        0,845 kg x 1,99 €/kg 1,68 €
        TOM GRAPPE FRANCE 2,35 €
        PDT CONSO 2,5KG 3,49 €
        >>> CREMERIE
        LT DEMI ECR 1L X6 6,54 €
        YT NATURE X8 1,85 €
        OEUFS PLEIN AIR X12 3,29 €
        BEURRE DX 250G 2,45 €
        EMMENT RAPE 200G 1,99 €
        >>> EPICERIE
        SPAGHETTI N5 500G 1,15 €
        2 x 0,95 €
        HLE OLIVE VIERGE 1L 8,90 €
        FAR BLE T45 1KG 0,89 €
        PIZZA 4 FROMAGES 380G 3,20 €
        COCA COLA 1,5L 1,95 €
        >>> HYGIENE
        GEL DCHE AMANDE 250ML 2,30 €
        PAP TOIL X12 5,99 €
        CROQ CHAT POULET 2KG 7,50 €
        SAC CAISSE 0,15 €
        REMISE FIDELITE -1,20 €
        SOUS TOTAL 62,00 €
        TOTAL A PAYER 60,80 €
        CB VISA 60,80 €
        TVA 5,5% 3,02
        MERCI DE VOTRE VISITE
    """.trimIndent()

    @Test fun wholeReceipt() {
        val r = Receipt.parse(market); val names = r.items.filter { it.checked }.map { it.name }
        assertEquals(listOf("Bananes", "Tomates", "Pommes de terre", "Lait", "Yaourt", "Œufs", "Beurre", "Emmental", "Pâtes", "Huile d'olive", "Farine"), names)
        assertEquals(setOf("Pizza 4 fromages", "Coca cola"), r.items.filter { !it.checked }.map { it.name }.toSet())
        for (x in listOf("GEL DCHE", "PAP TOIL", "CROQ CHAT", "SAC CAISSE", "REMISE", "TOTAL A PAYER", "CB VISA", "TVA", "MERCI", "SUPER MARCHE", "RUE", "HYGIENE")) assertTrue(x, r.aside.any { x in it })
    }

    @Test fun abbreviations() {
        for ((l, n) in mapOf("STK HACHE 5% X4 6,99" to "Steak haché", "JBN BLANC 4TR 2,99" to "Jambon", "CR FRAICHE 20CL 0,99" to "Crème fraîche", "FROM BLANC 1KG 1,99" to "Fromage blanc", "HARICOTS VTS 400G 1,29" to "Haricots verts",
            "POIS CHICHES 400G 0,85" to "Pois chiches", "PATE FEUILLETEE 1,35" to "Pâte feuilletée", "PATES PENNE 500G 0,99" to "Pâtes", "FILET POULET X2 5,60" to "Poulet", "JUS D'ORANGE 1L 2,10" to "Jus d'orange", "CONF FRAISE 370G 2,20" to "Confiture",
            "LAIT DE COCO 400ML 1,79" to "Lait de coco", "CARREFOUR RIZ BASMATI 1KG 2,49" to "Riz", "ESC DINDE X2 4,30" to "Dinde", "HUILE TOURNESOL 1L 2,29" to "Huile de tournesol")) {
            val i = one(l); assertEquals(l, n, i?.name); assertTrue("$l : ${i?.note}", i!!.checked)
        }
    }

    /** Le parfum n'est pas l'aliment ; ce qui ne se mange pas ne sort jamais, même avec un nom d'aliment. */
    @Test fun traps() {
        assertEquals("Yaourt", one("YAOURT FRAISE X4 1,89")!!.name)
        for (l in listOf("SHAMP MIEL 300ML 3,50", "SAVON LAIT AMANDE 1,99", "LIQ VAISS CITRON 1,49", "BOUGIE VANILLE 4,99", "PATEE CHAT SAUMON 0,99", "CREME MAINS KARITE 2,99", "ESSUIE TOUT X6 3,99", "EAU DE JAVEL 1L 1,20", "PAPIER CUISSON 1,99", "LESSIVE SAVON MARSEILLE 8,99"))
            assertTrue(l, Receipt.parse(l).items.isEmpty())
        for (l in listOf("CHIPS PAPRIKA 150G 1,29", "TARTE AUX POMMES 3,99", "GLACE VANILLE 1L 2,99", "BISCUIT CHOCOLAT 1,59", "SAUCE CESAR 1,99", "SOUPE POTIRON 1L 1,89", "PAIN AU CHOCOLAT X4 2,10", "XKZT PLOPP 3,20", "MOUSSE CHOCOLAT X4 1,60"))
            assertFalse(l, one(l)!!.checked)
    }

    /** Lettre mal lue ou mot inconnu devant : proposé, jamais coché. */
    @Test fun doubtIsNotChecked() {
        for (l in listOf("TOMAIES 2,35", "BANAMES 1,20", "ZZTOP TOMATES 2,30", "COURGETTES")) assertFalse(l, one(l)!!.checked)
    }

    @Test fun pricesAndTotals() {
        for (p in listOf("2,35", "2.35", "2,35 €", "2,35€", "2 ,35", "2,35 A", "2,35 € 1", "1,15 2,30")) assertEquals(p, listOf("Tomates"), checked("TOMATES $p"))
        assertEquals(listOf("Lait"), checked("LAIT 1,20\nTOTAL 1,20\nRIZ 2,00"))
        assertTrue(Receipt.parse("LAIT 1,20\nREMISE LAIT -0,30").items.size == 1)
        assertEquals(listOf("Lait"), checked("LAIT 1,20\nLAIT 1,20"))
        assertEquals(listOf("Lait", "Riz"), checked("LAIT 1,20\nSOUS-TOTAL FRAIS 1,20\nRIZ 2,00"))
    }

    /** Lu par l'appareil sur les tickets d'essai : prix abîmé, mais dans la colonne des prix. */
    @Test fun damagedPrices() {
        assertEquals(listOf("Haricots verts", "Pommes", "Oignons", "Miel"), checked("HARICOTS VERTS 400G           1, 291€\nPommes golden                   2}; 10\nOignons jaunes 1kg              1419)\nMiel de fleurs 500g             4,90"))
        assertEquals("prix non lu", one("SPAGHETTI N5 500G               Li")!!.note)
        assertTrue(Receipt.parse("LE 12/12/2026 18:42 CAISSE      04\nTEL      01 02 03").items.isEmpty())
    }

    @Test fun oddInputNeverFails() { for (t in listOf("", " ", "\n\n", "€€€", "1,20", "- - -", "a".repeat(5000), "x\n".repeat(500), "TOTAL", "0,5 kg x 2,00")) Receipt.parse(t) }
}
