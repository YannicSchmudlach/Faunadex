# Faunadex

Ein „Pokédex“ für freilebende Tiere als native Android-App. Wer ein Tier draußen sieht, markiert es als gesehen.
Oberfläche und Texte sind deutsch. Private Nutzung (APK für den Nutzer und Freunde), kein Play Store.

Mockups (verbindlich für Aussehen und Ablauf): https://claude.ai/artifact/2NTFcCKegduMuozsFzc9Mj

## Funktionen (Version 1)

- **Liste:** 3 Spalten, nach Tiergruppe gegliedert (Säugetiere, Vögel, Reptilien, Amphibien), feste Nummer pro Tier, Zähler „x von y gesehen“ gesamt und je Gruppe. Reihenfolge je Gruppe: erst in Deutschland beobachtete Arten nach dortiger Häufigkeit, dann der Rest nach weltweiter Häufigkeit.
- **Suche und Filter:** Name (deutsch und wissenschaftlich), Alle/Gesehen/Offen, Tiergruppe, Kontinent.
- **Nicht gesehen:** graues Bild und Name sichtbar. Farbbild, Karte und Fakten sind gesperrt.
- **Als gesehen markieren:** speichert Datum, Uhrzeit und aktuellen Standort. Ohne Standortfreigabe oder GPS wird trotzdem gespeichert, nur ohne Ort.
- **Gesehen:** Farbfoto mit Urhebernennung, „Deine Sichtung“ (Datum, Uhrzeit, Ort), Weltkarte, Fakten.
- **Weltkarte:** Verbreitung orange, eigener Fundort als blauer Punkt, Legende darunter.
- **Sichtung ändern:** Knopf „Ändern“ bei „Deine Sichtung“ (noch nicht im Mockup). Datum und Uhrzeit wählen, Ort per Ortsname oder Tippen auf die Weltkarte.
- **Rückgängig:** „Doch nicht gesehen“ fragt nach, bevor die Sichtung gelöscht wird.
- Eine Sichtung pro Tier.

Nicht in Version 1: Fische, Insekten, Spinnen, eigene Fotos, automatische Erkennung, Konten, mehrere Sichtungen pro Tier.

## Technik

- Kotlin mit Jetpack Compose und Material 3, jeweils neueste stabile Versionen (Kotlin, Android Gradle Plugin, Compose BOM, compileSdk/targetSdk). Keine Alpha- oder Beta-Versionen, keine XML-Layouts. Versionen stehen in `gradle/libs.versions.toml`.
- Ein Modul `app`, Paket `de.faunadex`, minSdk 26. Bilder über Coil. Sonst nur Android-Bordmittel (SQLite, `HttpURLConnection`, `org.json`, `LocationManager`, `Geocoder`). Keine Google Play Services, kein Room, kein DI-Framework.
- **Offline:** Liste, Suche, Filter und Markieren gehen immer. Bilder, Karten und Texte laden online und bleiben danach auf dem Gerät gespeichert. Ohne Netz erscheint ein Platzhalter, nie ein Absturz.

### Artendaten: `app/src/main/assets/species.db`

Wird von `tools/build_species.py` (nur Python-Standardbibliothek) erzeugt und von der App nur gelesen.

```sql
CREATE TABLE species (
  id INTEGER PRIMARY KEY,   -- iNaturalist-Taxon-ID, stabiler Schlüssel für Sichtungen
  nr INTEGER NOT NULL UNIQUE, -- Anzeigenummer und Standardsortierung, ab 1
  sci TEXT NOT NULL,        -- wissenschaftlicher Name
  name TEXT NOT NULL,       -- deutsch, sonst englisch, sonst wissenschaftlich
  grp TEXT NOT NULL,        -- s | v | r | a
  continents TEXT NOT NULL, -- Leerzeichen-getrennt: eu as af na sa au an (kann leer sein)
  photo_url TEXT,           -- iNaturalist "medium"; NULL, wenn Foto nicht frei lizenziert
  photo_credit TEXT         -- Urheber und Lizenz, muss beim Foto angezeigt werden
);
```

### Sichtungen: eigene Datenbank

Sichtungen liegen getrennt von `species.db` (Schlüssel: `species.id`), damit neue Artendaten sie nie überschreiben. Sie sind das Einzige, was der Nutzer nicht wiederherstellen kann.

### Quellen zur Laufzeit

- **Fakten:** `https://de.wikipedia.org/api/rest_v1/page/summary/<wissenschaftlicher Name>`. Seltene Arten liefern 404, dann „Keine Beschreibung vorhanden“ zeigen. Quelle „Wikipedia, CC BY-SA“ nennen.
- **Karte:** erst `https://api.gbif.org/v1/species/match?name=<sci>` für den `usageKey`, dann die zwei Kacheln `https://api.gbif.org/v2/map/occurrence/density/0/{0,1}/0@1x.png?srs=EPSG:4326&taxonKey=<key>&style=classic.point&basisOfRecord=HUMAN_OBSERVATION`. Auf ein Raster von 90 x 45 Feldern (4 Grad) verkleinern und über die mitgelieferte Landmaske zeichnen. GBIF als Quelle nennen.
- iNaturalist und GBIF schonen: höchstens etwa 60 Anfragen pro Minute an iNaturalist. Im User-Agent keine persönlichen Daten.

## Regeln

- Fotos ohne freie Lizenz (`license_code` leer) nie verwenden. „Nicht kommerziell“ ist nur erlaubt, solange die App privat bleibt.
- Der Standort bleibt auf dem Gerät. Einzige Ausnahme: der Android-`Geocoder` für den Ortsnamen.
- So wenig Code wie möglich, keine Funktionen auf Vorrat. Nicht triviale Logik bekommt einen kleinen Test.
- Nicht committen oder pushen, außer der Nutzer sagt es.

## Bauen und testen

```powershell
.\gradlew.bat test assembleDebug
```

SDK: `%LOCALAPPDATA%\Android\Sdk`. Emulator: `Pixel_2_API_30`. APK: `app/build/outputs/apk/debug/app-debug.apk`.
