<div align="center">

<img src="docs/logo.svg" width="96" alt="">

# Faunadex

**Der Pokédex für echte Tiere.**<br>
Tier draußen entdecken, fotografieren, sammeln.

<img src="docs/liste.png" width="24%" alt="Tierliste für Deutschland: gesehene Tiere in Farbe, offene in Grau"> <img src="docs/erkannt.png" width="24%" alt="Ein fotografierter Eisvogel wurde erkannt und eingetragen"> <img src="docs/tier.png" width="24%" alt="Seite des Rotfuchses mit drei Sichtungen und Weltkarte"> <img src="docs/sichtung.png" width="24%" alt="Eine Sichtung mit Fotos, Datum, Uhrzeit und Ort">

<sub>Entwürfe mit gezeichneten Tieren. In der App siehst du echte Fotos.</sub>

</div>

## Was die App kann

- 📷 **Fotografieren und erkennen:** Die App bestimmt das Tier direkt auf dem Handy, auch ohne Internet. Ist sie sicher, trägt sie es gleich ein. Sonst macht sie Vorschläge.
- 🎵 **Vogel hören:** Nimm einen Vogel auf, und die App erkennt ihn am Gesang, auch ohne Internet. Die Aufnahme hängt danach an der Sichtung.
- 🔍 **Am Bild suchen:** Kein Foto geschafft? Blättere durch große Farbbilder, die häufigsten Tiere zuerst, und tippe an, was du gesehen hast.
- 🐾 **Sammeln:** 30.902 Säugetiere, Vögel, Reptilien und Amphibien. Was du noch nicht gesehen hast, bleibt grau.
- 🌍 **Region wählen:** Zeigt nur Tiere aus deinem Land, einem Kontinent oder der ganzen Welt. In Deutschland sind das 739 Arten.
- ⭐ **Seltenes entdecken:** Bei jedem Tier steht, ob es in deiner Region häufig, gelegentlich, selten oder sehr selten gemeldet wird.
- 📍 **Sichtungen festhalten:** Datum, Uhrzeit, Ort und Fotos, so oft du ein Tier siehst.
- 🗺️ **Mehr erfahren:** Zu jedem gesehenen Tier gibt es eine Verbreitungskarte mit deinen Fundorten und eine kurze Beschreibung.
- 📶 **Datenvolumen sparen:** Tierbilder laden auf Wunsch nur im WLAN und sind danach auch offline da.

Fische, Insekten und Spinnen kennt der Faunadex nicht.

## Installieren

Du brauchst ein Handy mit Android 8 oder neuer und 64-Bit-ARM-Prozessor, das haben fast alle aktuellen Geräte.

1. APK (rund 230 MB) aufs Handy kopieren und öffnen.
2. Die Installation aus dieser Quelle erlauben, wenn Android danach fragt.

> [!IMPORTANT]
> Updates immer über die vorhandene App installieren. Wer sie vorher deinstalliert, kann seine Sichtungen verlieren.

## Wie gut ist die Erkennung?

Gemessen mit 600 Tierfotos aus Deutschland:

| Eingestellte Region | Erster Vorschlag richtig | Unter den ersten drei |
|---|---|---|
| Deutschland | 74 % | 87 % |
| Europa | 69 % | 85 % |
| Ganze Welt | 58 % | 75 % |

Mit Region Deutschland trägt die App rund zwei Drittel der Fotos selbst ein, davon sind 91 % richtig. Den Rest korrigierst du mit „Rückgängig“.

Vogelstimmen, gemessen mit 299 Aufnahmen aus Deutschland:

| Eingestellte Region | Erster Vorschlag richtig | Unter den ersten drei |
|---|---|---|
| Deutschland | 89 % | 99 % |
| Europa | 88 % | 98 % |
| Ganze Welt | 88 % | 98 % |

Knapp drei Viertel der Aufnahmen trägt die App selbst ein, davon sind 95 % richtig.

## Deine Daten

- Die App lädt deine Fotos nirgendwo hoch. Sie liegen in der App und im Galerie-Album „Faunadex“.
- Auch Vogelaufnahmen bleiben auf dem Handy. Es gibt sie nur in der App: Wer sie deinstalliert, verliert sie.
- Sichtungen kommen nur Ende-zu-Ende-verschlüsselt ins Android-Backup, Fotos und Aufnahmen gar nicht.
- Kein Konto, keine Werbung, keine Statistik.
- Für den Ortsnamen fragt die App den Ortsdienst von Android. Tierbilder, Karten und Texte kommen von iNaturalist, GBIF und Wikipedia.

## Selbst bauen

Nötig sind JDK 17 oder neuer und das Android SDK 37.

```powershell
.\gradlew.bat test assembleDebug
```

Die APK liegt danach in `app/build/outputs/apk/debug/`. Für den x86-Emulator `-Pabi=x86` anhängen.

| Ordner | Inhalt |
|---|---|
| `app/` | Die App in Kotlin mit Jetpack Compose |
| `tools/build_species.py` | Erzeugt die Artenliste mit allen Regionen |
| `tools/build_recognition.py` | Erzeugt die Dateien für die Tiererkennung |
| `tools/build_sound.py` | Erzeugt die Dateien für die Vogelstimmen |
| [`CLAUDE.md`](CLAUDE.md) | Funktionen, Datenformat und Regeln im Detail |

## Quellen

- [iNaturalist](https://www.inaturalist.org): Arten und Fotos. Urheber und Lizenz stehen in der App beim Foto.
- [GBIF](https://www.gbif.org): Verbreitungskarten
- [Wikipedia](https://de.wikipedia.org): Beschreibungen, CC BY-SA
- [BioCLIP](https://github.com/Imageomics/bioclip): Tiererkennung, MIT-Lizenz
- [BirdNET+ V3.0](https://zenodo.org/records/24362980): Erkennung der Vogelstimmen, Apache 2.0
- [ONNX Runtime](https://github.com/microsoft/onnxruntime): führt die Erkennung aus, MIT-Lizenz
- [Coil](https://github.com/coil-kt/coil) und [OkHttp](https://github.com/square/okhttp): laden die Bilder, Apache 2.0
- [Barlow](https://github.com/jpt/barlow): Schrift, SIL Open Font License

Faunadex ist ein privates Projekt. Manche Tierfotos sind nur für nicht kommerzielle Nutzung freigegeben. Mit Pokémon oder Nintendo hat die App nichts zu tun.
