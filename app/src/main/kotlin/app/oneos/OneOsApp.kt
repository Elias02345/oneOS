package app.oneos

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigation3.ui.NavDisplay
import app.oneos.data.AppGraph
import app.oneos.design.GlassStage
import app.oneos.design.Glyphs
import app.oneos.design.LocalSheetTracker
import app.oneos.design.Motion
import app.oneos.design.PageKind
import app.oneos.design.PageMotion
import app.oneos.design.SheetTracker
import app.oneos.design.Tab
import app.oneos.design.TabBar
import app.oneos.design.motionSpec
import app.oneos.icons.LocalArtwork
import app.oneos.icons.RepositoryArtwork

private val tabs = listOf(Destination.Set, Destination.Styles, Destination.Settings)

/** Wechselt den Bereich. Darüber liegende Ansichten schließen sich dabei. */
private fun NavBackStack<NavKey>.switchTo(tab: Destination) {
    if (size == 1 && last() == tab) return
    clear()
    // Zurück führt aus jedem Bereich zuerst zum Set.
    if (tab != Destination.Set) add(Destination.Set)
    add(tab)
}

@Composable
fun OneOsApp(graph: AppGraph, startWithOnboarding: Boolean) {
    val backStack = rememberNavBackStack(if (startWithOnboarding) Destination.Onboarding else Destination.Set)
    val artwork = remember(graph) { RepositoryArtwork(graph.icons, graph.references) }
    val current = backStack.last()

    val sheets = remember { SheetTracker() }

    CompositionLocalProvider(LocalArtwork provides artwork, LocalSheetTracker provides sheets) {
        GlassStage(
            content = {
                NavDisplay(
                    backStack = backStack,
                    onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                    entryDecorators = listOf(
                        rememberSaveableStateHolderNavEntryDecorator(),
                        rememberViewModelStoreNavEntryDecorator(),
                    ),
                    transitionSpec = { still },
                    popTransitionSpec = { still },
                    predictivePopTransitionSpec = { still },
                    entryProvider = entryProvider {
                        val screens = Screens(graph, backStack)
                        entry<Destination.Onboarding> { Page(it, backStack) { screens.Onboarding() } }
                        entry<Destination.Set> { Page(it, backStack, PageKind.TAB) { screens.Set() } }
                        entry<Destination.Icon> { key -> Page(key, backStack) { screens.Icon(key.id) } }
                        entry<Destination.Samples> { Page(it, backStack) { screens.Samples() } }
                        entry<Destination.Styles> { Page(it, backStack, PageKind.TAB) { screens.Styles() } }
                        entry<Destination.Style> { key -> Page(key, backStack) { screens.Style(key.id) } }
                        entry<Destination.Pack> { Page(it, backStack) { screens.Pack() } }
                        entry<Destination.Settings> { Page(it, backStack, PageKind.TAB) { screens.Settings() } }
                        entry<Destination.Provider> { Page(it, backStack) { screens.Provider() } }
                        entry<Destination.Scanner> { Page(it, backStack) { screens.Scanner() } }
                        entry<Destination.Licenses> { Page(it, backStack) { screens.Licenses() } }
                    },
                )
            },
            overlay = {
                AnimatedVisibility(
                    visible = current in tabs && !sheets.isOpen,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    enter = slideInVertically(motionSpec(Motion.settle())) { it } + fadeIn(),
                    exit = slideOutVertically(motionSpec(Motion.quick())) { it } + fadeOut(),
                ) {
                    TabBar(
                        tabs = listOf(
                            Tab(stringResource(R.string.tab_set), Glyphs.Set),
                            Tab(stringResource(R.string.tab_styles), Glyphs.Styles),
                            Tab(stringResource(R.string.tab_settings), Glyphs.Settings),
                        ),
                        selected = tabs.indexOf(current).coerceAtLeast(0),
                        onSelect = { backStack.switchTo(tabs[it]) },
                        modifier = Modifier.navigationBarsPadding().padding(bottom = 10.dp),
                    )
                }
            },
        )
    }
}

/** Seite mit eigener Bewegung. */
@Composable
private fun Page(
    key: Destination,
    backStack: NavBackStack<NavKey>,
    kind: PageKind = PageKind.MORPH,
    content: @Composable () -> Unit,
) {
    val visibility = LocalNavAnimatedContentScope.current
    visibility.PageMotion(kind, isCovered = { key in backStack && backStack.last() != key }, content)
}

/** Die Seiten bewegen sich selbst, siehe [PageMotion]. Beide bleiben stehen, bis das vorbei ist. */
private val still = EnterTransition.None togetherWith ExitTransition.None
