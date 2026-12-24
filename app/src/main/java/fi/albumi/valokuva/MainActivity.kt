package fi.albumi.valokuva

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var kamera: Kamera
    private lateinit var albumi: AlbumiView
    private lateinit var viesti: View
    private lateinit var otsikko: TextView
    private lateinit var ohje: TextView
    private lateinit var valitse: Button

    private val paasaie = Handler(Looper.getMainLooper())
    private val tarkistus = Runnable { tarkista() }
    private val lukija = Executors.newSingleThreadExecutor()
    private var puu: Uri? = null
    private var kuvat: List<Kuva> = emptyList()
    private var lueUudelleen = true
    private var nakyvissa = false

    override fun onCreate(tila: Bundle?) {
        super.onCreate(tila)
        kamera = Kamera(contentResolver)
        kamera.unohdaVanhat() // versiot 0.1-0.4 jättivät myös aiemmat valinnat voimaan
        val koko = (64 * resources.displayMetrics.density).toInt()
        val poista = ImageButton(this).apply {
            setImageResource(R.drawable.poista)
            background = null
            setPadding(0, 0, 0, 0)
            contentDescription = "Poista kuva"
            visibility = View.INVISIBLE
            setOnClickListener { albumi.poistettavissa()?.let(::kysyPoisto) }
        }
        albumi = AlbumiView(this, kamera, poista)
        viesti = teeViesti()
        setContentView(FrameLayout(this).apply {
            addView(albumi)
            addView(poista, FrameLayout.LayoutParams(koko, koko))
            addView(viesti)
        })
    }

    private fun teeViesti(): View {
        val dp = resources.displayMetrics.density
        fun teksti(koko: Float) = TextView(this).apply {
            textSize = koko
            gravity = Gravity.CENTER
            setTextColor(0xFFFBF6E9.toInt())
            setPadding(0, (8 * dp).toInt(), 0, (8 * dp).toInt())
        }
        otsikko = teksti(34f)
        ohje = teksti(17f)
        valitse = Button(this).apply { textSize = 16f; isAllCaps = false }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding((32 * dp).toInt(), 0, (32 * dp).toInt(), 0)
            addView(teksti(72f).apply {
                text = "📷"
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            })
            addView(otsikko)
            addView(ohje)
            addView(valitse, LinearLayout.LayoutParams(-2, -2))
        }
    }

    override fun onStart() {
        super.onStart()
        nakyvissa = true
        lueUudelleen = true
        tarkista()
    }

    override fun onStop() {
        nakyvissa = false
        paasaie.removeCallbacks(tarkistus)
        super.onStop()
    }

    override fun onDestroy() {
        lukija.shutdown()
        albumi.sulje()
        super.onDestroy()
    }

    /** Kysyy kahden sekunnin välein, onko kamera kiinni. Toimii samoin kaapelilla ja muistikortilla. */
    private fun tarkista() {
        val nykyinen = puu
        val lue = lueUudelleen || kuvat.isEmpty()
        lueUudelleen = false
        lukija.execute {
            val loytyi = kamera.kytketty() // aina luvasta, sillä valinta voi vaihtua kesken tarkistuksen
            val uudet = if (loytyi != null && (lue || loytyi != nykyinen)) kamera.kuvat(loytyi) else null
            paasaie.post {
                if (!nakyvissa) return@post
                if (loytyi == null) {
                    puu = null
                    kuvat = emptyList()
                    albumi.nayta(null, kuvat)
                } else if (uudet != null) {
                    if (loytyi != puu || uudet != kuvat) albumi.nayta(loytyi, uudet)
                    puu = loytyi
                    kuvat = uudet
                }
                paivitaViesti()
                paasaie.removeCallbacks(tarkistus) // vain yksi kierros kerrallaan
                paasaie.postDelayed(tarkistus, 2000)
            }
        }
    }

    private fun paivitaViesti() {
        viesti.visibility = if (kuvat.isEmpty()) View.VISIBLE else View.GONE
        if (kuvat.isNotEmpty()) return
        val valittu = contentResolver.persistedUriPermissions.isNotEmpty()
        otsikko.text = when {
            !valittu -> "Tervetuloa albumiin"
            puu == null -> "Kytke kamera"
            else -> "Ei vielä kuvia"
        }
        ohje.text = when {
            !valittu -> "Aikuinen: kytke kamera ja paina Valitse kamera.\nAvaa valikosta ☰ kamera, avaa sen kuvakansio (esim. PHOTO) ja hyväksy.\nTämä tehdään vain kerran."
            puu == null -> "Kuvat tulevat albumiin, kun kamera on kiinni."
            else -> "Ota kameralla kuva ja kytke se uudelleen."
        }
        // Lapsi ei pääse vahingossa kansiovalintaan: ensimmäisen kerran jälkeen tarvitaan pitkä painallus.
        valitse.text = if (valittu) "Aikuinen: valitse kamera uudelleen (paina pitkään)" else "Valitse kamera"
        valitse.alpha = if (valittu) 0.6f else 1f
        valitse.setOnClickListener { if (!valittu) avaaValinta() }
        valitse.setOnLongClickListener { avaaValinta(); true }
    }

    private fun kysyPoisto(kuva: Kuva) {
        val puu = puu ?: return
        val lupa = kamera.saaPoistaa(puu)
        val kysymys = AlertDialog.Builder(this, android.R.style.Theme_Material_Light_Dialog_Alert)
        if (lupa) {
            kysymys.setTitle("Poistetaanko tämä kuva?")
                .setMessage("Kuva häviää kamerasta. Sitä ei saa takaisin.")
                .setPositiveButton("Poista") { _, _ -> poista(puu, kuva) }
                .setNegativeButton("Säilytä", null)
        } else {
            kysymys.setTitle("Pyydä aikuinen avuksi")
                .setMessage("Poistamiseen tarvitaan lupa. Aikuinen: valitse sama kuvakansio vielä kerran.")
                .setPositiveButton("Valitse kansio") { _, _ -> avaaValinta() }
                .setNegativeButton("Peruuta", null)
        }
        val ikkuna = kysymys.show()
        ikkuna.getButton(AlertDialog.BUTTON_NEGATIVE).apply { textSize = 22f; setTextColor(0xFF2E7D32.toInt()) }
        ikkuna.getButton(AlertDialog.BUTTON_POSITIVE).apply {
            textSize = 22f
            setTextColor(if (lupa) 0xFFD32F2F.toInt() else 0xFF1565C0.toInt())
            // Poistoa ei voi perua, joten napit eivät saa olla vierekkäin.
            (layoutParams as ViewGroup.MarginLayoutParams).marginStart = (64 * resources.displayMetrics.density).toInt()
            requestLayout()
        }
    }

    private fun poista(puu: Uri, kuva: Kuva) {
        albumi.lukittu = true
        lukija.execute {
            val onnistui = kamera.poista(puu, kuva)
            paasaie.post {
                if (isDestroyed) return@post
                albumi.lukittu = false
                if (!onnistui) {
                    Toast.makeText(this, "Kuvaa ei voitu poistaa", Toast.LENGTH_LONG).show()
                } else if (puu == this.puu) {
                    kuvat = kuvat - kuva
                    albumi.poista(kuva) { paivitaViesti() }
                }
            }
        }
    }

    private fun avaaValinta() {
        try {
            startActivityForResult(
                Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION,
                ), 1,
            )
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "Tabletista puuttuu Files-sovellus", Toast.LENGTH_LONG).show()
        }
    }

    override fun onActivityResult(pyynto: Int, tulos: Int, data: Intent?) {
        val uri = data?.data ?: return
        if (tulos == RESULT_OK) {
            val lue = Intent.FLAG_GRANT_READ_URI_PERMISSION
            val kirjoita = Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            val saiKirjoittaa = data.flags and kirjoita != 0
            contentResolver.takePersistableUriPermission(uri, if (saiKirjoittaa) lue or kirjoita else lue)
            kamera.unohdaVanhat()
            puu = null
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (!albumi.palautaKuva()) @Suppress("DEPRECATION") super.onBackPressed()
    }

    override fun onWindowFocusChanged(fokus: Boolean) {
        super.onWindowFocusChanged(fokus)
        @Suppress("DEPRECATION")
        if (fokus) window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }
}
