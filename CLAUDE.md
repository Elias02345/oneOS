# oneOS

Native Android-App, die App-Icons per Bildmodell remastert, mit einem einheitlichen Glasmaterial versieht und als Icon-Pack installiert. Zielgerät ist ein Samsung Galaxy ohne Root, angewendet wird das Pack in Samsungs Theme Park.

## Leitlinie für die Icons

Remastern, nicht neu gestalten. Der Standardstil behält Grundfarbe, Symbol und Symbolfarben des Originals und ändert nur das Material. Die Form ist der Squircle von One UI (`Material.ONE_UI_ROUNDNESS`), das Material ist Glas mit Lichtbrechung am Rand und Glanzkanten.

## Module

| Modul | Art | Aufgabe |
| --- | --- | --- |
| `:app` | Android-App | Hülle: Activity, Navigation, erster Start, Verdrahtung in `Screens.kt` |
| `:feature:icons` | Android | Set, Detail, Proben, Stile, Pack, Batch-Dienst |
| `:feature:settings` | Android | Einstellungen, Anbieter, QR-Kopplung |
| `:core:design` | Android | Farben, Typografie, Glas, Bedienelemente |
| `:core:data` | Android | Datenbank, Einstellungen, Zugangsdaten, Repositories, `AppGraph` |
| `:core:model` | JVM | Gemeinsame Datentypen, Prompt-Vorlage, Stil-Datei |
| `:device` | Android | Installierte Apps, Hintergrundbild, Keystore, Paketinstallation, Theme Park, Start der Codex CLI |
| `:engine:generation` | JVM | Anbieter-Schnittstelle, ChatGPT über Codex, OpenAI, Bridge, Offline-Test, `BatchRunner` |
| `:engine:render` | JVM | Zeichnet aus einem Symbol das fertige Icon |
| `:engine:pack` | JVM | Baut und signiert das Icon-Pack-APK |
| `:e2e` | Test | Bedient die Release-App von außen |
| `bridge/` | Node | Codex-Bridge, eigene Anleitung in `bridge/README.md` |
| `build-logic` | Gradle | Convention-Plugins für die Android-Module |

Abhängigkeiten zeigen nur nach unten: `:app` → `:feature:*` → `:core:data`, `:core:design` → `:device`, `:engine:*` → `:core:model`. Features kennen einander nicht. Alles, was kein Android braucht, liegt in JVM-Modulen. Ein neuer Bereich der Suite wird ein eigenes `:feature:*`-Modul und ein Eintrag in der Tab-Leiste.

## Befehle

```bash
./gradlew assembleDebug                          # App bauen
./gradlew test testDebugUnitTest                 # Unit-Tests
./gradlew :app:verifyRoborazziDebug              # Screenshots vergleichen
./gradlew :app:recordRoborazziDebug              # Screenshots neu aufnehmen, danach ansehen
./gradlew lintDebug                              # Lint, Warnungen sind Fehler
./gradlew :app:connectedDebugAndroidTest         # Gerätetests für Pack und Keystore
./gradlew :e2e:connectedReleaseAndroidTest       # Kompletter Weg vom ersten Start bis zum Pack
cd bridge && npm test                            # Codex-Bridge
```

## Icons

- Ein Icon ist über `LauncherKey` (Paket und Activity) eindeutig, weil eine App mehrere Launcher-Einträge haben kann.
- `LauncherAppSource` liest Icons direkt aus den Ressourcen der App. Über den Launcher käme nach dem Anwenden das eigene Pack zurück.
- Das Bildmodell zeichnet nur das Symbol auf transparentem Grund. `IconRenderer` rechnet Platte, Verlauf, Schatten, Brechung und Kantenlicht. Vorschau und Pack nutzen denselben Code.
- Durchsichtigkeit steckt im Alphakanal. Das Hintergrundbild kennt die App nicht, deshalb kann ein Icon es tönen, aber nicht brechen. Gebrochen wird nur, was im Icon selbst liegt: Platte, zweite Scheibe (`Stack`) und Kante.
- Die Datenbank hält echte Sets. Jede Änderung braucht eine Migration und einen Fall in `MigrationTest`.
- Neue Felder in `Material` brauchen einen Standardwert, der gespeicherte Stile unverändert lässt.
- Farben werden in OKLCH gerechnet (`OkColor`). Neue Grundtöne kommen in `Finish`, `Palette` und `SymbolTone`.
- `GlyphInspector` verwirft leere, abgeschnittene und deckende Bilder. Der `BatchRunner` zeichnet sie einmal neu.
- Versionen gehören zum Icon, nicht zum Stil. Ein Stilwechsel braucht deshalb keine neue Generierung.

## Batch

- `BatchRepository` hält den Stand in Room, `BatchWorker` arbeitet ihn ab. Der Datenbankstand entscheidet, ob weitergemacht wird: Pause und Abbruch ändern nur ihn.
- `GenerationProblem.stopsBatch` trennt Ursachen, die alle Icons treffen, von Fehlern einzelner Icons.
- Proben (`BatchKind.SAMPLE`) werden erst mit der Freigabe aktiv. Ändern sich Prompt oder Referenzbilder, verlangt der nächste Batch neue Proben.

## ChatGPT über Codex

- `CodexClient` bedient die Original-CLI als App-Server über Ein- und Ausgabe. Anmeldung und Bildauftrag laufen ausschließlich über sie, die App spricht nie selbst mit den Servern hinter ChatGPT.
- `:app` holt die Programme mit `extractCodex` aus den npm-Paketen und prüft sie gegen `bridge/package-lock.json`. Die Version in `libs.versions.toml` und in `bridge/package.json` muss gleich sein.
- `-Poneos.codex=false` lässt Codex weg und baut schneller. Codex läuft nur auf ARM: Die x86-Fassung nutzt Systemaufrufe, die Android Apps verbietet.
- Android führt Programme nur aus dem Ordner der nativen Bibliotheken aus, daher die Namen `libcodex.so` und `libcodex_host.so` und `useLegacyPackaging`.
- Die CLI findet auf Android weder Nameserver noch Zertifikate. `LoopbackProxy` und `BundledCodex` stellen beides.
- `auth.json` liegt nur im Klartext, solange die CLI läuft. Danach bleibt die Fassung im `SecretStore`.
- `FakeOpenAi` stellt die Server nach. `CodexTest` startet damit das echte Programm auf ARM-Android (CI-Job „Codex auf ARM“), `CodexClientTest` auf dem Rechner, wenn `CODEX_BIN` auf den Ordner der Programme zeigt.

## Icon-Pack

- `PackBuilder` schreibt Manifest, `resources.arsc`, `appfilter.xml` und `drawable.xml` selbst, ohne aapt. Das Format liegt in `engine/pack/.../format`.
- `appfilter.xml` und `drawable.xml` stehen als kompilierte Ressource und als Klartext-Asset im Pack, weil Launcher unterschiedlich lesen.
- Paketname ist `app.oneos.iconpack`. Er steht auch in den `queries` von `:device`.
- Der Signaturschlüssel liegt im Android Keystore und überlebt keine Neuinstallation. `InstalledPacks.state` meldet dann `ForeignKey`, und das alte Pack muss vor der Installation entfernt werden.

## Oberfläche

- Nur Compose Foundation mit eigenen Bausteinen aus `:core:design`, kein Material.
- `GlassStage` trennt Inhalt und schwebende Ebene. In `overlay` bricht Glas den Inhalt darunter. Bedienelemente im Inhalt sind ebenfalls aus Glas, brechen aber nur ihre eigene Spur.
- `GlassOptics.kt` rechnet Brechung, Spiegelung und Glasfarbe in einem Shader. Licht wird nie gemalt: keine Kanten, kein Glanz, kein Leuchten auf dem Glas.
- Der Tropfen bricht auch Schrift und Icons seiner Spur. Sie liegen als zweite Fassung unter ihm, nie in ihm. Die Linse läuft nur, solange `Droplet.awake` gilt.
- `fusedGlass` verschmilzt zwei Glaskörper mit einem Hals. `Sheet` nutzt es nahe am Knopf, neue Flächen, die sich teilen oder vereinen, ebenso.
- `Origins` merkt sich das zuletzt berührte Element. `Sheet` und `PageMotion` wachsen daraus und kehren dorthin zurück. Neue antippbare Flächen brauchen deshalb `liquidTouch` oder `liquidPress`, neue Seiten ein `hero()` am Element, das schon vorher zu sehen war.
- Wartet die App auf etwas, muss man es sehen: `molten` für Bilder in Arbeit, `Vessel` und `LiquidBar` für Fortschritt, `WorkingDrop` für alles andere.
- `Liquid` lässt eine Fläche auf Berührung reagieren, `LiquidTrack` und `Droplet` tragen Tab-Leiste, Umschalter, Schalter und Regler, `LiquidSwap` tauscht schwebendes Glas aus. Neue Bedienelemente nutzen diese Bausteine statt eigener Animationen.
- Bewegungswerte werden nur beim Zeichnen gelesen, nie in der Komposition. Sonst reicht die Zeit für 120 Bilder pro Sekunde nicht.
- Seiten zeichnen ihren Grund mit `pageGround`.
- Ohne Laufzeit-Shader bleibt Unschärfe, bei reduzierter Transparenz eine deckende Fläche.
- Ansichten bekommen Zustand und Aktionen als Parameter und kennen kein ViewModel. So lassen sie sich in `ScreenshotTest` zeichnen.
- `FilmTest` hält Bewegungen in Einzelbildern fest. Neue Übergänge gehören dort hinein.
- Das Fenster bleibt `TRANSLUCENT`. Als deckend angelegt, zöge es über dem Hintergrundbild Schlieren.
- Jede neue Ansicht bekommt Screenshots in Hell und Dunkel. Ein grüner Vergleich ersetzt nicht das Ansehen.
- Die Oberfläche behauptet nie, Icons seien angewendet. Die App kann das nicht wissen.

## Skill

`.claude/skills/liquid-glass` trägt das Glas dieser App in andere Projekte. Ändern sich `Glass`, `GlassOptics`, `Liquid`, `LiquidTrack` oder `Motion` in `:core:design`, gehören die Fassungen unter `assets/compose` nachgezogen.

## Konventionen

- Versionen stehen ausschließlich in `gradle/libs.versions.toml`.
- Sichtbare Texte liegen in `values` (Englisch) und `values-de` (Deutsch), nie im Code. Meldungen nennen Ursache und nächsten Schritt.
- Kommentare erklären das Warum. Dokumentation, Code und README enthalten keine Entstehungsnotizen.
- Kein `QUERY_ALL_PACKAGES`. Sichtbarkeit anderer Apps läuft über `queries`.
- Schlüssel und Tokens dürfen nie in Logs, Backups, Fehlermeldungen oder ins Repository. `GenerationException` enthält deshalb keinen Text der Gegenstelle. `signing/development.jks` ist ein öffentlicher Entwicklungs-Keystore.

## Release

Neue Version in `gradle.properties` (`oneos.version`) und Abschnitt in `CHANGELOG.md`. Nach dem Merge auf `main` legt `release.yml` Tag, Release und APK an.
