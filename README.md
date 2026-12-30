# oneOS

Android-App, die die Icons aller installierten Apps remastert: gleiche Farben, gleiches Symbol, neues Material aus Glas in der Form von One UI. Daraus baut sie auf dem Handy ein Icon-Pack, das sich in Samsungs Theme Park anwenden lässt. Ohne Root.

<p>
  <img src="app/src/test/screenshots/13-set-fertig-hell.png" width="24%" alt="Set mit neuen Icons">
  <img src="app/src/test/screenshots/14-set-vergleich-dunkel.png" width="24%" alt="Vergleich von Original und neuer Fassung">
  <img src="app/src/test/screenshots/31-stil-material-hell.png" width="24%" alt="Regler für das Material">
  <img src="app/src/test/screenshots/44-pack-installiert-dunkel.png" width="24%" alt="Anleitung für Theme Park">
</p>

## Installieren

1. Die aktuelle APK aus den [Releases](https://github.com/Elias02345/oneOS/releases/latest) auf dem Handy laden und öffnen.
2. Die Installation aus dieser Quelle erlauben. Blockiert das Handy sie, unter **Einstellungen → Sicherheit und Datenschutz** den Auto Blocker ausschalten.

Nötig ist Android 12 oder neuer. Zum Anwenden der Icons braucht ein Galaxy das Modul Theme Park aus Good Lock.

## So funktioniert es

1. **Anbieter wählen.** Einer von vieren:

   | Anbieter | Zugang | Bildmodell |
   | --- | --- | --- |
   | ChatGPT | Anmeldung mit Code im Browser, zählt zum Codex-Kontingent des Tarifs | `gpt-image-2`, von Codex festgelegt |
   | OpenAI-API | Eigener Schlüssel, Abrechnung pro Bild | `gpt-image-2.6-flare` oder `gpt-image-2.6-sunburst` |
   | [Codex-Bridge](bridge/README.md) | Eigener Heimserver mit angemeldetem Codex | wie ChatGPT |
   | Offline-Test | Keiner, ohne KI und ohne Netz | |

2. **Stil wählen.** Das Bildmodell zeichnet nur das Symbol. Platte, Glas, Licht und Schatten rechnet die App selbst, deshalb lassen sie sich jederzeit ändern, ohne neu zu zeichnen: Transparenz, Farbe, Symbole aus Glas und mehrere Scheiben übereinander. Durch transparentes Glas scheint das Hintergrundbild des Homescreens.
3. **Proben ansehen.** Drei Icons zeigen, ob der Stil passt. Danach zeichnet der Batch den Rest im Hintergrund, mit Kostenschätzung und Limit.
4. **Pack bauen.** Die App baut, signiert und installiert das Icon-Pack und zeigt den Weg durch Theme Park.

Icons, App-Namen, Prompts und Referenzbilder gehen an den gewählten Anbieter. Mit dem Offline-Test verlässt nichts das Handy.

Für die Anmeldung mit ChatGPT liegt der App die [Codex CLI](https://github.com/openai/codex) von OpenAI bei. Sie läuft auf dem Handy, aber nur auf 64-Bit-Prozessoren, und macht die App deutlich größer. Die Anmeldung liegt verschlüsselt auf dem Gerät. Unverschlüsselt existiert sie nur im geschützten Speicher der App, solange Codex arbeitet.

## Entwickeln

Architektur, Befehle und Konventionen stehen in [CLAUDE.md](CLAUDE.md).

```bash
./gradlew assembleDebug
```

### Signatur

Der Release-Workflow signiert mit einem Keystore aus diesen Secrets:

| Secret | Inhalt |
| --- | --- |
| `ONEOS_KEYSTORE_BASE64` | Keystore-Datei als Base64 |
| `ONEOS_KEYSTORE_PASSWORD` | Passwort des Keystores |
| `ONEOS_KEY_ALIAS` | Name des Schlüssels |
| `ONEOS_KEY_PASSWORD` | Passwort des Schlüssels |

Ohne sie signiert der öffentliche Entwicklungs-Keystore aus `signing/`. Ein Wechsel des Schlüssels verlangt eine Neuinstallation der App.

## Lizenzen

Die Schrift Mona Sans steht unter der SIL Open Font License 1.1, der Text liegt in `core/design/src/main/assets/licenses`. Die Codex CLI von OpenAI und die übrigen Bibliotheken stehen unter der Apache License 2.0.
