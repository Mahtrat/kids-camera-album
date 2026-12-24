# Valokuva-albumi – ohjeet Claudelle

Lue `KEHITYS.md` ennen muutoksia. Vastaa suomeksi. Käyttäjä on lapsi: ei asetuksia, ei nettiä. Poisto vain yksi kuva kerrallaan ja aina varmistuksella.

## Kehitys tällä koneella
- Testit ja paketti: `JAVA_HOME=$(/usr/libexec/java_home -v 17) ./gradlew testDebugUnitTest lintDebug assembleDebug` (loppuun `BUILD SUCCESSFUL`).
- Testitila: emulaattori `Albumi_Testi` ja virtuaalikortti, ks. `KEHITYS.md` luku 5.

## Ei saa koskea
- Muut emulaattorit kuin `Albumi_Testi` kuuluvat muihin projekteihin.
- Kameran kuvat: kirjoitusoikeutta käytetään vain kädessä olevan kuvan poistoon. Testaa poisto vain testikuvilla.
- Oikeat kuvat eivät kuulu gittiin.

## Git ja julkaisu
- Commit-viestit suomeksi, vain nimetyt tiedostot. Jokainen commit päivittää `KEHITYS.md`:n.
- Push ja asennus tablettiin vain luvalla.
- Repo on julkinen (`kids-camera-album`): ei nimiä, polkuja, laitetunnuksia eikä oikeita kuvia. Kuvakaappauksiin vain itse piirretyt esimerkkikuvat.
