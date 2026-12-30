package app.oneos.icons.styles

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.oneos.data.IconEntity
import app.oneos.data.ReferenceEntity
import app.oneos.design.CapsuleShape
import app.oneos.design.Colors
import app.oneos.design.GlassIconButton
import app.oneos.design.GlassStage
import app.oneos.design.Glyph
import app.oneos.design.Glyphs
import app.oneos.design.ListRow
import app.oneos.design.Motion
import app.oneos.design.PrimaryButton
import app.oneos.design.Scenery
import app.oneos.design.SceneryBackground
import app.oneos.design.SecondaryButton
import app.oneos.design.Segmented
import app.oneos.design.Sheet
import app.oneos.design.Slider
import app.oneos.design.Text
import app.oneos.design.TextInput
import app.oneos.design.Theme
import app.oneos.design.hero
import app.oneos.design.glass
import app.oneos.design.liquidTouch
import app.oneos.design.motionSpec
import app.oneos.design.pageGround
import app.oneos.design.rememberHaptics
import app.oneos.design.rememberLiquid
import app.oneos.icons.IconImage
import app.oneos.icons.R
import app.oneos.icons.ReferenceStrip
import app.oneos.icons.displayName
import app.oneos.icons.nameRes
import app.oneos.icons.rememberStyled
import app.oneos.model.Finish
import app.oneos.model.IconStyle
import app.oneos.model.Material
import app.oneos.model.PromptTemplate
import app.oneos.model.Stack
import app.oneos.render.Lch
import kotlin.math.roundToInt

class EditorActions(
    val back: () -> Unit = {},
    /** Nur für die Anzeige, solange ein Regler gezogen wird. */
    val edit: ((IconStyle) -> IconStyle) -> Unit = {},
    val save: () -> Unit = {},
    val activate: () -> Unit = {},
    val rename: (String) -> Unit = {},
    val duplicate: () -> Unit = {},
    val reset: () -> Unit = {},
    val export: () -> Unit = {},
    val delete: () -> Unit = {},
    val addReferences: (List<Uri>) -> Unit = {},
    val removeReference: (ReferenceEntity) -> Unit = {},
    val prompt: suspend (IconEntity) -> String = { "" },
)

enum class EditorTab { MATERIAL, PROMPT }

@Composable
fun StyleEditorScreen(
    state: EditorState,
    actions: EditorActions,
    modifier: Modifier = Modifier,
    initialTab: EditorTab = EditorTab.MATERIAL,
    initialStage: StageLight = StageLight.OWN,
) {
    var tab by rememberSaveable { mutableStateOf(initialTab) }
    var menu by rememberSaveable { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var previewing by rememberSaveable { mutableStateOf(false) }
    var stage by rememberSaveable { mutableStateOf(initialStage) }
    val style = state.style
    GlassStage(
        modifier = modifier.fillMaxSize(),
        content = {
            Column(Modifier.fillMaxSize().pageGround()) {
                Stage(state, stage)
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).imePadding()
                        .padding(horizontal = 20.dp).padding(top = 18.dp, bottom = 24.dp).navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text(
                            style.displayName,
                            style = Theme.type.title,
                            modifier = Modifier.weight(1f).semantics { heading() },
                            maxLines = 2,
                        )
                        if (state.isActive) {
                            Text(stringResource(R.string.style_active), style = Theme.type.label, color = Theme.colors.accent)
                        }
                    }
                    if (!state.isActive) {
                        PrimaryButton(stringResource(R.string.style_use), actions.activate, Modifier.fillMaxWidth())
                    }
                    Segmented(
                        listOf(
                            EditorTab.MATERIAL to stringResource(R.string.editor_material),
                            EditorTab.PROMPT to stringResource(R.string.editor_prompt),
                        ),
                        tab,
                        { tab = it },
                    )
                    when (tab) {
                        EditorTab.MATERIAL -> MaterialPanel(style, actions)
                        EditorTab.PROMPT -> PromptPanel(state, actions, onPreview = { previewing = true })
                    }
                }
            }
        },
        overlay = {
            GlassIconButton(
                Glyphs.Back,
                stringResource(R.string.back),
                actions.back,
                Modifier.statusBarsPadding().padding(start = 14.dp, top = 8.dp),
            )
            GlassIconButton(
                Glyphs.More,
                stringResource(R.string.more),
                { menu = true },
                Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(end = 14.dp, top = 8.dp),
            )
            StagePicker(stage, { stage = it }, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 8.dp))
            StyleMenu(menu, style, actions, onRename = { renaming = true }, onDismiss = { menu = false })
            RenameSheet(renaming, style.displayName, actions.rename) { renaming = false }
            PromptPreview(previewing, state, actions.prompt) { previewing = false }
        },
    )
}

/** Hintergrund der Vorschau. Durchsichtiges Glas sieht auf jedem anders aus. */
enum class StageLight(@param:StringRes val label: Int) {
    OWN(R.string.stage_own),
    LIGHT(R.string.stage_light),
    DARK(R.string.stage_dark),
    VIVID(R.string.stage_vivid),
}

private val vividBrush = Brush.linearGradient(listOf(Color(0xFFE4572E), Color(0xFFF0B53A), Color(0xFF1F9C86), Color(0xFF2B58C4)))

@Composable
private fun StagePicker(selected: StageLight, onSelect: (StageLight) -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    val liquid = rememberLiquid(appear = true)
    Row(modifier.liquidTouch(liquid).glass(CapsuleShape, liquid = liquid).padding(horizontal = 4.dp).selectableGroup()) {
        StageLight.entries.forEach { light ->
            val label = stringResource(light.label)
            val grow by animateFloatAsState(if (light == selected) 1f else 0.68f, motionSpec(Motion.liquid()), label = "stage")
            Box(
                Modifier.size(42.dp, 48.dp)
                    .selectable(light == selected, interactionSource = null, indication = null, role = Role.RadioButton) {
                        haptics.select()
                        onSelect(light)
                    }
                    .semantics { contentDescription = label },
                Alignment.Center,
            ) {
                val swatch = Modifier.size(26.dp).graphicsLayer {
                    scaleX = grow
                    scaleY = grow
                }.clip(CapsuleShape)
                when (light) {
                    StageLight.OWN -> Glyph(Glyphs.Image, color = Theme.colors.ink, size = 24.dp, modifier = Modifier.graphicsLayer { alpha = grow })
                    StageLight.LIGHT -> Box(swatch.background(Color(0xFFF1F4F0)).border(1.dp, Color(0x33000000), CapsuleShape))
                    StageLight.DARK -> Box(swatch.background(Color(0xFF10181C)).border(1.dp, Color(0x55FFFFFF), CapsuleShape))
                    StageLight.VIVID -> Box(swatch.background(vividBrush))
                }
            }
        }
    }
}

@Composable
private fun Stage(state: EditorState, light: StageLight) {
    val scenery = if (state.backdrop.scenery is Scenery.Window) state.backdrop.fallback else state.backdrop.scenery
    Box(Modifier.fillMaxWidth().height(292.dp).hero(), Alignment.BottomCenter) {
        val frame = Modifier.clip(RoundedCornerShape(bottomStart = 34.dp, bottomEnd = 34.dp))
        when (light) {
            StageLight.OWN -> SceneryBackground(scenery, frame)
            StageLight.LIGHT -> SceneryBackground(state.backdrop.fallback, frame, dark = false)
            StageLight.DARK -> SceneryBackground(state.backdrop.fallback, frame, dark = true)
            StageLight.VIVID -> Box(frame.fillMaxSize().background(vividBrush))
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 40.dp).padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            state.icons.take(6).chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    row.forEach { icon ->
                        IconImage(rememberStyled(icon, state.style, state.backdrop.wallpaperColor, 224), Modifier.size(84.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MaterialPanel(style: IconStyle, actions: EditorActions) {
    val material = style.material
    fun change(block: (Material) -> Material) = actions.edit { it.copy(material = block(it.material).coerced()) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.editor_finish), style = Theme.type.label)
        FinishPicker(style.finish) { finish ->
            // Ohne eigenen Wert bringt jeder Grundton die Durchsichtigkeit mit, die zu ihm passt.
            actions.edit { it.copy(finish = finish) }
            actions.save()
        }
        Text(stringResource(R.string.editor_stack), style = Theme.type.label, modifier = Modifier.padding(top = 4.dp))
        Segmented(
            listOf(
                Stack.SINGLE to stringResource(R.string.stack_single),
                Stack.INSET to stringResource(R.string.stack_inset),
                Stack.OFFSET to stringResource(R.string.stack_offset),
            ),
            material.stack,
            { stack ->
                change { it.copy(stack = stack) }
                actions.save()
            },
        )
        Spacer(Modifier.height(2.dp))
        val transparency = material.transparency ?: style.finish.transparency
        Slider(
            stringResource(R.string.material_transparency), transparency, { value -> change { it.copy(transparency = value) } },
            percent(transparency), onDone = actions.save,
        )
        Slider(
            stringResource(R.string.material_symbol_glass), material.symbolGlass, { value -> change { it.copy(symbolGlass = value) } },
            percent(material.symbolGlass), onDone = actions.save,
        )
        Slider(
            stringResource(R.string.material_glass), material.glass, { value -> change { it.copy(glass = value) } },
            percent(material.glass), onDone = actions.save,
        )
        Slider(
            stringResource(R.string.material_hue), material.hue, { value -> change { it.copy(hue = value) } },
            signed(material.hue.roundToInt(), R.string.material_degrees, R.string.material_signed_degrees), range = -180f..180f, snap = 0f,
            trackBrush = if (style.finish == Finish.TINTED) tintBrush else hueBrush, onDone = actions.save,
        )
        Slider(
            stringResource(R.string.material_brightness), material.brightness, { value -> change { it.copy(brightness = value) } },
            signedPercent(material.brightness), range = -1f..1f, snap = 0f, onDone = actions.save,
        )
        Slider(
            stringResource(R.string.material_roundness), material.roundness, { value -> change { it.copy(roundness = value) } },
            percent(material.roundness), onDone = actions.save,
        )
        Slider(
            stringResource(R.string.material_symbol), material.symbolSize, { value -> change { it.copy(symbolSize = value) } },
            percent(material.symbolSize), range = 0.75f..1.25f, snap = 1f, onDone = actions.save,
        )
        if (transparency > 0f) {
            Text(stringResource(R.string.material_transparency_hint), style = Theme.type.caption, color = Theme.colors.inkSoft)
        }
        Text(stringResource(R.string.material_hint), style = Theme.type.caption, color = Theme.colors.inkSoft)
    }
}

@Composable
private fun percent(value: Float) = stringResource(R.string.material_percent, (value * 100).roundToInt())

@Composable
private fun signedPercent(value: Float) =
    signed((value * 100).roundToInt(), R.string.material_percent, R.string.material_signed_percent)

/** Null trägt kein Vorzeichen. */
@Composable
private fun signed(value: Int, @StringRes plain: Int, @StringRes signed: Int) = stringResource(if (value == 0) plain else signed, value)

/** Zeigt, wohin sich eine Farbe beim Drehen bewegt. */
private val hueBrush = Brush.horizontalGradient((0..12).map { Color(Lch(0.72f, 0.13f, (it * 30f + 330f) % 360f).toArgb()) })

/** Beim getönten Glas steht jede Stelle für genau die Farbe, die das Glas bekommt. */
private val tintBrush = Brush.horizontalGradient(
    (0..12).map { Color(Lch(0.66f, 0.13f, (Material.TINT_HUE - 180f + it * 30f + 360f) % 360f).toArgb()) },
)

@Composable
private fun FinishPicker(selected: Finish, onSelect: (Finish) -> Unit) {
    val colors = Theme.colors
    val haptics = rememberHaptics()
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        Finish.entries.forEach { finish ->
            val active = finish == selected
            Box(
                Modifier
                    .clip(CapsuleShape)
                    .background(if (active) colors.ink else colors.well)
                    .selectable(active, role = Role.RadioButton) {
                        haptics.select()
                        onSelect(finish)
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(stringResource(finish.nameRes), style = Theme.type.caption, color = if (active) colors.ground else colors.ink, maxLines = 1)
            }
        }
    }
}

@Composable
private fun PromptPanel(state: EditorState, actions: EditorActions, onPreview: () -> Unit) {
    val style = state.style
    val colors = Theme.colors
    val highlight = remember(colors) { PlaceholderHighlight(colors) }
    fun change(block: (IconStyle) -> IconStyle) {
        actions.edit(block)
        actions.save()
    }
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.prompt_main), style = Theme.type.label)
            TextInput(
                style.prompt,
                { value -> change { it.copy(prompt = value) } },
                stringResource(R.string.prompt_main),
                singleLine = false,
                minHeight = 180.dp,
                transformation = highlight,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val used = PromptTemplate.find(style.prompt).map { it.name }.toSet()
                PromptTemplate.placeholders.filter { it !in used }.forEach { name ->
                    SecondaryButton("{$name}", { change { it.copy(prompt = "${it.prompt.trimEnd()}\n{$name}") } }, icon = Glyphs.Plus)
                }
            }
            val unknown = PromptTemplate.find(style.prompt).filter { !it.known }
            if (unknown.isNotEmpty()) {
                Text(
                    stringResource(R.string.prompt_unknown, unknown.joinToString { "{${it.name}}" }),
                    style = Theme.type.caption,
                    color = colors.danger,
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.prompt_notes), style = Theme.type.label)
            TextInput(
                style.notes,
                { value -> change { it.copy(notes = value) } },
                stringResource(R.string.prompt_notes),
                singleLine = false,
                minHeight = 92.dp,
            )
        }
        ReferenceStrip(state.references, stringResource(R.string.references_style_hint), actions.addReferences, actions.removeReference)
        if (state.references.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.prompt_references), style = Theme.type.label)
                TextInput(
                    style.referenceNotes,
                    { value -> change { it.copy(referenceNotes = value) } },
                    stringResource(R.string.prompt_references),
                    singleLine = false,
                    minHeight = 92.dp,
                )
            }
        }
        SecondaryButton(stringResource(R.string.prompt_preview), onPreview, Modifier.fillMaxWidth(), icon = Glyphs.Eye)
        Text(stringResource(R.string.prompt_hint), style = Theme.type.caption, color = colors.inkSoft)
    }
}

/** Hebt Platzhalter hervor und markiert unbekannte. Der Text selbst bleibt unverändert. */
private class PlaceholderHighlight(private val colors: Colors) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val styled = AnnotatedString.Builder(text).apply {
            PromptTemplate.find(text.text).forEach { placeholder ->
                val color = if (placeholder.known) colors.accent else colors.danger
                addStyle(
                    SpanStyle(color = color, background = color.copy(alpha = 0.13f), fontWeight = FontWeight(620)),
                    placeholder.range.first,
                    placeholder.range.last + 1,
                )
            }
        }
        return TransformedText(styled.toAnnotatedString(), OffsetMapping.Identity)
    }
}

@Composable
private fun BoxScope.StyleMenu(
    visible: Boolean,
    style: IconStyle,
    actions: EditorActions,
    onRename: () -> Unit,
    onDismiss: () -> Unit,
) {
    fun run(action: () -> Unit): () -> Unit = {
        onDismiss()
        action()
    }
    Sheet(visible, onDismiss, style.displayName) {
        Spacer(Modifier.height(6.dp))
        Column(Modifier.fillMaxWidth()) {
            ListRow(stringResource(R.string.style_rename), icon = Glyphs.Settings, onClick = run(onRename), trailing = {})
            ListRow(stringResource(R.string.style_duplicate), icon = Glyphs.Copy, onClick = run(actions.duplicate), trailing = {})
            ListRow(
                stringResource(R.string.style_export),
                detail = stringResource(R.string.style_export_text),
                icon = Glyphs.Export,
                onClick = run(actions.export),
                trailing = {},
            )
            if (style.builtIn != null) {
                ListRow(
                    stringResource(R.string.style_reset),
                    detail = stringResource(R.string.style_reset_text),
                    icon = Glyphs.Undo,
                    onClick = run(actions.reset),
                    trailing = {},
                )
            } else {
                ListRow(
                    stringResource(R.string.style_delete),
                    icon = Glyphs.Trash,
                    danger = true,
                    onClick = run(actions.delete),
                    trailing = {},
                )
            }
        }
    }
}

@Composable
private fun BoxScope.RenameSheet(
    visible: Boolean,
    current: String,
    onRename: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember(visible) { mutableStateOf(current) }
    Sheet(visible, onDismiss, stringResource(R.string.style_rename)) {
        Spacer(Modifier.height(16.dp))
        TextInput(name, { name = it.take(60) }, stringResource(R.string.style_name))
        Spacer(Modifier.height(16.dp))
        PrimaryButton(
            stringResource(R.string.save),
            {
                onRename(name.trim())
                onDismiss()
            },
            Modifier.fillMaxWidth(),
            enabled = name.isNotBlank(),
        )
    }
}

/** Fertiger Prompt für eine der gezeigten Apps. */
@Composable
private fun BoxScope.PromptPreview(
    visible: Boolean,
    state: EditorState,
    prompt: suspend (IconEntity) -> String,
    onDismiss: () -> Unit,
) {
    var index by rememberSaveable { mutableStateOf(0) }
    val icon = state.icons.getOrNull(index) ?: state.icons.firstOrNull() ?: return
    val text by produceState("", icon.id, state.style, state.references) { value = prompt(icon) }
    Sheet(visible, onDismiss, stringResource(R.string.prompt_final)) {
        Row(Modifier.padding(vertical = 14.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            state.icons.forEachIndexed { position, candidate ->
                val active = candidate.id == icon.id
                Box(
                    Modifier
                        .clip(CapsuleShape)
                        .background(if (active) Theme.colors.ink else Theme.colors.well)
                        .selectable(active, role = Role.RadioButton) { index = position }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Text(candidate.label, style = Theme.type.caption, color = if (active) Theme.colors.ground else Theme.colors.ink, maxLines = 1)
                }
            }
        }
        Text(text)
    }
}
