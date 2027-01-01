# Faunadex

Ein „Pokédex“ für freilebende Tiere als native Android-App. Wer ein Tier draußen sieht, markiert es als gesehen.
Oberfläche und Texte sind deutsch. Private Nutzung (APK für den Nutzer und Freunde), kein Play Store.

Mockups (verbindlich für Aussehen und Ablauf): https://claude.ai/artifact/2NTFcCKegduMuozsFzc9Mj (Seite „Version 2“ gilt, dazu Seite „Seltenheit“, Bild 2 bis 6, aber ohne Sterne, für die Farben Seite „Seltenheit in Farbe“ und für die Bildsuche Seite „Tier am Bild erkennen“, Variante C, mit dem Filter von Seite „Filter je Tiergruppe“, und für die Vogelstimmen Seite „Vogel am Gesang erkennen“, Variante A, und für die Abzeichen Seite „Abzeichen-Seite“, aber ohne das Feld „Nächstes Land“, und für die Tierseite Seite „Tierseite mit Merkmalen“, Variante C)

Leitlinie: Die App bleibt einfach. Im Zweifel weniger Knöpfe, weniger Einstellungen, weniger Code.

## Funktionen (Version 2)

- **Liste:** 3 Spalten, nach Tiergruppe gegliedert (Säugetiere, Vögel, Reptilien, Amphibien, Meerestiere), feste fünfstellige Nummer pro Tier („Nr. 00005“), Zähler „x von y gesehen“ für die Region und je Gruppe. Reihenfolge nach Nummer: Tierfamilien stehen zusammen (ohne Überschrift), die Familie mit der häufigsten Art zuerst, darin die häufigste Art zuerst. Häufigkeit heißt: erst in Deutschland beobachtete Arten nach dortigen Meldungen, dann der Rest nach weltweiten.
- **Meerestiere** sind wirbellose Tiere, die im Meer oder Brackwasser leben: Quallen, Korallen, Seesterne, Seeigel, Muscheln, Schnecken, Tintenfische, Krebse, Würmer, Seescheiden, Schwämme. Robben, Wale und Meeresschildkröten stehen bei Säugetieren und Reptilien. Es gibt nur, was man ohne Tiefseetauchen finden kann (`usual` in `build_species.py`): alles aus Deutschland, ab 5 Meldungen in Europa oder ab 500 weltweit, Seeigel ab 50.
- **Region:** Land, Kontinent oder ganze Welt, wählbar in der Liste oben und in den Einstellungen, Standard Deutschland. Sie bestimmt, welche Tiere erscheinen und zählen. „Gesehen“ zeigt immer alle gesehenen Tiere, auch von anderswo.
- **Suche und Filter:** Name (deutsch und wissenschaftlich; Leerzeichen, Bindestrich und ß/ss egal), Alle/Gesehen/Offen, Tiergruppe, Seltenheit. Kein Kontinent-Filter, das macht die Region. Ohne Treffer weist die Liste auf die Region hin.
- **Seltenheit:** farbiges Schild unter jedem Tiernamen und auf der Tierseite, dort mit Zahl der Meldungen: Häufig grau, Gelegentlich hellgrün, Selten blau, Sehr selten lila (`RarityChip` in `Theme.kt`), auch bei ungesehenen Tieren. Die Arten der Region werden nach Meldungen sortiert, Meerestiere für sich, weil neben den oft gemeldeten Vögeln fast alle selten wären: erstes Fünftel „Häufig“, zweites „Gelegentlich“, drittes „Selten“, Rest „Sehr selten“. Haustiere und Hausmaus gelten immer als häufig (`EVERYDAY` in `Logic.kt`), weil sie kaum jemand meldet. Bei „Ganze Welt“ und bei Tieren von außerhalb der Region gibt es keine Stufe, nur die weltweite Zahl.
- **Tierseite:** drei Reiter.
  - „Erkennen“: die Merkmale einzeln als vergrößerter Ausschnitt des Artfotos mit Titel und Satz, darunter das Tier, mit dem man es verwechselt (ein Tipp öffnet es).
  - „Steckbrief“: Maße, Futter, Größenvergleich, Monate mit den meisten Meldungen in Deutschland, „Wusstest du?“, Verweis auf Wikipedia.
  - „Deine Funde“: Sichtungen und Weltkarte. Direkt nach einem Eintrag ist dieser Reiter offen.
  - Eigene Texte haben 120 Arten, die häufigsten jeder Gruppe (`tools/profiles_de.txt`). Alle anderen zeigen das ganze Foto, dazu die Merkmale aus dem Filter und den Text von Wikipedia.
- **Nicht gesehen:** graues Bild, Name, Seltenheit und Erkennungsmerkmale sichtbar, keine Reiter. Farbbild (außer bei „Am Bild suchen“), Steckbrief und Karte sind gesperrt.
- **Tier fotografieren:** öffnet die Kamera-App des Handys. Danach bestimmt die App das Tier auf dem Gerät:
  - sicher (ab 0,8): sofort als Sichtung mit Foto eintragen, Hinweis „Erkannt und eingetragen“ (bei „Selten“ und „Sehr selten“: „Seltener Fund eingetragen!“) mit „Rückgängig“ (führt zur Auswahl, das Foto bleibt erhalten)
  - unsicher, und bei Meerestieren immer: bester Vorschlag plus zwei weitere, ein Tipp trägt ein, oder „Keins davon, selbst suchen“ (Suche über alle Arten, das Foto wird dem gewählten Tier angehängt)
  - nichts Passendes (z. B. Insekt, Landschnecke, Fisch, Pflanze): „Leider nicht erkannt“
- **Vogel hören:** nimmt bis zu 30 Sekunden auf („Fertig“ beendet früher, Zurück verwirft) und bestimmt den Vogel auf dem Gerät. Nur Vögel. Danach wie beim Foto: genau ein Vogel ab 0,8 wird sofort eingetragen, sonst Auswahl aus drei (auch wenn zwei Vögel sicher sind), unter 0,1 „Keinen Vogel erkannt“. Die Aufnahme hängt an der Sichtung und ist dort abspielbar. Es gibt sie nur in der App, nicht in der Galerie und nicht im Backup.
- **Am Bild suchen:** dritter Knopf in der Liste, für Tiere ohne Foto. Große Farbbilder der Region, auch von ungesehenen Tieren, häufige zuerst. Name und Filter gelten zusammen. Ein Tipp zeigt das Tier groß („War es dieses Tier?“), „Ja“ trägt die Sichtung ein, „Nein, weiter suchen“ führt an dieselbe Stelle zurück. Die Liste selbst bleibt grau.
- **Filter bei „Am Bild suchen“:** gezeichnete Kacheln. Eine Tiergruppe, dazu Farbe, „Wo war es?“ und je Gruppe eigene Merkmale (`FEATURES` in `FindFilter.kt`): Größe, Schnabel, Beine, Gefieder / Ohren, Schwanz, Fell, Besonderes / Körper, Länge, Muster, Haut. Gewählte Farben müssen alle passen, bei jedem anderen Merkmal reicht eins. Keine Seltenheit (die kennt man nicht) und bei Amphibien kein Muster (zu unzuverlässig). Merkmale gibt es nur für die Arten Deutschlands, in anderen Regionen filtert nur die Tiergruppe. Meerestiere haben überall nur „Wasser“ und sind sonst nur als Gruppe wählbar. Beim Öffnen der Bildsuche ist der Filter leer.
- **Sichtungen:** beliebig viele pro Tier, jede mit Datum, Uhrzeit, Ort und beliebig vielen Fotos. „Als gesehen markieren“ und „Wieder gesehen“ speichern Zeit und Standort sofort, ohne Standort eben ohne Ort. Alles nachträglich änderbar, Fotos per Kamera oder Galerie ergänzbar. Löschen fragt nach; ohne letzte Sichtung ist das Tier wieder ungesehen.
- **Abzeichen:** Wappen neben dem Zahnrad, Seite mit „Tiere“ und „Länder“ als Aufnäher, je drei Stufen für 10, 50 und 100 verschiedene Tiere (nur „Ganzes Jahr“ zählt 3, 6 und 12 Monate). Ein Tipp zeigt alle Stufen mit dem Datum, an dem sie erreicht wurden. Alles wird aus den Sichtungen berechnet und nirgends gespeichert, Löschen nimmt ein Abzeichen also wieder weg. Regeln und Schwellen stehen in `animalBadges` und `countryBadges` in `Logic.kt`.
  - „Seltene Funde“ richtet sich nach der Seltenheit im Land der Sichtung, nicht nach der gewählten Region. „Am Wasser“ kennt die Arten Deutschlands und alle Meerestiere (Merkmal `ow`).
  - Länder erscheinen ab der ersten Art, bis Stufe 1 grau und blass, die meisten Arten zuerst. Eine Sichtung ohne Ort zählt für kein Land.
- **Weltkarte:** Verbreitung orange, alle eigenen Fundorte als blaue Punkte, Legende darunter.
- **Eigene Fotos:** jedes in der App aufgenommene Foto liegt im Galerie-Album „Faunadex“, dazu eine verkleinerte Kopie in der App. Löschen in der App lässt die Galerie unberührt.
- **Artbilder nur im WLAN laden:** Schalter, Standard an. Im WLAN lädt die App die Listenbilder der Region vor. Texte und Karten (wenige KB) laden immer.
- **Cloud-Backup:** nur Sichtungen (Datum, Zeit, Ort), nur Ende-zu-Ende-verschlüsselt. Eigene Fotos passen nicht hinein (Android-Grenze 25 MB pro App).

Nicht vorgesehen: Fische (auch keine Haie und Rochen), Insekten, Spinnen, Landschnecken, Konten, Online-Erkennung.

## Technik

- Kotlin mit Jetpack Compose und Material 3, jeweils neueste stabile Versionen (Kotlin, Android Gradle Plugin, Compose BOM, compileSdk/targetSdk). Keine Alpha- oder Beta-Versionen, keine XML-Layouts. Versionen stehen in `gradle/libs.versions.toml`.
- Ein Modul `app`, Paket `de.faunadex`, minSdk 26. Bilder über Coil. Sonst nur Android-Bordmittel (SQLite, `HttpURLConnection`, `org.json`, `LocationManager`, `Geocoder`, Kamera-Intent, Photo Picker, `MediaStore`, `AudioRecord`, `MediaPlayer`) und ONNX Runtime für die Erkennung. Kein CameraX, kein WorkManager, keine Google Play Services, kein Room, kein DI-Framework.
- **Offline:** Liste, Suche, Filter und Markieren gehen immer. Bilder, Karten und Texte laden online und bleiben danach auf dem Gerät gespeichert. Ohne Netz erscheint ein Platzhalter, nie ein Absturz.

### Artendaten: `app/src/main/assets/species.db`

Wird von `tools/build_species.py` (nur Python-Standardbibliothek) erzeugt und von der App nur gelesen.

```sql
CREATE TABLE species (
  id INTEGER PRIMARY KEY,   -- iNaturalist-Taxon-ID, stabiler Schlüssel für Sichtungen
  nr INTEGER NOT NULL UNIQUE, -- Anzeigenummer und Standardsortierung, ab 1
  sci TEXT NOT NULL,        -- wissenschaftlicher Name
  name TEXT NOT NULL,       -- deutsch, sonst englisch, sonst wissenschaftlich
  grp TEXT NOT NULL,        -- s | v | r | a | m (Meerestiere)
  continents TEXT NOT NULL, -- Leerzeichen-getrennt: eu as af na sa au an (kann leer sein)
  photo_url TEXT,           -- iNaturalist "medium"; NULL, wenn Foto nicht frei lizenziert
  photo_credit TEXT,        -- Urheber und Lizenz, muss beim Foto angezeigt werden
  traits TEXT               -- Merkmale für den Filter, z. B. "cN s2 bl"; NULL außer bei Arten Deutschlands; m immer "ow"
);
CREATE TABLE region (       -- in welcher Region wurde welche Art wie oft beobachtet
  region TEXT NOT NULL,     -- Land: ISO-Code groß (DE). Kontinent klein: eu as af na sa au an. Alles: world
  species_id INTEGER NOT NULL,
  count INTEGER NOT NULL,   -- wildlebende, sicher bestimmte Beobachtungen, mindestens 1
  PRIMARY KEY (region, species_id)
) WITHOUT ROWID;
CREATE TABLE profile (      -- eigene Texte der häufigsten Arten, Zeilenformat siehe tools/profiles_de.txt
  species_id INTEGER PRIMARY KEY,
  text TEXT NOT NULL
);
CREATE TABLE months (       -- Meldungen in Deutschland je Monat, zwölf Zahlen ab Januar
  species_id INTEGER PRIMARY KEY,
  counts TEXT NOT NULL
);
```

Welche Wirbellosen im Meer leben, sagt WoRMS (`at_sea`): erst je Gattung, nur bei gemischten Gattungen je Art, weil die Schnittstelle langsam ist. Die Küstengewässer zählen bei iNaturalist schon zum Land, eine Extra-Abfrage über GBIF brachte für Deutschland nur zwei Arten mehr.

### Merkmale: `tools/traits_de.csv`

Von Hand gepflegte Tabelle, ein Buchstabe je Wert, mehrere sind erlaubt. `add_traits` in `build_species.py` schreibt sie als Merkmalsbuchstabe + Wert in `species.traits`. Nach einer Änderung an der Tabelle reicht in `tools`: `python -c "import build_species as b; b.add_traits(b.OUT)"`. Neue Landarten ohne Merkmale meldet das Skript, `LookTest` schlägt dann fehl.

- `col`: G grün, Y gelb, R rot, O orange, B blau, N braun, S schwarz, W weiß, A grau. Rot und Orange stehen immer zusammen, weil beides leicht verwechselt wird.
- `size`: Vögel und Säugetiere 1 bis 4 nach Masse (AVONET, EltonTraits), an den Grenzen zwei Stufen. Reptilien und Amphibien m, b, l, z (Streichholz bis Besen).
- Die übrigen Buchstaben stehen in `FEATURES`.

Gemessen an 90 neuen Fotos: auffälligste Farbe 96 % richtig, zwei Farben 89 %, Muster 86 % (Amphibien 67 %). Bei den 200 häufigsten Vögeln steht der richtige mit zwei Farben, Größe und Schnabel in 89 % der Fälle unter den ersten 12. Die Fotos hat Claude beurteilt, nicht unabhängige Nutzer.

### Texte der Tierseite: `tools/profiles_de.txt`

Von Hand gepflegt, das Format steht oben in der Datei. Nach einer Änderung reicht in `tools`: `python -c "import build_species as b; b.add_profiles(b.OUT)"`. Die Lage eines Merkmals gilt nur für das genannte Foto. Bekommt eine Art ein anderes Foto, meldet das Skript sie und die App zeigt bis zur Korrektur das ganze Bild. Dasselbe gilt für Fotos mit ND-Lizenz, die man nicht beschneiden darf.

Die Maße sind mit der deutschen Wikipedia abgeglichen, die Texte hat Claude geschrieben, kein Fachmann hat sie geprüft.

### Sichtungen: eigene Datenbank

Sichtungen liegen getrennt von `species.db` (Schlüssel: `species.id`), damit neue Artendaten sie nie überschreiben. Sie sind das Einzige, was der Nutzer nicht wiederherstellen kann. Jede Schemaänderung braucht eine Migration, die vorhandene Sichtungen erhält, und einen Test dafür. Die Tabelle `photo` enthält auch Tonaufnahmen, erkennbar an der Endung `.wav`.

`country` ist der ISO-Code des Landes, `""` für keins (auf See), `NULL` für noch nicht ermittelt. Er kommt zusammen mit dem Ortsnamen vom `Geocoder`, beim Öffnen der Abzeichen auch für ältere Sichtungen.

### Abzeichen-Bilder: `app/src/main/assets/badges`

`tools/build_badges.py` zeichnet sie (braucht Edge oder Chrome). Jedes Land aus `species.db` hat ein eigenes Motiv: ein Wahrzeichen und ein Tier, das dort gemeldet wurde, in `tools/badge_countries*.py`. Unbekannte Codes nutzen `XX`. Stoff, Rand und Sterne (`rand-1` bis `rand-3`) legt die App über das Länderbild und schreibt den Namen darauf, das spart rund 10 MB. Kommt durch `build_species.py` ein Land dazu, schlägt `LogicTest` fehl, bis es ein Motiv hat.

### Erkennung von Fotos: `Recognizer.kt`

BioCLIP (ViT-B/16, MIT-Lizenz), nur der Bild-Teil, Gewichte als 8 Bit gespeichert, gerechnet wird in Gleitkomma (rund 90 MB; reine 8-Bit-Rechnung liefert je nach Gerät andere Ergebnisse). Läuft komplett auf dem Gerät. `tools/build_recognition.py` erzeugt Modell und Text-Vektoren aller Arten. Bewertung: Mittel aus ganzem Bild und mittigem 60-%-Ausschnitt, Ähnlichkeit x 100, plus 0,6 x ln(Beobachtungen in der Region), dann Softmax über die Arten der Region und Ausschlussbegriffe (Insekt, Landschnecke, Fisch, Pflanze, Person ...). Gemessen mit 600 Fotos aus Deutschland: 74 % erster Vorschlag richtig, 87 % unter den ersten drei, ab 0,8 werden 66 % automatisch eingetragen, davon 91 % richtig. Mit Region „Ganze Welt“ sind es 58 % und 75 %. Die Meerestiere haben daran nichts geändert (nachgemessen für Deutschland).

Meerestiere selbst, gemessen mit Fotos von Arten, die in der App sind: Deutschland (101 Fotos) 55 % und 73 %, Spanien (92) 47 % und 65 %, Ägypten (51) 57 % und 73 %. Ab 0,8 wären nur 60 % richtig, deshalb trägt die App sie nie automatisch ein. Von 70 Fotos mit Landschnecken und Asseln werden 94 % abgewiesen, von 149 Fischfotos 44 %, 6 % davon werden fälschlich eingetragen.

### Erkennung von Vogelstimmen: `Sound.kt`

BirdNET+ V3.0 (FP16, 72 MB, Apache 2.0; „BirdNET“ nur als Quelle nennen, nicht als eigenen Namen verwenden). `tools/build_sound.py` legt Modell und Zuordnung zu den Arten an, nach jedem `build_species.py` neu ausführen. Mono, 32 kHz, Fenster von 3 Sekunden alle 1,5 Sekunden, je Art zählt der höchste Wert. Die Häufigkeit in der Region fließt nicht ein, sie machte das Ergebnis schlechter. Es kennt 550 der 554 deutschen Vogelarten. Gemessen mit 299 iNaturalist-Aufnahmen aus Deutschland, die jünger sind als die Trainingsdaten: 89 % erster Vorschlag richtig, 99 % unter den ersten drei, 73 % werden automatisch eingetragen, davon 95 % richtig. Mit „Ganze Welt“ sind es 88 % und 98 %. Von 50 Aufnahmen mit Insekten und Fröschen wurden 3 fälschlich als Vogel eingetragen.

### ONNX Runtime

ONNX Runtime bringt eine Microsoft-Telemetrie mit, die sich über einen ContentProvider selbst startet. Das Manifest entfernt ihn. Beim Aktualisieren der Bibliothek prüfen, dass das so bleibt.

### Quellen zur Laufzeit

- **Fakten:** `https://de.wikipedia.org/api/rest_v1/page/summary/<wissenschaftlicher Name>`. Seltene Arten liefern 404, dann „Keine Beschreibung vorhanden“ zeigen. Quelle „Wikipedia, CC BY-SA“ nennen.
- **Karte:** erst `https://api.gbif.org/v1/species/match?name=<sci>` für den `usageKey`, dann die zwei Kacheln `https://api.gbif.org/v2/map/occurrence/density/0/{0,1}/0@1x.png?srs=EPSG:4326&taxonKey=<key>&style=classic.point&basisOfRecord=HUMAN_OBSERVATION`. Auf ein Raster von 90 x 45 Feldern (4 Grad) verkleinern und über die mitgelieferte Landmaske zeichnen. GBIF als Quelle nennen.
- iNaturalist und GBIF schonen: höchstens etwa 60 Anfragen pro Minute an iNaturalist. Im User-Agent keine persönlichen Daten.

## Regeln

- Fotos ohne freie Lizenz (`license_code` leer) nie verwenden. „Nicht kommerziell“ ist nur erlaubt, solange die App privat bleibt.
- Standort, eigene Fotos und Tonaufnahmen bleiben auf dem Gerät. Ausnahmen: der Android-`Geocoder` für Ortsname und Land und die Sichtungen im verschlüsselten Cloud-Backup.
- So wenig Code wie möglich, keine Funktionen auf Vorrat. Nicht triviale Logik bekommt einen kleinen Test.
- Nicht committen oder pushen, außer der Nutzer sagt es.

## Bauen und testen

```powershell
.\gradlew.bat test assembleDebug
```

SDK: `%LOCALAPPDATA%\Android\Sdk`. Emulator: `Pixel_2_API_30`. APK: `app/build/outputs/apk/debug/app-debug.apk`, nur für Handys (arm64). Für den Emulator mit `-Pabi=x86` bauen, das überschreibt dieselbe Datei.
