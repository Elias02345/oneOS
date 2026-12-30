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
- Ältere Systeme: `.ultraThinMaterial` in einer Kapsel, ohne gezeichneten Rand.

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

// Wie weit ein senkrechter Blick im Glas zur Seite wandert. u: 0 in der flachen Mitte, 1 an der Kante.
float bend(float ior, float nz, float nxy) {
    float eta = 1.0 / ior;
    float k = eta * nz - sqrt(max(1.0 - eta * eta * (1.0 - nz * nz), 0.0));
    return k * nxy / (eta - k * nz);
}

// n: Richtung nach außen. Liefert, von wo das Glas liest, und in mirror den Anteil der Spiegelung.
vec2 refracted(vec2 p, vec2 n, float inside, float bevel, float depth, float ior, out float mirror) {
    float u = clamp(1.0 - inside / bevel, 0.0, 0.995);
    float rest = 1.0 - u * u * u * u;
    float slope = u * u * u / pow(rest, 0.75);
    float nz = inversesqrt(1.0 + slope * slope);
    mirror = pow(1.0 - nz, 3.0);
    return p + n * bend(ior, nz, slope * nz) * depth * pow(rest, 0.25);
}
```

Erst weichzeichnen, dann brechen. `inside` ist der Abstand zur Kante, also `-sdf(...)`. Für Farbsäume dreimal lesen, mit `ior` 1,46, 1,50 und 1,54. Mit `mirror` die Farbe einmischen, die 22 Punkte weiter außen in Richtung `n` liegt.
