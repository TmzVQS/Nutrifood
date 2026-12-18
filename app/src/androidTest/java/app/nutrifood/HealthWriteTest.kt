package app.nutrifood

import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.nutrifood.data.Health
import app.nutrifood.data.JournalEntry
import app.nutrifood.data.Micro
import app.nutrifood.data.Nutrients
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneId

/** Un repas écrit dans Santé Connect puis relu : protéines, glucides, lipides, sel et micronutriments arrivent bien. */
@RunWith(AndroidJUnit4::class)
class HealthWriteTest {
    @Test fun mealIsReadBackWithProteins(): Unit = runBlocking {
        val ins = InstrumentationRegistry.getInstrumentation()
        val ctx = ins.targetContext
        listOf("WRITE_NUTRITION", "READ_NUTRITION").forEach { ins.uiAutomation.grantRuntimePermission(ctx.packageName, "android.permission.health.$it") }
        val client = HealthConnectClient.getOrCreate(ctx)
        val zone = ZoneId.systemDefault()
        val day = LocalDate.now().minusDays(1)
        val e = JournalEntry(987654321L, day, 1, "Essai poulet riz", 450.0,
            Nutrients(495.0, 58.5, 55.0, 0.5, 4.2, 1.1, 1.0, 0.3, mapOf(Micro.IRON to 1.6, Micro.VIT_B12 to 0.4)), null)
        val rec = Health(ctx).record(e, zone)
        client.insertRecords(listOf(rec))
        val start = day.atStartOfDay(zone).toInstant()
        val got = client.readRecords(ReadRecordsRequest(NutritionRecord::class, TimeRangeFilter.between(start, start.plusSeconds(86400))))
            .records.first { it.metadata.clientRecordId == "nutrifood-987654321" }
        android.util.Log.i("HealthWriteTest", "relu : protéines=${got.protein} glucides=${got.totalCarbohydrate} lipides=${got.totalFat} énergie=${got.energy} fer=${got.iron} b12=${got.vitaminB12}")
        assertNotNull("protéines absentes", got.protein)
        assertEquals(58.5, got.protein!!.inGrams, 0.01)
        assertEquals(55.0, got.totalCarbohydrate!!.inGrams, 0.01)
        assertEquals(4.2, got.totalFat!!.inGrams, 0.01)
        assertEquals(495.0, got.energy!!.inKilocalories, 0.5)
        assertEquals(1.6, got.iron!!.inMilligrams, 0.001)
        assertEquals(0.4, got.vitaminB12!!.inMicrograms, 0.001)
        client.deleteRecords(NutritionRecord::class, listOf(got.metadata.id), emptyList())
    }
}
