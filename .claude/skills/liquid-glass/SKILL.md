---
name: liquid-glass
description: Baut lebendiges Liquid Glass in Apps und Webseiten ein – Glasflächen mit echter Lichtbrechung am Rand, die unter dem Finger anschwellen, leuchten und natürlich nachfedern, dazu Tab-Leisten, Umschalter und Schalter mit ziehbarem Tropfen. Fertige, erprobte Bausteine für Jetpack Compose und Web (React, Vue, reines HTML), Anleitung für SwiftUI, Flutter und React Native sowie für Glas in stehenden Bildern wie App-Icons. Immer verwenden, wenn jemand Liquid Glass, Glass UI, Glasoptik, Glassmorphism, Frosted Glass, einen Look wie iOS 26 oder neuer, durchsichtige schwebende Leisten oder flüssige, federnde Apple-artige Animationen möchte. Use for any request to build, restyle or animate UI with liquid glass, glassmorphism, refraction, translucent toolbars or springy Apple-style motion, even if the user only says "make it look like glass" or "like iOS".
---

# Liquid Glass

Glas überzeugt, wenn drei Dinge zusammenkommen: Es **bricht**, was hinter ihm liegt, es **reagiert** auf Berührung wie ein weicher Körper, und es **hält sich zurück**, wo gelesen wird. Unschärfe allein ergibt Milchglas. Der Unterschied steckt im Rand.

## Vorgehen

1. **Plattform bestimmen und Bausteine übernehmen.** Nicht neu erfinden: Die Dateien in `assets/` sind auf echten Geräten erprobt.

   | Ziel | Lesen | Übernehmen |
   | --- | --- | --- |
   | Android mit Compose | `references/compose.md` | `assets/compose/*.kt` |
   | Web, auch React und Vue | `references/web.md` | `assets/web/liquid-glass.{css,js}` |
   | iOS, macOS, Flutter, React Native, andere | `references/andere.md` | – |
   | Icons, Logos, stehende Bilder | `references/bilder.md` | – |

2. **Farben der Anwendung einsetzen.** Akzent, Schrift und Grund kommen aus dem vorhandenen Design. Die Werte für das Glas selbst bleiben.
3. **Ebenen trennen.** Inhalt unten, schwebende Bedienelemente oben. Glas kann nur brechen, was in einer anderen Ebene liegt.
4. **Bedienelemente umstellen,** angefangen bei denen, die über Inhalt schweben. Danach ziehbare Auswahlen und Schalter, zuletzt Hauptaktionen als getöntes Glas.
5. **Ansehen und anfassen.** Siehe „Prüfen“. Glas lässt sich nicht aus dem Code beurteilen.

## Das Material

Die Werte gelten für alle Plattformen (dp, pt oder CSS-px). Sie sind aufeinander abgestimmt, darum gemeinsam ändern.

| Fläche | Unschärfe | Tiefe der Wölbung | Stärke der Brechung | Wächst beim Drücken um |
| --- | --- | --- | --- | --- |
| Knopf, kleine Gruppe | 5 | 14 | 26 | 7 |
| Leiste | 9 | 20 | 38 | 5 |
| Blatt mit Text | 40 | 22 | 34 | 0 |

- **Wenig Unschärfe, wenig Füllung.** Der häufigste Fehler ist zu viel von beidem. Die Farben dahinter sollen erkennbar durchziehen und am Rand zerfließen. Füllung rund 28 % beim klaren Glas, bei Leisten etwa die Hälfte, bei Blättern über 80 %, weil dort gelesen wird.
- **Nur der Rand bricht.** Innen ist das Glas flach. Die Verschiebung wächst zum Rand wie ein Kreisbogen: `1 - sqrt(1 - t²)` mit `t` von 0 (Beginn der Wölbung) bis 1 (Kante).
- **Etwas mehr Sättigung** (etwa 1,5-fach) gleicht aus, dass Unschärfe Farben grau macht.
- **Glanzkante statt Rahmen.** Zwei Lichtbögen an gegenüberliegenden Ecken, dazwischen läuft die Linie aus. Ein gleichmäßiger weißer Rahmen sieht nach Kasten aus, nicht nach Glas.
- **Weicher Schatten** (Radius 22, Versatz 6, 13 % im Hellen, 34 % im Dunklen). Er trennt Glas vom Inhalt, ohne es schwer zu machen.
- **Die Hauptaktion ist getöntes Glas:** Akzentfarbe mit 86 % Deckkraft. Höchstens eine je Ansicht.

## Die Bewegung

Alles bewegt sich mit Federn, nie mit festen Zeiten. Federn lassen sich mitten in der Bewegung umlenken und behalten ihr Tempo, genau das wirkt natürlich.

| Feder | Dämpfung | Steifigkeit | Wofür |
| --- | --- | --- | --- |
| follow | 0,90 | 1300 | hinter dem Finger her |
| swell | 0,70 | 700 | Anschwellen beim Drücken |
| liquid | 0,58 | 300 | Loslassen, Einrasten, Auftauchen |

- **Drücken:** Die Fläche wächst um eine feste Strecke, nicht um einen Anteil. Große Leisten würden sonst springen. Unter dem Finger sammelt sich Licht. Glas wird beim Drücken größer und heller, nie kleiner und dunkler.
- **Ziehen:** Die Fläche folgt zäh, `tanh(weg / (2,4 · kurze Seite)) · 0,16 · kurze Seite`. Sie dehnt sich in Zugrichtung und wird quer dazu schmaler, das Volumen bleibt ungefähr gleich.
- **Tropfen:** In Ruhe eine ruhige Markierung. Angefasst oder unterwegs hebt er sich ab, verliert seine Farbe und wird zur Linse. Seine Dehnung kommt aus dem tatsächlichen Tempo. Der Inhalt färbt sich genau dort um, wo der Tropfen ist, denn er zeigt eine zweite Fassung der Einträge in der Akzentfarbe.
- **Austausch:** Schwebendes Glas verschwindet nicht einfach. Es zieht sich auf 86 % zusammen, das neue quillt ab 78 % aus derselben Stelle.
- **Licht folgt der Neigung** des Geräts, stark geglättet und in Stufen von 2,5°. Man soll es spüren, nicht bemerken.
- **Haptik** beim Wechsel auf einen neuen Eintrag, nicht bei jeder Berührung.

## Wo Glas hingehört

Glas ist die Ebene der Bedienung. Listen, Texte und Karten bleiben ruhige Flächen, sonst verliert das Auge den Halt.

- **Glas nicht auf Glas stapeln.** Knöpfe in einem Blatt tönen, statt noch einmal die Seite dahinter zu brechen, das wirkt wie ein Loch. In der Compose-Fassung erledigt das `OnGlass`.
- **Es braucht etwas zu brechen.** Über einfarbigem Grund sieht das beste Glas nach nichts aus. Dann hilft ein leiser Farbschimmer hinter der Seite, zwei bis drei weiche Lichtflecken mit höchstens 30 % Deckkraft, möglichst aus Farben der Anwendung.
- **Lesbarkeit geht vor.** Schrift auf Glas braucht den vollen Kontrast in Hell und Dunkel, auch wenn gerade ein weißes oder schwarzes Element darunter durchläuft. Reicht er nicht: mehr Füllung, nicht mehr Unschärfe.

## Rücksicht

Diese Punkte gehören zum Einbau, nicht auf eine spätere Liste. Die Bausteine bringen sie mit, eigene Ergänzungen müssen sie einhalten.

- **Transparenz reduziert:** deckende Flächen in gleicher Form.
- **Bewegung reduziert:** keine Verformung und kein Nachfedern, Zustände wechseln sofort. Das Leuchten darf bleiben.
- **Ohne Brechung** (alte Android-Versionen, Safari, Firefox) bleibt Unschärfe mit Glanzkante. Das ist eine gute Fassung, kein Fehlerfall.
- **Bedienhilfen:** Die zweite Fassung der Einträge im Tropfen ist vor Vorlesehilfen verborgen. Rollen, Zustände, Tastatur und Trefferflächen ab 44 bleiben wie bei gewöhnlichen Elementen.

## 120 Bilder pro Sekunde

Das Budget sind 8 ms je Bild. Was es hält:

- Bewegungswerte nur beim Zeichnen lesen, nie im Aufbau der Oberfläche. In Compose heißt das `graphicsLayer {}` und `drawBackdrop {}`, im Web `transform` und CSS-Variablen.
- Filter und Verschiebungskarten nur bei neuer Größe bauen, nicht je Bild.
- Wenige Glasflächen gleichzeitig. Fünf schwebende sind völlig in Ordnung, Glas in jeder Zeile einer langen Liste nicht.
- In Ruhe steht alles. Keine Endlosschleifen, die den Akku leeren.

## Prüfen

- Hinter dem Glas durchscrollen: Zerfließen Farben am Rand, bleibt Schrift lesbar?
- Drücken, halten, ziehen, loslassen, und mitten in der Bewegung umlenken. Nichts darf springen.
- Den Tropfen ziehen und auf halbem Weg anhalten. Tippen muss weiterhin funktionieren. Ein häufiger Fehler: Der Knopf darunter verbraucht die Berührung, und das Ziehen beginnt nie.
- Hell und Dunkel, reduzierte Bewegung, reduzierte Transparenz.
- Bilder aufnehmen, in Ruhe **und** während der Bewegung, und wirklich ansehen.
