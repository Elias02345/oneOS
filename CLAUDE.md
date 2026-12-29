# oneOS

Native Android-App, die App-Icons per Bildmodell neu zeichnet, mit einem einheitlichen Glasmaterial versieht und als Icon-Pack installiert. Zielgerät ist ein Samsung Galaxy ohne Root, angewendet wird das Pack in Samsungs Theme Park.

## Module

| Modul | Art | Aufgabe |
| --- | --- | --- |
| `:app` | Android-App | Hülle: Activity, Navigation, Abhängigkeiten, Manifest |
| `:core:model` | JVM | Gemeinsame Datentypen, etwa `LauncherKey` |
| `:engine:pack` | JVM | Baut und signiert das Icon-Pack-APK |
| `:device` | Android | Installierte Apps, Keystore, Paketinstallation |
| `build-logic` | Gradle | Convention-Plugins für die Android-Module |

Abhängigkeiten zeigen nur nach unten: `:app` → Funktionen → `:device`, `:engine:*` → `:core:model`. Alles, was kein Android braucht, liegt in JVM-Modulen.

## Befehle

```bash
./gradlew assembleDebug                      # App bauen
./gradlew test testDebugUnitTest             # Unit-Tests
./gradlew lintDebug                          # Lint, Warnungen sind Fehler
./gradlew :app:connectedDebugAndroidTest     # Emulator- und Gerätetests
```

## Icon-Pack

- `PackBuilder` schreibt Manifest, `resources.arsc`, `appfilter.xml` und `drawable.xml` selbst, ohne aapt. Das Format liegt in `engine/pack/.../format`.
- `appfilter.xml` und `drawable.xml` stehen als kompilierte Ressource und als Klartext-Asset im Pack, weil Launcher unterschiedlich lesen.
- Paketname ist `app.oneos.iconpack`. Er steht auch in den `queries` von `:device`.
- Der Signaturschlüssel liegt im Android Keystore und überlebt keine Neuinstallation. `InstalledPacks.state` meldet dann `ForeignKey`, und das alte Pack muss vor der Installation entfernt werden.
- Jedes Icon ist über `LauncherKey` (Paket und Activity) zugeordnet.

## Konventionen

- Kotlin, Oberfläche nur mit Compose. Versionen stehen ausschließlich in `gradle/libs.versions.toml`.
- Sichtbare Texte liegen in `values` (Englisch) und `values-de` (Deutsch), nie im Code.
- Kommentare erklären das Warum. Dokumentation, Code und README enthalten keine Entstehungsnotizen.
- Kein `QUERY_ALL_PACKAGES`. Sichtbarkeit anderer Apps läuft über `queries`.
- Schlüssel und Tokens dürfen nie in Logs, Backups, Fehlermeldungen oder ins Repository. `signing/development.jks` ist ein öffentlicher Entwicklungs-Keystore.
- Die Oberfläche behauptet nie, Icons seien angewendet. Die App kann das nicht wissen.
