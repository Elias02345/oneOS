# Änderungen

## 1.3.1

- Felder und Blätter lösen sich als klares Glas wie ein Tropfen vom Knopf, der Inhalt taucht aus der Unschärfe auf. Beim Schließen verschmelzen Tropfen und Knopf wieder

## 1.3.0

Bewegung:

- Felder und Blätter fließen aus dem Knopf, den man berührt, und werden beim Schließen wieder zu ihm. Oben Berührtes bleibt oben in seiner Ecke, nichts wird mehr abgedunkelt
- Seiten wachsen aus dem angetippten Icon. Es liegt dabei durchgehend an seinem Platz und wird zum großen Icon der Seite
- Die Lupe wächst zum Suchfeld heran
- Icons, Karten und Zeilen geben unter dem Finger nach

Zeichnen:

- Icons in Arbeit werden flüssig und erstarren zur neuen Fassung. Beim Landen weichen die Nachbarn kurz aus
- Der Fortschritt nennt das Icon, die laufende Zeit und die geschätzte Restzeit
- Wartende Icons treten zurück, so wandert die Arbeit sichtbar durch das Set

Behoben:

- Bewegungen ziehen über dem eigenen Hintergrundbild keine Schlieren mehr
- Tab-Leiste, Umschalter, Schalter und Regler berechnen ihre Linse nur noch, während man sie bewegt. In Ruhe liegt dort eine einfache Fläche
- Die Pille behält beim Überschwingen auf allen Seiten ihre Tönung

## 1.2.0

Icons:

- Durchsichtiges Glas für jeden Stil, stufenlos einstellbar. Das Hintergrundbild scheint durch, dunkles Glas nimmt dadurch von selbst seinen Ton an
- Symbole aus Glas, von deckend bis klar
- Geschichtetes Glas: eine aufgesetzte oder eine versetzte zweite Scheibe
- Glas in einer frei gewählten Farbe
- Vier neue Stile: Rauchglas, Wasserklar, Farbglas und Schichtglas
- Vorschau im Editor auf hellem, dunklem und buntem Hintergrund

Oberfläche:

- Liquid Glass in der ganzen App. Knöpfe schwellen unter dem Finger an, wölben sich und federn nach
- Tab-Leiste, Umschalter, Schalter und Regler haben einen Tropfen, der sich ziehen lässt und dabei zur Linse wird
- Glas ohne gemalte Ränder und Glanz: Der Rand bricht und spiegelt nur, was wirklich dahinter und daneben liegt
- Farben des Hintergrundbilds schimmern hinter jeder Ansicht

Gezeichnete Symbole bleiben erhalten, für die neuen Stile ist keine neue Zeichnung nötig.

## 1.1.0

- Anmeldung mit ChatGPT direkt auf dem Handy: Code kopieren, im Browser bestätigen, fertig. Ohne Schlüssel und ohne Heimserver

Die App bringt dafür die Codex CLI von OpenAI mit und ist deshalb deutlich größer. Codex zeichnet mit `gpt-image-2`. Die Modelle `gpt-image-2.6-flare` und `gpt-image-2.6-sunburst` gibt es über die OpenAI-API mit eigenem Schlüssel.

Voraussetzung ist Android 12, für die Anmeldung mit ChatGPT ein 64-Bit-Prozessor. Zum Installieren die APK auf dem Handy öffnen und die Installation aus dieser Quelle erlauben. Auf Galaxy-Geräten kann dafür der Auto Blocker ausgeschaltet werden müssen.

## 1.0.0

- Liest alle startbaren Apps und remastert ihre Icons in Glas, einzeln oder als Batch
- Fünf Stile: Originalglas, Nachtglas, Klarglas, Wandton und Softform, dazu eigene Stile mit Import und Export
- Material mit Live-Reglern für Glasstärke, Farbton, Helligkeit, Rundung und Symbolgröße
- Prompts für das ganze Set und für einzelne Apps, dazu optionale Referenzbilder
- Drei Anbieter: OpenAI-API, Codex-Bridge für den Heimserver und ein Offline-Test
- Drei Proben vor jedem Batch, Kostenschätzung, Limit, Pause und Fortsetzen
- Baut und signiert das Icon-Pack auf dem Gerät und führt zu Theme Park

Voraussetzung ist Android 12. Zum Installieren die APK auf dem Handy öffnen und die Installation aus dieser Quelle erlauben. Auf Galaxy-Geräten kann dafür der Auto Blocker ausgeschaltet werden müssen.
