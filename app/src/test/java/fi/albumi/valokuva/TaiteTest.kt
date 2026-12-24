package fi.albumi.valokuva

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TaiteTest {
    private val t = Taite()
    private val viimeinen = Taite.SARAKKEET
    private fun laske(vaihe: Float, eteen: Boolean) = t.laske(vaihe, eteen, 1f, 100f, 0f, 100f, 60f)

    @Test fun alussaJaLopussaSivuOnSuorana() {
        // Alussa etupuoli peittää oikean sivun 100..200, lopussa takapuoli vasemman 0..100.
        for (eteen in listOf(true, false)) {
            laske(if (eteen) 0f else 1f, eteen)
            assertEquals(100f, t.etu[0], 0.5f)
            assertEquals(200f, t.etu[viimeinen * 2], 0.5f)
            laske(if (eteen) 1f else 0f, eteen)
            assertEquals(0f, t.taka[0], 0.5f)
            assertEquals(100f, t.taka[viimeinen * 2], 0.5f)
        }
    }

    @Test fun liikeOnTasaistaEikaHyppaa() {
        for (eteen in listOf(true, false)) {
            var ed: FloatArray? = null
            for (n in 0..200) {
                laske(n / 200f, eteen)
                val nyt = t.etu + t.taka
                assertTrue(nyt.all { it.isFinite() })
                ed?.let { e -> nyt.indices.forEach { assertTrue("vaihe $n", Math.abs(nyt[it] - e[it]) < 15f) } }
                ed = nyt
            }
        }
    }
}
