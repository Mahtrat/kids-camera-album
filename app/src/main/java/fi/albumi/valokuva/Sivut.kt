package fi.albumi.valokuva

/** Albumin säännöt ilman Androidia, jotta ne voi testata suoraan. */
const val KUVIA_AUKEAMALLA = 4

data class Kuva(val id: String, val nimi: String, val aika: Long)

/** Macin "._"-tiedostot näyttävät JPEG-kuvilta mutta eivät ole kuvia. */
fun onKuva(nimi: String, mime: String?): Boolean =
    !nimi.startsWith(".") &&
        (mime == "image/jpeg" || nimi.endsWith(".jpg", true) || nimi.endsWith(".jpeg", true))

/** Uusin ensin. Jos kameran kello ei erota kuvia, tiedostonimi ratkaisee. */
fun jarjesta(kuvat: List<Kuva>): List<Kuva> =
    kuvat.sortedWith(compareByDescending<Kuva> { it.aika }.thenByDescending { it.nimi })

fun aukeamia(kuvia: Int): Int = (kuvia + KUVIA_AUKEAMALLA - 1) / KUVIA_AUKEAMALLA
