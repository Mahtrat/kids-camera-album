package fi.albumi.valokuva

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SivutTest {
    @Test fun vainOikeatKuvat() {
        assertTrue(onKuva("PICT0001.JPG", null))
        assertTrue(onKuva("kuva", "image/jpeg"))
        assertFalse(onKuva("._PICT0001.JPG", "image/jpeg"))
        assertFalse(onKuva("MOVI0001.AVI", "video/avi"))
    }

    @Test fun uusinEnsinJaNimiRatkaiseeTasapelin() {
        val kuvat = listOf(Kuva("a", "1.jpg", 5), Kuva("b", "2.jpg", 5), Kuva("c", "0.jpg", 9))
        assertEquals(listOf("c", "b", "a"), jarjesta(kuvat).map { it.id })
    }

    @Test fun aukeamienMaara() {
        assertEquals(listOf(0, 1, 1, 2), listOf(0, 1, 4, 5).map(::aukeamia))
    }
}
