# Web

`assets/web/liquid-glass.js` ist ein ES-Modul ohne Abhängigkeiten, dazu gehört `liquid-glass.css`. `assets/web/demo.html` zeigt alles zusammen und läuft über jeden lokalen Webserver.

## Einbauen

```html
<link rel="stylesheet" href="liquid-glass.css">

<button class="lg-button" data-lg="control">Teilen</button>
<button class="lg-button lg-primary" data-lg="control">Weiter</button>

<div data-lg="track" role="tablist" aria-label="Bereiche">
  <button role="tab" aria-selected="true"><svg …/>Start</button>
  <button role="tab" aria-selected="false"><svg …/>Suche</button>
</div>

<button data-lg="switch" role="switch" aria-checked="false" aria-label="Benachrichtigungen"></button>

<script type="module">
  import { liquidGlass } from "./liquid-glass.js";
  liquidGlass();
</script>
```

| `data-lg` | Ergebnis | Ereignis |
| --- | --- | --- |
| `control` | Knopf oder kleine Gruppe | wie gewohnt `click` |
| `bar` | größere schwebende Fläche | – |
| `sheet` | dichtes Glas für Text | – |
| `track` | Auswahl mit Tropfen, `role="tablist"` oder `radiogroup` | `lg-select` mit `detail.index` |
| `switch` | Schalter | `lg-change` mit `detail.checked` |

Farben über die Variablen am Anfang der CSS-Datei, Dunkel mit `data-lg-theme="dark"` an `<html>`.

## Wie die Brechung entsteht

`backdrop-filter: url(#filter)` wendet einen SVG-Filter auf alles hinter dem Element an. Eine Karte in Größe des Elements sagt `feDisplacementMap`, wohin jeder Punkt verschoben wird: Rot für x, Grün für y, 127,5 heißt „bleibt“. Der Filter sieht nur, was genau hinter dem Element liegt. Für Tropfen und Schalter ragt das Element deshalb unsichtbar über die Form hinaus (`pad` in JS, `inset` und `clip-path` in CSS, beide Werte gleich halten). Drei leicht verschieden starke Durchgänge für Rot, Grün und Blau ergeben die Farbsäume.

Das können nur Chromium-Browser, also Chrome, Edge und Samsung Internet. Safari und Firefox kennen den SVG-Teil nicht und bekommen Unschärfe mit getönter Fläche. Das ist bereits eingebaut. In der Beschreibung für den Nutzer ehrlich erwähnen.

## React und andere

Die Funktionen einzeln auf das echte Element anwenden, nachdem es im Dokument steht:

```jsx
export function LiquidTabs({ items, value, onChange }) {
  const ref = useRef(null);
  const api = useRef(null);
  useEffect(() => { api.current ??= track(ref.current); }, []);
  useEffect(() => { api.current.select(value, false); }, [value]);
  useEffect(() => {
    const node = ref.current;
    const listen = (event) => onChange(event.detail.index);
    node.addEventListener("lg-select", listen);
    return () => node.removeEventListener("lg-select", listen);
  }, [onChange]);
  return (
    <div ref={ref} role="tablist">
      {items.map((item, index) => <button key={item.id} role="tab" aria-selected={index === 0}>{item.icon}{item.label}</button>)}
    </div>
  );
}
```

`glass` und `track` fügen eigene Kinder ein. Deshalb die Einträge eines `track` nach dem Start nicht mehr austauschen, sondern bei einer anderen Liste mit neuem `key` neu aufbauen.

## Tempo

- Bei jeder Bewegung rechnet der Browser alle Glasflächen auf dem Schirm neu, auch die ruhenden. Jede weitere Fläche kostet also immer.
- Verschiebungskarten in einfacher Auflösung lassen. Er packt sie bei jedem Bild neu aus, vierfach feine Karten machen die Seite rund fünfmal langsamer.
- `backdrop-filter` ganz abschalten, wenn die Linse unsichtbar ist. Ein Filter mit Stärke null kostet so viel wie ein sichtbarer.

## Stolpersteine

- **Treppenstufen in der Linse:** `feDisplacementMap` überspringt Bildpunkte. Ein knapper Bildpunkt Unschärfe danach glättet sie (`crisp`).
- **Flackernde Außenkante:** Bei halben Bildpunkten bleibt die äußerste Reihe ungefiltert. Das Element deshalb etwas größer anlegen und mit `clip-path` beschneiden.

- **Kein `overflow: hidden`, `filter`, `opacity` oder `mask` an Eltern des Glases.** Sie bilden einen neuen Bezug, und `backdrop-filter` sieht dann nur noch bis dorthin.
- **`transform` am Glas selbst ist in Ordnung,** die Komponenten setzen es für die Verformung. Zum Platzieren einen Wrapper nehmen, sonst überschreibt es die eigene Lage.
- **Abstand zum Fensterrand:** Leisten mit Tropfen und Schalter mindestens 26 px vom Rand entfernt halten. Der Browser schneidet das Bild hinter dem Glas dort ab, und die Linse verrutscht oder zeigt eine dunkle Linie.
- **Screenshots:** Immer das ganze Fenster aufnehmen und danach zuschneiden, sonst entsteht derselbe Fehler nur im Bild.
- **Senkrechtes Scrollen** bleibt dank `touch-action: pan-y` möglich.
- **Größe:** Karten für bildschirmfüllende Flächen kosten beim Aufbau spürbar Zeit. Für Blätter ist `sheet` gedacht, nicht für ganze Seiten.
