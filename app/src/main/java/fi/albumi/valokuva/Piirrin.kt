package fi.albumi.valokuva

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.min
import kotlin.random.Random

/** Albumin mitat ja paperit. Ei säieturvallinen: ruudulla ja taustasäikeellä on omansa. */
class Piirrin(val w: Int, val h: Int) {
    val reuna = h * 0.03f
    val sivuL = w / 2f - reuna
    val sivuK = h - 2 * reuna
    val kuvaL = min(sivuL * 0.70f, sivuK * 0.42f * 4 / 3)
    val isoL = min(w * 0.86f, h * 0.88f * 4 / 3)

    private val maali = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val alue = RectF()
    private val tarra = Path()

    /** Kuvan keskikohta sivulla. Kuvat ovat vuorotellen vasemmalla ja oikealla. */
    fun paikkaX(i: Int) = sivuL * (if (i % 2 == 0) 0.44f else 0.56f)
    fun paikkaY(i: Int) = sivuK * (if (i % 2 == 0) 0.26f else 0.74f)
    fun vinous(i: Int) = ((i * 37) % 7 - 3) * 0.9f
    fun ruudullaX(i: Int) = paikkaX(i) + if (i % KUVIA_AUKEAMALLA >= 2) w / 2f else reuna
    fun ruudullaY(i: Int) = paikkaY(i) + reuna

    /** Paperin koko, kun tilaa on l x 3/4 l. Pystykuva kapenee eikä mene viereisen kuvan päälle. */
    fun leveys(b: Bitmap?, l: Float) = if (b == null) l else min(l, l * 3 / 4 * b.width / b.height)
    fun korkeus(b: Bitmap?, l: Float) = if (b == null) l * 3 / 4 else leveys(b, l) * b.height / b.width

    // ---- Valmiit kuvat: piirretään kerran, käytetään joka ruudunpäivityksessä ----

    fun poyta(): Bitmap {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = Random(7)
        val lauta = h / 5f
        for (i in 0..4) {
            val s = r.nextInt(-10, 11)
            p.color = 0xFF000000.toInt() or ((122 + s) shl 16) or ((78 + s) shl 8) or (46 + s / 2)
            c.drawRect(0f, i * lauta, w.toFloat(), (i + 1) * lauta, p)
            repeat(45) {
                p.color = (r.nextInt(12, 38) shl 24) or 0x2A1405
                val y = i * lauta + r.nextFloat() * lauta
                val x = r.nextFloat() * w
                c.drawRect(x, y, x + w * (0.15f + r.nextFloat() * 0.6f), y + 1 + r.nextInt(2), p)
            }
            p.color = 0x70200F04
            c.drawRect(0f, i * lauta, w.toFloat(), i * lauta + 3, p)
        }
        return b
    }

    fun pahvi(): Bitmap = pinta(0xFF3B332C.toInt())

    private fun pinta(vari: Int): Bitmap {
        val b = Bitmap.createBitmap(sivuL.toInt(), sivuK.toInt(), Bitmap.Config.RGB_565)
        val c = Canvas(b)
        c.drawColor(vari)
        val p = Paint()
        val r = Random(3)
        repeat(b.width * b.height / 90) {
            p.color = if (r.nextBoolean()) 0x12FFFFFF else 0x1A000000
            val x = r.nextFloat() * b.width
            val y = r.nextFloat() * b.height
            c.drawRect(x, y, x + 1 + r.nextInt(4), y + 1 + r.nextInt(2), p)
        }
        return b
    }

    fun kansi(): Bitmap {
        val b = pinta(0xFF6B2A22.toInt())
        val c = Canvas(b)
        val kulta = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFD9B25F.toInt()
            style = Paint.Style.STROKE
            strokeWidth = sivuK * 0.006f
        }
        val v = sivuK * 0.06f
        alue.set(v * 1.8f, v, sivuL - v, sivuK - v)
        c.drawRoundRect(alue, v * 0.5f, v * 0.5f, kulta)
        alue.inset(v * 0.35f, v * 0.35f)
        kulta.strokeWidth /= 2
        c.drawRoundRect(alue, v * 0.35f, v * 0.35f, kulta)
        kulta.style = Paint.Style.FILL
        kulta.typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
        kulta.textAlign = Paint.Align.CENTER
        kulta.textSize = sivuL * 0.13f
        c.drawText("Valokuvat", alue.centerX(), sivuK * 0.53f, kulta)
        selkavarjo(c, true)
        return b
    }

    /** Kokonainen sivu kuvineen. */
    fun sivu(pahvi: Bitmap, kuvat: List<Pair<Int, Bitmap?>>, oikea: Boolean): Bitmap {
        val b = pahvi.copy(Bitmap.Config.RGB_565, true)
        val c = Canvas(b)
        for ((i, kuva) in kuvat) {
            c.save()
            c.translate(paikkaX(i), paikkaY(i))
            c.rotate(vinous(i))
            paperikuva(c, kuva, kuvaL, 1f)
            kulmatarrat(c, kuva)
            c.restore()
        }
        selkavarjo(c, oikea)
        b.prepareToDraw() // siirto näytönohjaimelle ennen käännön alkua
        return b
    }

    private fun selkavarjo(c: Canvas, oikea: Boolean) {
        val l = sivuL * 0.12f
        val p = Paint()
        val selka = if (oikea) 0f else sivuL.toInt().toFloat()
        val loppu = if (oikea) l else selka - l
        p.shader = LinearGradient(selka, 0f, loppu, 0f, 0x90000000.toInt(), 0, Shader.TileMode.CLAMP)
        c.drawRect(min(selka, loppu), 0f, min(selka, loppu) + l, sivuK, p)
    }

    // ---- Kuva ja sen paikka ----

    /** Valkoreunainen kuva origon ympärille. korkealla = kuinka kauas varjo putoaa. */
    fun paperikuva(c: Canvas, b: Bitmap?, tila: Float, korkealla: Float) {
        val l = leveys(b, tila)
        val k = korkeus(b, tila)
        val varjo = tila * 0.012f * korkealla
        maali.color = 0x30000000
        for (n in 1..3) c.drawRect(-l / 2 + varjo * n * 0.6f, -k / 2 + varjo * n, l / 2 + varjo * n * 0.6f, k / 2 + varjo * n, maali)
        maali.color = 0xFFFBF6E9.toInt()
        c.drawRect(-l / 2, -k / 2, l / 2, k / 2, maali)
        val r = tila * 0.04f
        alue.set(-l / 2 + r, -k / 2 + r, l / 2 - r, k / 2 - r)
        if (b == null) {
            maali.color = 0xFFCFC6B4.toInt()
            c.drawRect(alue, maali)
        } else {
            maali.color = -1
            val s = min(alue.width() / b.width, alue.height() / b.height)
            alue.set(-b.width * s / 2, -b.height * s / 2, b.width * s / 2, b.height * s / 2)
            c.drawBitmap(b, null, alue, maali)
        }
    }

    /** Peittää albumista otetun kuvan ja sen varjon. */
    fun tyhjaPaikka(c: Canvas, b: Bitmap?) {
        val l = leveys(b, kuvaL)
        val k = korkeus(b, kuvaL)
        val varjo = kuvaL * 0.04f
        maali.color = 0xFF3B332C.toInt()
        c.drawRect(-l / 2 - 1, -k / 2 - 1, l / 2 + varjo, k / 2 + varjo, maali)
        maali.color = 0xFF2E2822.toInt()
        c.drawRect(-l / 2, -k / 2, l / 2, k / 2, maali)
        kulmatarrat(c, b)
    }

    private fun kulmatarrat(c: Canvas, b: Bitmap?) {
        val l = leveys(b, kuvaL)
        val k = korkeus(b, kuvaL)
        val t = kuvaL * 0.10f
        val o = kuvaL * 0.012f
        maali.color = 0xFF14100D.toInt()
        for (sx in intArrayOf(-1, 1)) for (sy in intArrayOf(-1, 1)) {
            val x = sx * (l / 2 + o)
            val y = sy * (k / 2 + o)
            tarra.rewind()
            tarra.moveTo(x, y)
            tarra.lineTo(x - sx * t, y)
            tarra.lineTo(x, y - sy * t)
            tarra.close()
            c.drawPath(tarra, maali)
        }
    }
}
