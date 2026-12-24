# Valokuva-albumi – kehitysopas

Versio **0.5** (2026-12-24). Yksikkötestejä 5.

## 1. Mikä tämä on
Lapsen Kodak Charmeran kuvat vanhan valokuva-albumin näköisenä vanhassa Android-tabletissa.
Kuvat näkyvät vain, kun kamera tai sen muistikortti on kiinni. Kotlin, Android 5+, ei kirjastoja.

## 2. Tiedostot (`app/src/main/java/fi/albumi/valokuva/`)
| Tiedosto | Vastuu |
| --- | --- |
| `Sivut.kt` | Säännöt ilman Androidia: mikä on kuva, järjestys, aukeamat |
| `Kamera.kt` | Kansion ja kuvien lukeminen |
| `AlbumiView.kt` | Ruutu, liikkeet, animaatiot, sivujen välimuisti |
| `Piirrin.kt` | Mitat sekä pöydän, kannen, sivun ja paperikuvan piirto |
| `Taite.kt` | Taipuvan sivun muoto verkkona (ei Androidia, testattu) |
| `MainActivity.kt` | Kameran seuranta, viestit, kansion valinta |

## 3. Arkkitehtuuri
`MainActivity` kysyy 2 s välein, onko valittu kansio luettavissa, ja antaa kuvat `AlbumiView`lle.
Ainoa tallennettu tila on Androidin muistama kansion käyttöoikeus (`persistedUriPermissions`).

## 4. Ratkaisut ja sudenkuopat
1. **Androidin kansiovalinta, ei omaa USB-ajuria:** sama koodi toimii kaapelilla ja muistikortilla. Ajuri on varasuunnitelma, jos tabletti ei näytä kameraa.
2. **Valitaan PHOTO-kansio, ei juurta:** Android 11+ voi estää kortin juuren valinnan.
3. **Kysely 2 s välein, ei USB-ilmoituksia:** toimii samoin molemmilla kytkentätavoilla. Testattu `sm unmount` / `sm mount`.
4. **Lukuvirhe ei ole tyhjä kortti:** `Kamera.kuvat` palauttaa null, kun lukeminen keskeytyy.
5. **Macin `._`-tiedostot ohitetaan:** ne näyttävät JPEG-kuvilta. Testi `vainOikeatKuvat`.
6. **Järjestys aika, sitten nimi:** kameran kello voi nollautua. Testi `uusinEnsinJaNimiRatkaiseeTasapelin`. Tarkista oikealla kameralla.
7. **Pystykuva kapenee:** aiemmin se meni viereisen kuvan päälle. Tarkistettu emulaattorissa.
8. **Uudelleenvalinta vaatii pitkän painalluksen**, ettei lapsi avaa sitä vahingossa.
9. **Uusi tai alustettu kortti pitää valita uudelleen:** Android tunnistaa kortin sen tunnisteesta.
10. **Sivut kootaan taustalla valmiiksi kuviksi (0.2):** käännön aikana piirretään vain valmiita kuvia verkkona, eikä mitään ladata tai varata. Taustasäie on matalalla prioriteetilla. Animaatio kulkee ajan mukaan, joten hidas laite jättää ruutuja väliin eikä hidastu.
11. **Verkon piilossa oleva osa litistetään taitteeseen (0.2):** näin etu- ja takapuoli piirtyvät oikein ilman 3D-kirjastoa. Testit `TaiteTest`.
12. **Käännön varjo on verkko, ei pystypalkki (0.2):** palkki irtosi vinosta reunasta. Tarkistettu videosta.
13. **Kansi on aukeama -1 (0.2):** sama kääntö avaa albumin, kun ensimmäinen aukeama on koottu.
14. **`TimeInterpolator`-tyyppi kirjoitetaan näkyviin (0.2):** muuten Kotlin päättelee luokan, jota ei ole Android 5.0:ssa. Lint löysi.
15. **Iso kuva vaihdetaan vasta noston jälkeen (0.2):** siirto näytönohjaimelle voisi nykäistä liikettä.
16. **Mukautuva kuvake (0.3):** tavallinen kuva näkyi Android 8+:ssa pienenä valkoisessa ympyrässä. Tarkistettu käynnistysvalikosta.
17. **Kuvan poisto (0.4, käyttäjän päätös):** punainen rasti vain kädessä olevassa kuvassa, varmistus aina. Poisto on lopullinen, roskakoria ei ole. Albumi päivittyy vasta, kun kortti on vahvistanut poiston.
18. **Poisto-oikeus puuttuu vanhoista asennuksista (0.4):** 0.1-0.3 pyysivät vain lukuoikeuden. Rasti ohjaa silloin aikuisen valitsemaan kansion kerran uudelleen. Testattu päivittämällä 0.3:n päälle.
19. **Vain viimeisin kansiovalinta on voimassa (0.5):** tabletissa oli valittu ensin vahingossa Lataukset. Kun kortti irrotettiin, ohjelma siirtyi Latauksiin eikä palannut kortille. Toistettu emulaattorissa 0.4:llä ja korjaus testattu päivittämällä sen päälle.
20. **Kansio luetaan joka kierroksella luvasta (0.5):** `onStart` tulee ennen `onActivityResult`ia, joten tarkistus ehti alkaa vanhalla kansiolla ja jäi siihen. Toistettu ja korjattu emulaattorissa.

Mittaus 0.2, emulaattori, 6 kääntöä (`dumpsys gfxinfo`): 99 % ruuduista 19 ms, 12 kuormaprosessin kanssa 21 ms. Macin emulaattori ei vastaa vanhaa tablettia.

## 5. Testitila
```bash
adb -s emulator-5554 root; adb -s emulator-5554 shell sm set-virtual-disk true
adb -s emulator-5554 shell sm list-disks; adb -s emulator-5554 shell sm partition <disk> public
adb -s emulator-5554 push -a testikuvat/PHOTO/. /mnt/media_rw/<tunnus>/PHOTO/
adb -s emulator-5554 shell sm unmount <volume>   # "irrota kamera", mount = kytke
```

## 6. Testaus
Komento: ks. `CLAUDE.md`. Emulaattorissa: kannen avaus, kuva käteen, zoom, palautus (alas, pöytä, Takaisin), sivun kääntö, irrotus.
**Oikealla laitteella:** 0.2 oli käytössä Android 10 -tabletissa, 0.5 käynnistyi siinä. **Testaamatta:** poisto oikeassa tabletissa, muut Android-versiot.

## 7. Julkaisu
Julkinen repo: `kids-camera-album`. `README.md` on englanniksi, päivitä se, kun toiminta muuttuu.
1. `versionCode` ja `versionName` (`app/build.gradle.kts`), versio tähän.
2. Testit, paketti, asennus. Julkinen lataus: `gh release create vX.Y kids-camera-album-X.Y.apk` (vain luvalla). Lisenssi MIT. Debug-avain on tämän koneen: toisella koneella tehty paketti ei päivity vanhan päälle.

## 8. Avoimet ideat
Kuvan kääntäminen ympäri, piirtäminen taakse, monta kuvaa pöydällä, sovelluksen avautuminen kamerasta.
