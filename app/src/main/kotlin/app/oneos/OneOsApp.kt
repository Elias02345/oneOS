@file:OptIn(ExperimentalSharedTransitionApi::class)

package app.oneos

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import app.oneos.design.SheetTracker
import app.oneos.design.Tab
import app.oneos.design.TabBar
import app.oneos.design.motionSpec
import app.oneos.icons.LocalArtwork
import app.oneos.icons.LocalSharedElements
import app.oneos.icons.RepositoryArtwork
import app.oneos.icons.SharedElements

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
    val spatial = motionSpec(Motion.settle<Float>())

    val sheets = remember { SheetTracker() }

    CompositionLocalProvider(LocalArtwork provides artwork, LocalSheetTracker provides sheets) {
        GlassStage(
            content = {
                SharedTransitionLayout {
                    NavDisplay(
                        backStack = backStack,
                        onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                        entryDecorators = listOf(
                            rememberSaveableStateHolderNavEntryDecorator(),
                            rememberViewModelStoreNavEntryDecorator(),
                        ),
                        sharedTransitionScope = this,
                        transitionSpec = { openTransition(spatial) },
                        popTransitionSpec = { closeTransition(spatial) },
                        predictivePopTransitionSpec = { closeTransition(spatial) },
                        entryProvider = entryProvider {
                            val screens = Screens(graph, backStack)
                            entry<Destination.Onboarding> { WithSharedElements(this@SharedTransitionLayout) { screens.Onboarding() } }
                            entry<Destination.Set> { WithSharedElements(this@SharedTransitionLayout) { screens.Set() } }
                            entry<Destination.Icon> { key ->
                                WithSharedElements(this@SharedTransitionLayout) { screens.Icon(key.id) }
                            }
                            entry<Destination.Samples> { screens.Samples() }
                            entry<Destination.Styles> { screens.Styles() }
                            entry<Destination.Style> { key -> screens.Style(key.id) }
                            entry<Destination.Pack> { screens.Pack() }
                            entry<Destination.Settings> { screens.Settings() }
                            entry<Destination.Provider> { screens.Provider() }
                            entry<Destination.Scanner> { screens.Scanner() }
                            entry<Destination.Licenses> { screens.Licenses() }
                        },
                    )
                }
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

@Composable
private fun WithSharedElements(scope: SharedTransitionScope, content: @Composable () -> Unit) {
    val visibility = LocalNavAnimatedContentScope.current
    val elements = remember(scope, visibility) { SharedElements(scope, visibility) }
    CompositionLocalProvider(LocalSharedElements provides elements, content = content)
}

private fun openTransition(spec: FiniteAnimationSpec<Float>): ContentTransform =
    (fadeIn(spec) + scaleIn(spec, initialScale = 0.95f)) togetherWith fadeOut(spec)

private fun closeTransition(spec: FiniteAnimationSpec<Float>): ContentTransform =
    fadeIn(spec) togetherWith (fadeOut(spec) + scaleOut(spec, targetScale = 0.94f))
