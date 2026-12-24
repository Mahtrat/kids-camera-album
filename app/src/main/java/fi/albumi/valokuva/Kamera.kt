package fi.albumi.valokuva

import android.content.ContentResolver
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.DocumentsContract as DC
import android.provider.DocumentsContract.Document

/** Lukee aikuisen valitsemaa kansiota ja poistaa siitä yhden kuvan kerrallaan. */
class Kamera(private val resolver: ContentResolver) {

    /** Valittu kansio, joka on juuri nyt kytkettynä, tai null. */
    fun kytketty(): Uri? =
        resolver.persistedUriPermissions.maxByOrNull { it.persistedTime }?.uri?.takeIf(::tavoitettavissa)

    /** Vain viimeisin valinta jää voimaan. Muuten vahingossa valittu kansio syrjäyttäisi irrotetun kameran. */
    fun unohdaVanhat() {
        val luvat = resolver.persistedUriPermissions
        val uusin = luvat.maxByOrNull { it.persistedTime } ?: return
        for (lupa in luvat) if (lupa.uri != uusin.uri) resolver.releasePersistableUriPermission(
            lupa.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
    }

    fun tavoitettavissa(puu: Uri): Boolean = try {
        val juuri = DC.buildDocumentUriUsingTree(puu, DC.getTreeDocumentId(puu))
        resolver.query(juuri, arrayOf(Document.COLUMN_DOCUMENT_ID), null, null, null)
            ?.use { it.moveToFirst() } ?: false
    } catch (e: Exception) { // irrotettu laite heittää eri Android-versioissa eri poikkeuksia
        false
    }

    /** Null = lukeminen keskeytyi (esim. kamera irrotettiin), eri asia kuin tyhjä kortti. */
    fun kuvat(puu: Uri): List<Kuva>? = try {
        val kuvat = ArrayList<Kuva>()
        lue(puu, DC.getTreeDocumentId(puu), 0, kuvat)
        jarjesta(kuvat)
    } catch (e: Exception) {
        null
    }

    private fun lue(puu: Uri, kansio: String, syvyys: Int, tulos: MutableList<Kuva>) {
        val alikansiot = ArrayList<String>()
        val sarakkeet = arrayOf(
            Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE, Document.COLUMN_LAST_MODIFIED,
        )
        val lapset = DC.buildChildDocumentsUriUsingTree(puu, kansio)
        val kursori = resolver.query(lapset, sarakkeet, null, null, null) ?: error("Kansiota ei voi lukea")
        kursori.use {
            while (it.moveToNext()) {
                val id = it.getString(0)
                val nimi = it.getString(1) ?: continue
                val mime = it.getString(2)
                if (mime == Document.MIME_TYPE_DIR) {
                    if (!nimi.startsWith(".") && syvyys < 4) alikansiot += id
                } else if (onKuva(nimi, mime)) {
                    tulos += Kuva(id, nimi, it.getLong(3))
                }
            }
        }
        alikansiot.forEach { lue(puu, it, syvyys + 1, tulos) }
    }

    /** Versiot 0.1-0.3 pyysivät vain lukuoikeuden, joten poisto-oikeus voi puuttua. */
    fun saaPoistaa(puu: Uri): Boolean =
        resolver.persistedUriPermissions.any { it.uri == puu && it.isWritePermission }

    fun poista(puu: Uri, kuva: Kuva): Boolean = try {
        DC.deleteDocument(resolver, DC.buildDocumentUriUsingTree(puu, kuva.id))
    } catch (e: Exception) { // irrotettu kamera tai kirjoitussuojattu kortti
        false
    }

    /** shortcut: EXIF-kiertoa ei lueta, lisää jos kameran pystykuvat näkyvät kyljellään. */
    fun lataa(puu: Uri, kuva: Kuva, leveys: Int, pieni: Boolean): Bitmap? = try {
        val uri = DC.buildDocumentUriUsingTree(puu, kuva.id)
        val koko = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, koko) }
        val asetukset = BitmapFactory.Options().apply {
            inSampleSize = 1
            while (koko.outWidth / (inSampleSize * 2) >= leveys) inSampleSize *= 2
            if (pieni) inPreferredConfig = Bitmap.Config.RGB_565
        }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, asetukset) }
    } catch (e: Exception) {
        null
    } catch (e: OutOfMemoryError) {
        null
    }
}
