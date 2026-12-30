# SwiftUI, Flutter, React Native und andere

Für diese Plattformen liegen keine fertigen Bausteine bei. Vor dem Einbau die aktuelle Dokumentation prüfen, Namen und Versionen ändern sich schnell. Werte für Material und Federn stehen in `SKILL.md`.

## SwiftUI ab iOS 26 und macOS 26

Apple liefert das Material selbst, nichts nachbauen.

```swift
GlassEffectContainer(spacing: 12) {
    HStack(spacing: 12) {
        Button("Teilen") {}.buttonStyle(.glass)
        Button("Weiter") {}.buttonStyle(.glassProminent)
    }
}

Label("Karte", systemImage: "map")
    .padding()
    .glassEffect(.regular.tint(.accentColor.opacity(0.4)).interactive(), in: .capsule)
```

- `GlassEffectContainer` lässt nahe Flächen verschmelzen und ist nötig, damit Glas nicht auf Glas liegt.
- `glassEffectID(_:in:)` mit einem `@Namespace` verwandelt Flächen ineinander.
- `TabView`, `NavigationStack` und `toolbar` bekommen Glas von allein. Eigene Hintergründe dort entfernen.
- Ältere Systeme: `.ultraThinMaterial` in einer Kapsel, dazu eine Glanzkante als `strokeBorder` mit Verlauf.

## Flutter

- Unschärfe mit `BackdropFilter(filter: ImageFilter.blur(...))` in einem `ClipRRect`.
- Brechung mit einem Fragment-Shader über `ImageFilter.shader`, das setzt Impeller voraus. Formel für den Rand aus `SKILL.md`.
- Federn mit `SpringSimulation(SpringDescription.withDampingRatio(mass: 1, stiffness: 300, ratio: 0.58), ...)`.

## React Native

- iOS: Pakete, die das Systemmaterial einbinden, dem Nachbau vorziehen.
- Android: ein natives Modul mit den Compose-Bausteinen oder ein Shader mit React Native Skia.
- Federn mit Reanimated: `withSpring(ziel, { mass: 1, stiffness: 300, damping: 20 })`. Reanimated erwartet die absolute Dämpfung: `2 · Verhältnis · sqrt(Steifigkeit)`, also 20 für liquid, 37 für swell und 65 für follow.

## Eigene Shader (GLSL, AGSL, Metal, WGSL)

```glsl
// p: Punkt relativ zur Mitte, b: halbe Größe, r: Eckenradius
float sdf(vec2 p, vec2 b, float r) {
    vec2 q = abs(p) - b + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

// d < 0 innen. Liefert, von wo das Glas an dieser Stelle liest.
vec2 refracted(vec2 p, vec2 b, float r, float depth, float amount) {
    float d = sdf(p, b, r);
    float t = clamp(1.0 + d / depth, 0.0, 1.0);
    float bend = 1.0 - sqrt(1.0 - t * t);
    vec2 e = vec2(0.5, 0.0);
    vec2 n = normalize(vec2(sdf(p + e.xy, b, r) - sdf(p - e.xy, b, r), sdf(p + e.yx, b, r) - sdf(p - e.yx, b, r)) + 1e-5);
    return p - n * bend * amount;
}
```

Erst weichzeichnen, dann brechen. Für Farbsäume dreimal lesen, mit `amount` mal 0,88, 1,0 und 1,12.
