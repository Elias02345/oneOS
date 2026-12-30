# Glas in stehenden Bildern

Für App-Icons, Logos und Grafiken. Ein Bild kennt nicht, was hinter ihm liegt. Es kann den Hintergrund deshalb **tönen, aber nicht brechen**. Das offen sagen, falls jemand echte Brechung auf dem Homescreen erwartet.

## Durchsichtigkeit

- Sie steckt im Alphakanal: Deckkraft der Scheibe = 1 minus Transparenz. Dunkles Glas mit 50 % nimmt von selbst den Ton des Hintergrunds an.
- Oben etwas dichter als unten (±12 Prozentpunkte), dort fängt Glas mehr Licht.
- Licht und Schatten müssen die Deckkraft örtlich **erhöhen**. Weiß mit 10 % Deckkraft leuchtet nicht.
- Durchsichtige Flächen ohne Rahmen: zwei Lichtbögen an gegenüberliegenden Ecken und eine leicht dichtere Wölbung zum Rand.

## Symbol aus Glas

- Innen klarer, am Rand dichter und heller. Ein heller Saum auf der Schattenseite, dort sammelt sich durchgeleitetes Licht.
- Unter dem Symbol keinen eigenen Schatten durchscheinen lassen.
- Schwarz auf fast unsichtbarem Glas zur Mitte der Helligkeit rücken, sonst verschwindet es auf dunklem Grund.
- Große, einfache Formen. Feine Linien gehen im Glas unter.

## Mehrere Scheiben

Hier ist echte Brechung möglich, denn die hintere Scheibe ist Teil des Bildes:

1. Hintere Scheibe fertig zeichnen, verwandter Farbton (etwa 26° gedreht, heller).
2. Innerhalb der vorderen Scheibe weichgezeichnet und zum Rand hin verschoben abtasten.
3. Vordere Scheibe samt Schatten darüberlegen.

Alphawerte vor dem Weichzeichnen einrechnen (premultiplied), sonst entstehen dunkle Säume.

## Beurteilen

Immer auf vier Hintergründen nebeneinander ansehen: hell, dunkel, bunt, einfarbig satt. Farben in OKLCH rechnen, dann bleiben Helligkeit und Ton getrennt steuerbar.
