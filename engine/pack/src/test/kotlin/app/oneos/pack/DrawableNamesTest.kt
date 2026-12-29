package app.oneos.pack

import app.oneos.model.LauncherKey
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DrawableNamesTest {
    @Test
    fun `zwei Launcher-Einträge einer App bekommen eigene Namen`() {
        val names = DrawableNames.assign(
            listOf(
                LauncherKey("com.example.maps", "com.example.maps.Maps"),
                LauncherKey("com.example.maps", "com.example.maps.Driving"),
            ),
        )
        assertThat(names.values).containsExactly("i_com_example_maps_maps", "i_com_example_maps_driving")
    }

    @Test
    fun `gleiche Kurzform wird durch eine Nummer getrennt`() {
        val names = DrawableNames.assign(listOf(LauncherKey("a.b", "x.Main"), LauncherKey("a.b", "y.Main")))
        assertThat(names.values).containsExactly("i_a_b_main", "i_a_b_main_2")
    }

    @Test
    fun `Namen hängen nicht von der Reihenfolge ab`() {
        val keys = listOf(LauncherKey("a.b", "x.Main"), LauncherKey("a.b", "y.Main"), LauncherKey("c.d", "z.Äpfel"))
        assertThat(DrawableNames.assign(keys.reversed())).isEqualTo(DrawableNames.assign(keys))
    }

    @Test
    fun `Namen sind gültige Ressourcennamen`() {
        val names = DrawableNames.assign(listOf(LauncherKey("com.Example.App", "com.Example.App\$Übung-1")))
        assertThat(names.values.single()).matches("[a-z][a-z0-9_]*")
    }
}
