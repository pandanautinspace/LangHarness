package app.cinqpyat

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StoreTest {
    private val file get() = File(ApplicationProvider.getApplicationContext<App>().filesDir, "p.json")

    @Test fun `progress survives a restart, save after save`() {
        val a = Store(file)
        repeat(3) { n ->
            a.edit {
                a[Lang.RU].apply { on = true; placed = true; hour = 7; done += "c$n"; days += 20000L + n; half = "cafe"; ability[2] = 1.5f; pace = 1.2f }
                a[Lang.RU].record("hello:$n", Skill.SPEAK, 2, Level.A1, true, 20000)
            }
            val b = Store(file)[Lang.RU]
            assertEquals(a[Lang.RU].done, b.done)
            assertEquals(a[Lang.RU].days, b.days)
            assertEquals("cafe", b.half)
            assertEquals(7, b.hour)
            assertArrayEquals(a[Lang.RU].ability, b.ability, 0.001f)
            assertArrayEquals(a[Lang.RU].mem.getValue("hello:$n").tally, b.mem.getValue("hello:$n").tally)
        }
    }

    @Test fun `a damaged file is set aside, not fatal`() {
        file.writeText("{ nonsense")
        assertFalse(Store(file).welcomed)
        assertTrue(File(file.path + ".broken").exists())
    }
}
