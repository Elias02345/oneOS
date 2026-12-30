# Jetpack Compose

Grundlage ist die Bibliothek [Backdrop](https://github.com/Kyant0/AndroidLiquidGlass) von Kyant (Apache-2.0). Sie zeichnet den Inhalt auf und bricht ihn mit einem Laufzeit-Shader. Die Dateien in `assets/compose` setzen Verhalten und Bedienelemente darauf.

## Einbauen

```kotlin
implementation("io.github.kyant0:backdrop:2.0.2")
implementation("androidx.lifecycle:lifecycle-runtime-compose:<Version des Projekts>")
```

`compileSdk` 36 oder neuer, `minSdk` 31 für die Unschärfe. Brechung gibt es ab Android 13, darunter bleibt automatisch Unschärfe. Haptik braucht `android.permission.VIBRATE`, der Neigungssensor keine Berechtigung.

Alle Dateien aus `assets/compose` in ein Paket des Projekts kopieren und `package liquidglass` anpassen.

| Datei | Inhalt |
| --- | --- |
| `Glass.kt` | `LiquidGlassTheme`, `GlassStage`, `Modifier.glass`, `OnGlass`, Rückfallstufen |
| `Liquid.kt` | Verhalten unter dem Finger: `rememberLiquid`, `Modifier.liquidTouch` |
| `LiquidTrack.kt` | Spur mit Tropfen, Grundlage eigener Auswahlen |
| `LiquidSwap.kt` | Austausch von schwebendem Glas |
| `Components.kt` | `LiquidButton`, `LiquidTabBar`, `LiquidSegments`, `LiquidSwitch` |
| `Light.kt`, `Motion.kt` | Licht nach Neigung, Federn, Haptik |

## Aufbau

```kotlin
LiquidGlassTheme(GlassColors(isDark, accent, onAccent, ink, inkSoft, well)) {
    GlassStage(
        content = { Feed() },                       // wird aufgezeichnet
        overlay = {                                 // bricht, was darunter liegt
            LiquidTabBar(
                count = 3, selected = tab, onSelect = { tab = it },
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 10.dp),
            ) { index, active -> TabItem(index, if (active) accent else ink) }
        },
    )
}
```

- `glass()` ohne `tint` gehört ins `overlay`. Im `content` gibt es nichts zu brechen, dort wird es eine deckende Fläche. Mit `tint` funktioniert es überall.
- Eine Glasfläche darf nie in der Ebene liegen, die sie selbst aufzeichnet. Das endet in einer Endlosschleife beim Zeichnen.
- `item` wird zweimal gezeichnet, darum darin keinen Zustand halten und nichts laden.

## Eigene Flächen

```kotlin
val liquid = rememberLiquid(appear = true)          // entsteht beim ersten Zeigen
Box(
    Modifier.size(48.dp)
        .liquidTouch(liquid)                        // vor glass, sonst verformt sich der Bezug
        .glass(CapsuleShape, liquid = liquid)
        .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick),
)
```

Nur `RoundedCornerShape` und verwandte Formen, der Shader kennt keine anderen. `indication = null`, weil das Leuchten die Rückmeldung ist.

## Stolpersteine

- **Ziehen beginnt nie:** `awaitFirstDown` im Durchgang `Initial` sieht danach noch, wie `clickable` die Berührung verbraucht, und bricht ab. Den Standard-Durchgang `Main` nehmen.
- **`GlassStage` braucht eine feste Größe.** In einer umschließenden Box ohne Größe fällt sie auf null zusammen.
- **Überstrahlte Leisten:** `glow` je Größe abstufen, große Flächen vertragen nur gut 40 %.
- **Screenshot-Tests:** Roborazzi mit `robolectric.pixelCopyRenderMode=hardware`, sonst fehlen Unschärfe und Brechung. Nach simulierten Berührungen auf Ruhe warten.
