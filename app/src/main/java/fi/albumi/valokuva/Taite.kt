package fi.albumi.valokuva

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Taipuvan sivun muoto verkkona. Ei Androidia eikä muistinvarauksia piirron aikana.
 * Sivu on kaari, joka lähtee selästä. Etupuoli näkyy, kun paperin kulma on alle 90 astetta, muuten takapuoli.
 */
class Taite {
    val etu = FloatArray(PISTEITA * 2)
    val taka = FloatArray(PISTEITA * 2)
    val etuVarit = IntArray(PISTEITA)
    val takaVarit = IntArray(PISTEITA)

    /** Varjot seuraavat lehden reunaa riveittäin. Mitä kauempana reuna on selästä, sitä leveämpi varjo. */
    val vasenVarjo = FloatArray((RIVIT + 1) * 4)
    val oikeaVarjo = FloatArray((RIVIT + 1) * 4)
    private var vasenReuna = 0f
    private var oikeaReuna = 0f

    /**
     * t = käännön vaihe 0..1. karki = kumpi kulma kulkee edellä (-1 ylä, 1 ala).
     * Tulokset ovat ruudun pisteitä, kun selkä on kohdassa selkaX.
     */
    fun laske(t: Float, eteen: Boolean, karki: Float, selkaX: Float, yla: Float, leveys: Float, korkeus: Float) {
        for (r in 0..RIVIT) {
            vasenReuna = selkaX
            oikeaReuna = selkaX
            val v = r / RIVIT.toFloat()
            val q = (t + 0.3f * karki * (v - 0.5f) * sin(PI * t).toFloat()).coerceIn(0f, 1f)
            val suunta = PI.toFloat() * if (eteen) q else 1 - q
            // 0.9 * sin(x) <= x, joten paperi ei painu pöydän läpi.
            val puolet = 0.9f * sin(suunta) * if (eteen) 1 else -1
            val a = suunta - puolet
            val b = 2 * puolet
            val suora = abs(b) < 1e-3f
            val raja = if (suora) (if (q < 0.5f) 1f else 0f) else ((PI.toFloat() / 2 - a) / b).coerceIn(0f, 1f)
            for (i in 0..SARAKKEET) {
                val s = i / SARAKKEET.toFloat()
                // Piilossa oleva osa litistetään taitteeseen, jolloin sitä ei piirry.
                val alku = min(s, raja)
                val loppu = max(s, raja)
                val rivi = r * (SARAKKEET + 1)
                piste(etu, etuVarit, rivi + i, if (eteen) alku else loppu, a, b, suora, v, selkaX, yla, leveys, korkeus)
                // Takapuolen kuva on vasen sivu: sen oikea reuna on selässä.
                piste(taka, takaVarit, rivi + SARAKKEET - i, if (eteen) loppu else alku, a, b, suora, v, selkaX, yla, leveys, korkeus)
            }
            varjorivi(vasenVarjo, r, vasenReuna, selkaX, yla + v * korkeus)
            varjorivi(oikeaVarjo, r, oikeaReuna, selkaX, yla + v * korkeus)
        }
    }

    private fun varjorivi(kohde: FloatArray, r: Int, reuna: Float, selkaX: Float, y: Float) {
        kohde[r * 4] = reuna
        kohde[r * 4 + 1] = y
        kohde[r * 4 + 2] = reuna + (reuna - selkaX) * 0.35f
        kohde[r * 4 + 3] = y
    }

    private fun piste(
        kohde: FloatArray, varit: IntArray, n: Int, s: Float, a: Float, b: Float, suora: Boolean,
        v: Float, selkaX: Float, yla: Float, leveys: Float, korkeus: Float,
    ) {
        val kulma = a + b * s
        val x = if (suora) s * cos(a) else (sin(kulma) - sin(a)) / b
        val z = if (suora) s * sin(a) else (cos(a) - cos(kulma)) / b
        val lahella = 1 + 0.16f * z // lähempänä katsojaa = isompi
        val px = selkaX + x * leveys * lahella
        kohde[n * 2] = px
        kohde[n * 2 + 1] = yla + korkeus * (0.5f + (v - 0.5f) * lahella)
        val valo = (255 * (0.45f + 0.55f * abs(cos(kulma)))).toInt()
        varit[n] = (255 shl 24) or (valo shl 16) or (valo shl 8) or valo
        vasenReuna = min(vasenReuna, px)
        oikeaReuna = max(oikeaReuna, px)
    }

    companion object {
        const val SARAKKEET = 16
        const val RIVIT = 6
        const val PISTEITA = (SARAKKEET + 1) * (RIVIT + 1)
    }
}
