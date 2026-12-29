package app.oneos

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Ansichten der App. Die ersten drei sind die Bereiche der Tab-Leiste. */
@Serializable
sealed interface Destination : NavKey {
    @Serializable
    data object Set : Destination

    @Serializable
    data object Styles : Destination

    @Serializable
    data object Settings : Destination

    @Serializable
    data object Onboarding : Destination

    @Serializable
    data object Samples : Destination

    @Serializable
    data class Icon(val id: String) : Destination

    @Serializable
    data class Style(val id: String) : Destination

    @Serializable
    data object Pack : Destination

    @Serializable
    data object Provider : Destination

    @Serializable
    data object Scanner : Destination

    @Serializable
    data object Licenses : Destination
}
