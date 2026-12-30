---
name: liquid-glass
description: Baut lebendiges Liquid Glass in Apps und Webseiten ein – Glasflächen mit echter Lichtbrechung am Rand, die unter dem Finger anschwellen, sich wölben und natürlich nachfedern, dazu Tab-Leisten, Umschalter und Schalter mit ziehbarem Tropfen. Fertige, abgestimmte Bausteine für Jetpack Compose und Web (React, Vue, reines HTML), Anleitung für SwiftUI, Flutter und React Native sowie für Glas in stehenden Bildern wie App-Icons. Immer verwenden, wenn jemand Liquid Glass, Glass UI, Glasoptik, Glassmorphism, Frosted Glass, einen Look wie iOS 26 oder neuer, durchsichtige schwebende Leisten oder flüssige, federnde Apple-artige Animationen möchte. Use for any request to build, restyle or animate UI with liquid glass, glassmorphism, refraction, translucent toolbars or springy Apple-style motion, even if the user only says "make it look like glass" or "like iOS".
---

# Liquid Glass

Glas überzeugt, wenn drei Dinge zusammenkommen: Es **bricht**, was hinter ihm liegt, es **reagiert** auf Berührung wie ein weicher Körper, und es **hält sich zurück**, wo gelesen wird. Unschärfe allein ergibt Milchglas.

Der wichtigste Grundsatz: **Licht wird gerechnet, nie gemalt.** Keine weiße Kante, kein aufgelegter Glanz, kein Leuchtfleck, kein innerer Schatten. Der Rand entsteht allein daraus, dass das Glas echte Farben bricht und spiegelt. Über ruhigem Grund verschwindet er deshalb, neben bunten Inhalten leuchtet er in deren Farben.

## Vorgehen

1. **Plattform bestimmen und Bausteine übernehmen.** Nicht neu erfinden: In den Dateien unter `assets/` sind Material, Bewegung und Bedienhilfen bereits aufeinander abgestimmt.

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

| Fläche | Unschärfe | Breite der Wölbung | Dicke | Wächst beim Drücken um |
| --- | --- | --- | --- | --- |
| Knopf, kleine Gruppe | 3 | 16 | 24 | 7 |
| Leiste | 5 | 24 | 34 | 5 |
| Blatt mit Text | 40 | 26 | 30 | 0 |
| Tropfen angehoben | 0 | 20 | −8 | ein Drittel |

- **Wenig Unschärfe, nichts Milchiges.** Der häufigste Fehler ist zu viel Weiß oder Grau im Glas. Farben dahinter sollen klar durchziehen und am Rand zerfließen.
- **Nur der Rand bricht.** Innen ist das Glas flach. Das Profil liegt zwischen Kreis und Rechteck (`(1 - u⁴)^¼`), dadurch läuft es ohne sichtbaren Knick in die Mitte. Die Ablenkung folgt Snellius mit Brechzahl 1,5, je Farbkanal leicht verschieden (1,46 / 1,50 / 1,54). Daraus entstehen feine Farbsäume.
- **Der Rand spiegelt seine Umgebung.** Je steiler die Fläche, desto mehr zeigt sie, was neben dem Glas liegt (Fresnel). Dichtes und getöntes Glas spiegelt fast nicht, sonst wirkt es umrandet.
- **Dunkles Glas dämpft Helles stärker als satte Farben:** `farbe / (1 + 1,3 · helligkeit)`. So bleibt weiße Schrift über weißen Inhalten lesbar, ohne dass das Glas stumpf wird.
- **Helles Glas hebt die Helligkeit an,** statt Weiß darüberzulegen: überwiegend `farbe + (ziel - helligkeit)`. Die Farben bleiben stehen.
- **Weicher Schatten** (Radius 24, Versatz 7, 13 % im Hellen, 30 % im Dunklen). Er ist die einzige Zutat neben dem Glas selbst und trennt es vom Inhalt.
- **Die Hauptaktion ist getöntes Glas:** Akzentfarbe mit 82 % Deckkraft. Höchstens eine je Ansicht.

## Die Bewegung

Alles bewegt sich mit Federn, nie mit festen Zeiten. Federn lassen sich mitten in der Bewegung umlenken und behalten ihr Tempo, genau das wirkt natürlich.

| Feder | Dämpfung | Steifigkeit | Wofür |
| --- | --- | --- | --- |
| follow | 0,90 | 1300 | hinter dem Finger her |
| swell | 0,70 | 700 | Anschwellen beim Drücken |
| liquid | 0,58 | 300 | Loslassen, Einrasten, Auftauchen |

- **Drücken:** Die Fläche wächst um eine feste Strecke, nicht um einen Anteil. Große Leisten würden sonst springen. Dabei wölbt sie sich um 45 % stärker und bricht sichtbar mehr. Das ist die Rückmeldung, ein Leuchtfleck ist nicht nötig. Glas wird beim Drücken größer, nie kleiner.
- **Ziehen:** Die Fläche folgt zäh, `tanh(weg / (2,4 · kurze Seite)) · 0,16 · kurze Seite`. Sie dehnt sich in Zugrichtung und wird quer dazu schmaler, das Volumen bleibt ungefähr gleich.
- **Tropfen:** In Ruhe eine leicht hellere Fläche mit Schatten, ohne Linse. Angefasst oder unterwegs hebt er sich ab, verliert seine Farbe und wird zur Linse. Der Wechsel geschieht bei Stärke null, deshalb sieht man ihn nicht. Seine Dehnung kommt aus dem tatsächlichen Tempo.
  - **Er bricht alles unter sich,** auch Schrift und Icons der Leiste. Die Einträge gibt es dafür ein zweites Mal in der Akzentfarbe, und zwar unter dem Glas. Liegen sie im Tropfen oder darüber, wirkt er flach, und Schrift wird an seinem Rand hart abgeschnitten.
  - **Er zieht den Rand herein, statt ihn zu spiegeln** (negative Dicke in der Tabelle). So wird Schrift gestaucht, nie umgeklappt, und die Kante der Leiste läuft gebogen durch ihn hindurch.
  - **Seine Farbe reicht unter dem Glas weit über die Leiste hinaus.** Endet sie an deren Innenkante, zeigt sich beim Überschwingen ein gerader Kasten.
  - **Er ragt deutlich über die Spur hinaus,** auf einer 64 hohen Leiste rund 78 hoch. Steht er nur knapp über, wirkt es wie ein Versehen und verdeckt die Kante, statt sie zu zeigen.
- **Schalter und Regler:** In Ruhe ein weißer Knopf, 38 × 24 auf einer Spur von 64 × 28. Angefasst wächst er auf etwa 57 × 38 und wird völlig klar. Beim kurzen Tippen bleibt er gut 150 ms so, sonst sieht man es nie.
- **Austausch:** Schwebendes Glas verschwindet nicht einfach. Es zieht sich auf 86 % zusammen, das neue quillt ab 78 % aus derselben Stelle.
- **Haptik** beim Wechsel auf einen neuen Eintrag, nicht bei jeder Berührung.

## Wo Glas hingehört

Glas ist die Ebene der Bedienung. Listen, Texte und Karten bleiben ruhige Flächen, sonst verliert das Auge den Halt.

- **Glas nicht auf Glas stapeln.** Knöpfe in einem Blatt tönen, statt noch einmal die Seite dahinter zu brechen, das wirkt wie ein Loch. In der Compose-Fassung erledigt das `OnGlass`.
- **Es braucht etwas zu brechen.** Über einfarbigem Grund sieht das beste Glas nach nichts aus. Dann hilft ein leiser Farbschimmer hinter der Seite, zwei bis drei weiche Lichtflecken mit höchstens 30 % Deckkraft, möglichst aus Farben der Anwendung.
- **Lesbarkeit geht vor.** Schrift auf Glas braucht den vollen Kontrast in Hell und Dunkel, auch wenn gerade ein weißes oder schwarzes Element darunter durchläuft. Reicht er nicht: mehr Füllung, nicht mehr Unschärfe.

## Rücksicht

Diese Punkte gehören zum Einbau, nicht auf eine spätere Liste. Die Bausteine bringen sie mit, eigene Ergänzungen müssen sie einhalten.

- **Transparenz reduziert:** deckende Flächen in gleicher Form.
- **Bewegung reduziert:** keine Verformung und kein Nachfedern, Zustände wechseln sofort. Die stärkere Wölbung beim Drücken darf bleiben.
- **Ohne Brechung** (alte Android-Versionen, Safari, Firefox) bleibt Unschärfe mit getönter Fläche. Das ist eine gute Fassung, kein Fehlerfall.
- **Bedienhilfen:** Die zweite Fassung der Einträge im Tropfen ist vor Vorlesehilfen verborgen. Rollen, Zustände, Tastatur und Trefferflächen ab 44 bleiben wie bei gewöhnlichen Elementen.

## 120 Bilder pro Sekunde

Das Budget sind 8 ms je Bild. Was es hält:

- Bewegungswerte nur beim Zeichnen lesen, nie im Aufbau der Oberfläche. In Compose heißt das `graphicsLayer {}` und `drawBackdrop {}`, im Web `transform` und CSS-Variablen.
- **Nur rechnen, was man sieht.** Die Linse im Tropfen und im Schalter läuft allein während der Bewegung. Eine ruhende Fläche sieht gleich aus und kostet fast nichts.
- Filter und Verschiebungskarten nur bei neuer Größe bauen, nicht je Bild.
- Messen statt vermuten: Bilder je Sekunde beim Scrollen, beim Ziehen und mit abgeschalteten Filtern vergleichen.
- Wenige Glasflächen gleichzeitig. Fünf schwebende sind völlig in Ordnung, Glas in jeder Zeile einer langen Liste nicht.
- In Ruhe steht alles. Keine Endlosschleifen, die den Akku leeren.

## Prüfen

- Hinter dem Glas durchscrollen: Zerfließen Farben am Rand, bleibt Schrift lesbar?
- Drücken, halten, ziehen, loslassen, und mitten in der Bewegung umlenken. Nichts darf springen.
- Den Tropfen ziehen und auf halbem Weg zwischen zwei Einträgen anhalten: Beide Beschriftungen müssen gebogen und lesbar darin liegen. Tippen muss weiterhin funktionieren. Ein häufiger Fehler: Der Knopf darunter verbraucht die Berührung, und das Ziehen beginnt nie.
- Auf den Rand achten: Ist irgendwo eine gleichmäßige Linie zu sehen, ist noch etwas gemalt oder die Spiegelung zu stark.
- Weiße und schwarze Inhalte unter die Schrift schieben und den Kontrast ausrechnen, mindestens 4,5.
- Hell und Dunkel, reduzierte Bewegung, reduzierte Transparenz.
- Bilder aufnehmen, in Ruhe **und** während der Bewegung, und wirklich ansehen.
