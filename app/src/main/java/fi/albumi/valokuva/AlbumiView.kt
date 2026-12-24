package fi.albumi.valokuva

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import android.os.Process
import android.util.LruCache
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Albumi: aukeama, sivun kääntö ja yksi kuva kädessä.
 * Sivut kootaan taustasäikeellä valmiiksi kuviksi, joten käännön aikana mitään ei ladata eikä koota.
 */
class AlbumiView(context: Context, private val kamera: Kamera, private val poistonappi: View) : View(context) {
    private var puu: Uri? = null
    private var kuvat: List<Kuva> = emptyList()
    @Volatile private var aukeama = KIINNI
    @Volatile private var era = 0 // vanhentuneet taustatyöt tunnistetaan tästä
    private var kaanto = 0f // -1..1, positiivinen = eteenpäin
    private var karki = 0f // -1 = sivuun tartuttiin ylhäältä, 1 = alhaalta
    private var avaaKunValmis = false

    // Kädessä oleva kuva. nosto 0 = albumissa, 1 = kädessä.
    private var kadessa = -1
    private var nosto = 0f
    private var kx = 0f
    private var ky = 0f
    private var zoom = 1f
    private var kulma = 0f
    private var isoKuva: Bitmap? = null
    private var poytaPeitto = 0f // poiston jälkeen albumi tulee esiin pöydän alta

    /** Poisto kesken: kuvaa ei voi palauttaa eikä vaihtaa. */
    var lukittu = false

    private val pikkukuvat = LruCache<String, Bitmap>(16)
    private val sivut = LruCache<Int, Bitmap>(8)
    private val haussa = HashSet<Int>()
    private val lataaja = Executors.newSingleThreadExecutor { tyo ->
        Thread {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) // animaatio menee edelle
            tyo.run()
        }
    }
    private var animaatio: ValueAnimator? = null

    private var piirrin: Piirrin? = null
    private var tausta: Piirrin? = null // vain lataajan käyttöön
    private var poyta: Bitmap? = null
    private var pahvi: Bitmap? = null
    private var kansi: Bitmap? = null
    private val taite = Taite()
    private val maali = Paint(Paint.FILTER_BITMAP_FLAG)
    private val varjo = Bitmap.createBitmap(
        IntArray(32) { x -> (160 * (31 - x) * (31 - x) / (31 * 31)) shl 24 }, 32, 1, Bitmap.Config.ARGB_8888,
    )

    // ---- Sisältö ----

    fun nayta(puu: Uri?, kuvat: List<Kuva>) {
        animaatio?.cancel()
        this.puu = puu
        this.kuvat = kuvat
        aukeama = KIINNI
        kaanto = 0f
        karki = 0.6f
        kadessa = -1
        nosto = 0f
        poytaPeitto = 0f
        isoKuva = null
        siirraNappi()
        avaaKunValmis = kuvat.isNotEmpty()
        tyhjennaSivut()
        pikkukuvat.evictAll()
        kerroSivu()
        invalidate()
    }

    private fun tyhjennaSivut() {
        era++
        sivut.evictAll()
        haussa.clear()
    }

    fun sulje() {
        animaatio?.cancel()
        lataaja.shutdownNow()
    }

    private fun kerroSivu() {
        contentDescription = when {
            kuvat.isEmpty() -> null
            aukeama == KIINNI -> "Valokuva-albumi, kansi kiinni"
            else -> "Valokuva-albumi, aukeama ${aukeama + 1} / ${aukeamia(kuvat.size)}"
        }
    }

    private fun onAukeama(nro: Int) = nro in KIINNI until aukeamia(kuvat.size)

    /** Valmis sivu. Pelkkä pahvi, kunnes tausta on koonnut sivun. Suljetun albumin vasen puoli on null. */
    private fun sivukuva(nro: Int, oikea: Boolean): Bitmap? {
        if (nro == KIINNI) return if (oikea) kansi else null
        val avain = nro * 2 + if (oikea) 1 else 0
        return sivut.get(avain) ?: pahvi.also { kokoa(nro, oikea, avain) }
    }

    private fun kokoa(nro: Int, oikea: Boolean, avain: Int) {
        val puu = puu ?: return
        val tausta = tausta ?: return
        val pahvi = pahvi ?: return
        if (!onAukeama(nro) || !haussa.add(avain)) return
        val kuvat = kuvat
        val era = era
        val alku = nro * KUVIA_AUKEAMALLA + if (oikea) 2 else 0
        lataaja.execute {
            // Nopeassa selauksessa ohitetut sivut jätetään kokoamatta.
            val sivu = if (era != this.era || abs(nro - aukeama) > 2) null else try {
                tausta.sivu(pahvi, (alku until min(alku + 2, kuvat.size)).map { i ->
                    val kuva = kuvat[i]
                    i to (pikkukuvat.get(kuva.id)
                        ?: kamera.lataa(puu, kuva, tausta.kuvaL.toInt(), pieni = true)?.also {
                            if (era == this.era) pikkukuvat.put(kuva.id, it)
                        })
                }, oikea)
            } catch (e: OutOfMemoryError) {
                null
            }
            post {
                if (era != this.era) return@post
                haussa.remove(avain)
                if (sivu != null) sivut.put(avain, sivu)
                if (avaaKunValmis && sivut.get(0) != null && sivut.get(1) != null) {
                    avaaKunValmis = false
                    if (aukeama == KIINNI && animaatio == null && kaanto == 0f) kaanna(1)
                }
                invalidate()
            }
        }
    }

    override fun onSizeChanged(w: Int, h: Int, vanhaW: Int, vanhaH: Int) {
        if (w == 0 || h == 0) return
        val p = Piirrin(w, h)
        piirrin = p
        tausta = Piirrin(w, h)
        poyta = p.poyta()
        pahvi = p.pahvi()
        kansi = p.kansi()
        kx = w / 2f
        ky = h / 2f
        tyhjennaSivut()
    }

    // ---- Piirto ----

    override fun onDraw(c: Canvas) {
        val poyta = poyta ?: return
        val p = piirrin ?: return
        c.drawBitmap(poyta, 0f, 0f, null)
        if (kuvat.isEmpty()) {
            c.drawColor(0x90000000.toInt())
            return
        }
        if (kadessa < 0 || nosto < 1f) { // kun kuva on kädessä, albumi on kokonaan pöydän alla
            if (kaanto == 0f) {
                sivu(c, p, aukeama, false)
                sivu(c, p, aukeama, true)
            } else {
                piirraKaanto(c, p)
            }
        }
        if (kadessa >= 0) piirraKadessa(c, p, poyta)
        if (poytaPeitto > 0f) {
            maali.alpha = (poytaPeitto * 255).toInt()
            c.drawBitmap(poyta, 0f, 0f, maali)
            maali.alpha = 255
        }
        if (kaanto == 0f && kadessa < 0) { // naapurit valmiiksi seuraavaa kääntöä varten
            for (nro in intArrayOf(aukeama + 1, aukeama - 1)) if (nro >= 0 && onAukeama(nro)) {
                sivukuva(nro, false)
                sivukuva(nro, true)
            }
        }
    }

    private fun sivu(c: Canvas, p: Piirrin, nro: Int, oikea: Boolean) {
        val b = sivukuva(nro, oikea) ?: return
        c.drawBitmap(b, if (oikea) p.w / 2f else p.w / 2f - b.width, p.reuna, null)
    }

    private fun piirraKaanto(c: Canvas, p: Piirrin) {
        val eteen = kaanto > 0
        val vasen = if (eteen) aukeama else aukeama - 1 // lehti on tämän ja seuraavan aukeaman välissä
        val etu = sivukuva(vasen, true) ?: return
        val taka = sivukuva(vasen + 1, false) ?: return
        sivu(c, p, vasen, false)
        sivu(c, p, vasen + 1, true)

        taite.laske(abs(kaanto), eteen, karki, p.w / 2f, p.reuna, p.sivuL, p.sivuK)
        maali.alpha = (sin(PI * abs(kaanto)) * 255).toInt()
        c.save()
        c.clipRect(p.reuna, p.reuna, p.w - p.reuna, p.h - p.reuna)
        c.drawBitmapMesh(varjo, 1, Taite.RIVIT, taite.vasenVarjo, 0, null, 0, maali)
        c.drawBitmapMesh(varjo, 1, Taite.RIVIT, taite.oikeaVarjo, 0, null, 0, maali)
        c.restore()
        maali.alpha = 255

        // Kaaren ulompi osa on päällimmäisenä.
        if (eteen) {
            verkko(c, etu, taite.etu, taite.etuVarit)
            verkko(c, taka, taite.taka, taite.takaVarit)
        } else {
            verkko(c, taka, taite.taka, taite.takaVarit)
            verkko(c, etu, taite.etu, taite.etuVarit)
        }
    }

    private fun verkko(c: Canvas, b: Bitmap, pisteet: FloatArray, varit: IntArray) =
        c.drawBitmapMesh(b, Taite.SARAKKEET, Taite.RIVIT, pisteet, 0, varit, 0, maali)

    private fun piirraKadessa(c: Canvas, p: Piirrin, poyta: Bitmap) {
        val pieni = pikkukuvat.get(kuvat[kadessa].id)
        val peitto = nosto.coerceIn(0f, 1f)
        if (peitto < 1f) {
            c.save()
            c.translate(p.ruudullaX(kadessa), p.ruudullaY(kadessa))
            c.rotate(p.vinous(kadessa))
            p.tyhjaPaikka(c, pieni)
            c.restore()
            maali.alpha = (peitto * 255).toInt()
            c.drawBitmap(poyta, 0f, 0f, maali)
            maali.alpha = 255
        }
        c.save()
        c.translate(vali(p.ruudullaX(kadessa), kx), vali(p.ruudullaY(kadessa), ky))
        c.rotate(vali(p.vinous(kadessa), kulma))
        // Varjo on kauimpana kesken noston, kun kuva on ilmassa.
        p.paperikuva(c, isoKuva ?: pieni, vali(p.kuvaL, p.isoL * zoom), 1 + 2 * sin(PI * peitto).toFloat())
        c.restore()
    }

    private fun vali(a: Float, b: Float) = a + (b - a) * nosto

    // ---- Liikkeet ----

    private fun animoi(
        kesto: Long, joka: (Float) -> Unit,
        rytmi: TimeInterpolator = DecelerateInterpolator(), lopuksi: () -> Unit = {},
    ) {
        animaatio?.cancel()
        animaatio = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = kesto
            interpolator = rytmi
            addUpdateListener { joka(it.animatedValue as Float); siirraNappi(); invalidate() }
            addListener(object : AnimatorListenerAdapter() {
                private var peruttu = false
                override fun onAnimationCancel(a: Animator) { peruttu = true }
                override fun onAnimationEnd(a: Animator) {
                    animaatio = null
                    if (!peruttu) lopuksi()
                    siirraNappi()
                    invalidate()
                }
            })
            start()
        }
    }

    private fun kaanna(suunta: Int) {
        if (!onAukeama(aukeama + suunta)) return
        val alku = kaanto
        // Sormen jäljiltä sivu jatkaa samaa vauhtia, napautuksesta se lähtee pehmeästi.
        val rytmi: TimeInterpolator = if (alku == 0f) AccelerateDecelerateInterpolator() else DecelerateInterpolator()
        animoi(max(250L, (800 * abs(suunta - alku)).toLong()), { kaanto = alku + (suunta - alku) * it }, rytmi) {
            aukeama += suunta
            kaanto = 0f
            kerroSivu()
        }
    }

    private var nostaa = false
    private var odottava: Bitmap? = null

    private fun ota(i: Int) {
        val puu = puu ?: return
        val kuva = kuvat[i]
        kadessa = i
        kx = width / 2f
        ky = height / 2f
        zoom = 1f
        kulma = 0f
        isoKuva = null
        val leveys = width
        lataaja.execute {
            val bitmap = kamera.lataa(puu, kuva, leveys, pieni = false)
            post {
                if (this.puu == puu && kuvat.getOrNull(kadessa) == kuva) {
                    // Iso kuva vaihdetaan vasta noston jälkeen, ettei sen siirto nykäise liikettä.
                    if (nostaa) odottava = bitmap else isoKuva = bitmap
                    invalidate()
                }
            }
        }
        contentDescription = "Kuva kädessä. Takaisin-painike palauttaa sen albumiin."
        nostaa = true
        odottava = null
        animoi(450, { nosto = it }, OvershootInterpolator(0.9f)) {
            nostaa = false
            isoKuva = isoKuva ?: odottava
            odottava = null
        }
    }

    /** Palauttaa false, jos kädessä ei ole kuvaa. */
    fun palautaKuva(): Boolean {
        if (kadessa < 0) return false
        if (lukittu) return true
        val alku = nosto
        animoi(350, { nosto = alku * (1 - it) }, AccelerateDecelerateInterpolator()) {
            kadessa = -1
            isoKuva = null
            kerroSivu()
        }
        return true
    }

    // ---- Poistaminen ----

    /** Kädessä oleva kuva, kun se on paikallaan. */
    fun poistettavissa(): Kuva? = if (animaatio == null && !lukittu) kuvat.getOrNull(kadessa) else null

    /** Kutsutaan, kun kuva on jo poistettu kortilta. */
    fun poista(kuva: Kuva, lopuksi: () -> Unit) {
        if (kuvat.getOrNull(kadessa) != kuva) {
            kadessa = -1
            otaPois(kuva)
            lopuksi()
            return
        }
        val z = zoom; val a = kulma; val y = ky
        animoi(450, { zoom = z * (1 - it); kulma = a + 50 * it; ky = y + height * 0.3f * it }) {
            kadessa = -1
            nosto = 0f
            isoKuva = null
            otaPois(kuva)
            lopuksi()
            if (kuvat.isNotEmpty()) animoi(400, { poytaPeitto = 1 - it })
        }
    }

    private fun otaPois(kuva: Kuva) {
        kuvat = kuvat - kuva
        aukeama = min(aukeama, aukeamia(kuvat.size) - 1)
        tyhjennaSivut() // seuraavat kuvat siirtyvät yhden paikan
        kerroSivu()
        invalidate()
    }

    /** Punainen rasti seuraa kuvan oikeaa yläkulmaa mutta pysyy ruudulla. */
    private fun siirraNappi() {
        val p = piirrin
        if (p == null || kadessa < 0 || nosto < 0.99f || lukittu) {
            poistonappi.visibility = INVISIBLE
            return
        }
        val b = isoKuva ?: pikkukuvat.get(kuvat[kadessa].id)
        val x = p.leveys(b, p.isoL * zoom) / 2
        val y = -p.korkeus(b, p.isoL * zoom) / 2
        val r = Math.toRadians(kulma.toDouble())
        val puoli = poistonappi.width / 2f
        val nx = kx + (x * cos(r) - y * sin(r)).toFloat()
        val ny = ky + (x * sin(r) + y * cos(r)).toFloat()
        poistonappi.translationX = nx.coerceIn(puoli, width - puoli) - puoli
        poistonappi.translationY = ny.coerceIn(puoli, height - puoli) - puoli
        poistonappi.visibility = VISIBLE
    }

    private fun asetu(uusiKulma: Float) {
        val x = kx; val y = ky; val z = zoom; val a = kulma
        animoi(200, {
            kx = x + (width / 2f - x) * it
            ky = y + (height / 2f - y) * it
            zoom = z + (1 - z) * it
            kulma = a + (uusiKulma - a) * it
        })
    }

    private val kynnys = ViewConfiguration.get(context).scaledTouchSlop
    private var alkuX = 0f
    private var alkuY = 0f
    private var liikkui = false
    private var ohita = false
    private var edX = 0f
    private var edY = 0f
    private var edVali = 0f
    private var edSuunta = 0f

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (kuvat.isEmpty()) return false
        if (e.actionMasked == MotionEvent.ACTION_DOWN) {
            ohita = animaatio != null // kesken olevaa liikettä ei sotketa
            alkuX = e.x
            alkuY = e.y
            liikkui = false
            if (!ohita && kadessa < 0) karki = (e.y / height * 2 - 1).coerceIn(-1f, 1f)
        }
        if (ohita || lukittu) return true
        if (e.actionMasked == MotionEvent.ACTION_POINTER_DOWN ||
            hypot(e.x - alkuX, e.y - alkuY) > kynnys
        ) liikkui = true
        if (kadessa >= 0) kosketaKuvaa(e) else kosketaAlbumia(e)
        siirraNappi()
        return true
    }

    private fun kosketaAlbumia(e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> if (liikkui) {
                val p = ((alkuX - e.x) / (width * 0.6f)).coerceIn(-1f, 1f)
                kaanto = if (onAukeama(aukeama + (if (p > 0) 1 else -1))) p else 0f
                invalidate()
            }
            MotionEvent.ACTION_UP -> if (liikkui) {
                if (abs(kaanto) > 0.15f) kaanna(if (kaanto > 0) 1 else -1) else peruKaanto()
            } else {
                performClick()
                val alku = aukeama * KUVIA_AUKEAMALLA
                val p = piirrin ?: return
                val osuma = if (aukeama == KIINNI) null else (alku until min(alku + KUVIA_AUKEAMALLA, kuvat.size)).firstOrNull {
                    val b = pikkukuvat.get(kuvat[it].id)
                    abs(e.x - p.ruudullaX(it)) < p.leveys(b, p.kuvaL) / 2 &&
                        abs(e.y - p.ruudullaY(it)) < p.korkeus(b, p.kuvaL) / 2
                }
                if (osuma != null) ota(osuma) else kaanna(if (e.x > width / 2f) 1 else -1)
            }
            MotionEvent.ACTION_CANCEL -> peruKaanto()
        }
    }

    private fun peruKaanto() {
        val alku = kaanto
        if (alku != 0f) animoi(200, { kaanto = alku * (1 - it) })
    }

    private fun kosketaKuvaa(e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> muista(e, -1)
            MotionEvent.ACTION_POINTER_UP -> muista(e, e.actionIndex)
            MotionEvent.ACTION_MOVE -> if (liikkui) {
                val x0 = edX; val y0 = edY; val vali0 = edVali; val suunta0 = edSuunta
                muista(e, -1)
                val kaksi = e.pointerCount > 1 && vali0 > 0
                val uusi = if (kaksi) (zoom * edVali / vali0).coerceIn(0.6f, 6f) else zoom
                val s = uusi / zoom
                val d = if (kaksi) edSuunta - suunta0 else 0f
                val dx = kx - x0
                val dy = ky - y0
                kx = edX + s * (dx * cos(d) - dy * sin(d))
                ky = edY + s * (dx * sin(d) + dy * cos(d))
                zoom = uusi
                kulma += Math.toDegrees(d.toDouble()).toFloat()
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                kulma = Math.IEEEremainder(kulma.toDouble(), 360.0).toFloat()
                if (!liikkui) {
                    performClick()
                    if (!osuuKuvaan(e.x, e.y)) palautaKuva() else if (zoom > 1.1f || kulma != 0f) asetu(0f)
                } else if (zoom < 0.8f || (zoom < 1.1f && ky - height / 2f > height * 0.18f)) {
                    palautaKuva()
                } else if (zoom < 1.1f) {
                    asetu(kulma)
                } else {
                    // Zoomattu kuva ei karkaa ruudulta.
                    val rajaX = (piirrin ?: return).isoL * zoom / 2
                    val rajaY = rajaX * 3 / 4
                    kx = kx.coerceIn(width / 2f - rajaX, width / 2f + rajaX)
                    ky = ky.coerceIn(height / 2f - rajaY, height / 2f + rajaY)
                    invalidate()
                }
            }
            MotionEvent.ACTION_CANCEL -> asetu(0f)
        }
    }

    override fun performClick(): Boolean = super.performClick()

    private fun osuuKuvaan(x: Float, y: Float): Boolean {
        val r = Math.toRadians(-kulma.toDouble())
        val dx = x - kx
        val dy = y - ky
        val p = piirrin ?: return false
        val l = p.isoL * zoom
        val b = isoKuva ?: pikkukuvat.get(kuvat[kadessa].id)
        return abs(dx * cos(r) - dy * sin(r)) < p.leveys(b, l) / 2 &&
            abs(dx * sin(r) + dy * cos(r)) < p.korkeus(b, l) / 2
    }

    /** Sormien keskipiste, väli ja suunta. pois = juuri nostettu sormi. */
    private fun muista(e: MotionEvent, pois: Int) {
        val sormet = (0 until e.pointerCount).filter { it != pois }.take(2)
        edX = sormet.map { e.getX(it) }.average().toFloat()
        edY = sormet.map { e.getY(it) }.average().toFloat()
        if (sormet.size == 2) {
            val dx = e.getX(sormet[1]) - e.getX(sormet[0])
            val dy = e.getY(sormet[1]) - e.getY(sormet[0])
            edVali = hypot(dx, dy)
            edSuunta = atan2(dy, dx)
        } else {
            edVali = 0f
        }
    }

    private companion object {
        const val KIINNI = -1 // aukeama ennen ensimmäistä: kansi
    }
}
