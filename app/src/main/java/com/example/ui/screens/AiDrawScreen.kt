package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.core.graphics.toColorInt
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.actions.DrawStroke
import com.example.actions.DrawTool
import com.example.actions.DrawingLayer
import com.example.actions.NormalizedPoint
import com.example.actions.SkyDiveAccessibilityService
import com.example.data.CursorConfig
import com.example.data.VoicePhase
import com.example.ui.components.drawAiCursorGlyph
import com.example.ui.theme.SkySuccess
import com.example.ui.theme.SkySurface
import com.example.ui.theme.SkySurfaceVariant
import com.example.ui.theme.SkyVoid
import com.example.ui.theme.findCursorPalette
import java.util.UUID
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

data class DrawingUiState(
    val title: String = "Universal Canvas",
    val strokes: List<DrawStroke> = emptyList(),
    val redoStack: List<DrawStroke> = emptyList(),
    val layers: List<DrawingLayer> = listOf(DrawingLayer(0, "Layer 1", true)),
    val activeLayerId: Int = 0,
    val isGenerating: Boolean = false,
    val isAnimating: Boolean = false,
    val activeAiCursorPos: NormalizedPoint? = null,
    val statusText: String? = null,
    val errorMessage: String? = null,
)

private val BrushSwatches = listOf(
    "#5CE1FF",
    "#FFFFFF",
    "#FFC857",
    "#FF7A8A",
    "#34F5C5",
    "#B388FF",
    "#FF9F43",
    "#7C9EFF",
)

private val DrawIdeaPresets = listOf(
    "Anime girl with long black hair, red eyes and black dress" to "Anime",
    "Rocket launching to moon" to "Rocket",
    "Cute smiling cat face" to "Cat",
    "Sunset over glowing mountains" to "Sunset",
    "Glowing neon flower" to "Flower",
    "Friendly retro robot" to "Robot",
)

@Composable
fun AiDrawScreen(
    drawingState: DrawingUiState,
    cursorConfig: CursorConfig,
    voicePhase: VoicePhase,
    onDrawPrompt: (prompt: String, append: Boolean) -> Unit,
    onAddUserStroke: (DrawStroke) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClear: () -> Unit,
    onShare: () -> Unit,
    onAddLayer: () -> Unit,
    onSelectLayer: (Int) -> Unit,
    onToggleLayerVisibility: (Int) -> Unit,
    onRequestExternalAutomation: () -> Unit,
    onMicTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val palette = remember(cursorConfig.paletteId) { findCursorPalette(cursorConfig.paletteId) }

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) onMicTap()
    }

    var promptDraft by remember { mutableStateOf("") }
    var selectedTool by remember { mutableStateOf(DrawTool.BRUSH) }
    var selectedColorHex by remember { mutableStateOf(BrushSwatches.first()) }
    var brushWidth by remember { mutableFloatStateOf(10f) }

    val liveUserPoints = remember { mutableStateListOf<NormalizedPoint>() }
    var shapeStart by remember { mutableStateOf<NormalizedPoint?>(null) }
    var shapeEnd by remember { mutableStateOf<NormalizedPoint?>(null) }

    val visibleLayerIds = remember(drawingState.layers) {
        drawingState.layers.filter { it.visible }.map { it.id }.toSet()
    }
    var isAccessibilityActive by remember {
        mutableStateOf(SkyDiveAccessibilityService.isEnabledInSettings(context))
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isAccessibilityActive = SkyDiveAccessibilityService.isEnabledInSettings(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val canvasCd = stringResource(R.string.cd_draw_canvas)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(modifier = Modifier.widthIn(max = 600.dp)) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = drawingState.title,
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = when {
                            drawingState.isGenerating -> "Planning structured strokes…"
                            drawingState.isAnimating -> "AI cursor is drawing live!"
                            !drawingState.statusText.isNullOrBlank() -> drawingState.statusText
                            else -> "${drawingState.strokes.size} strokes · ${drawingState.layers.size} layer(s)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.primary,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onUndo,
                        enabled = drawingState.strokes.isNotEmpty() && !drawingState.isAnimating,
                        modifier = Modifier.testTag("draw_undo_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = stringResource(R.string.cd_undo_stroke))
                    }
                    IconButton(
                        onClick = onRedo,
                        enabled = drawingState.redoStack.isNotEmpty() && !drawingState.isAnimating,
                        modifier = Modifier.testTag("draw_redo_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = stringResource(R.string.cd_redo_stroke))
                    }
                    IconButton(
                        onClick = onClear,
                        enabled = drawingState.strokes.isNotEmpty(),
                        modifier = Modifier.testTag("draw_clear_button"),
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.cd_clear_canvas))
                    }
                    IconButton(
                        onClick = onShare,
                        enabled = drawingState.strokes.isNotEmpty(),
                        modifier = Modifier.testTag("draw_share_button"),
                    ) {
                        Icon(
                            Icons.Rounded.Share,
                            contentDescription = stringResource(R.string.cd_share_drawing),
                            tint = if (drawingState.strokes.isNotEmpty()) palette.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Main Interactive Drawing Canvas
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = SkyVoid,
                border = BorderStroke(
                    width = 1.5.dp,
                    color = if (drawingState.isAnimating || drawingState.isGenerating) palette.primary else MaterialTheme.colorScheme.outline,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .semantics { contentDescription = canvasCd }
                    .testTag("ai_draw_canvas"),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(selectedTool, selectedColorHex, brushWidth, drawingState.activeLayerId, drawingState.isAnimating) {
                                if (drawingState.isAnimating) return@pointerInput
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        val p = NormalizedPoint(
                                            x = (offset.x / size.width * 1000f).coerceIn(0f, 1000f),
                                            y = (offset.y / size.height * 1000f).coerceIn(0f, 1000f),
                                        )
                                        if (selectedTool in listOf(DrawTool.LINE, DrawTool.RECT, DrawTool.CIRCLE, DrawTool.TRIANGLE)) {
                                            shapeStart = p
                                            shapeEnd = p
                                        } else {
                                            liveUserPoints.clear()
                                            liveUserPoints.add(p)
                                        }
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val pt = NormalizedPoint(
                                            x = (change.position.x / size.width * 1000f).coerceIn(0f, 1000f),
                                            y = (change.position.y / size.height * 1000f).coerceIn(0f, 1000f),
                                        )
                                        if (selectedTool in listOf(DrawTool.LINE, DrawTool.RECT, DrawTool.CIRCLE, DrawTool.TRIANGLE)) {
                                            shapeEnd = pt
                                        } else {
                                            val last = liveUserPoints.lastOrNull()
                                            if (last == null || hypot(pt.x - last.x, pt.y - last.y) > 4f) {
                                                liveUserPoints.add(pt)
                                            }
                                        }
                                    },
                                    onDragEnd = {
                                        val effWidth = if (selectedTool == DrawTool.PENCIL) (brushWidth * 0.45f).coerceAtLeast(3f) else brushWidth
                                        val isEraser = selectedTool == DrawTool.ERASER
                                        val colorHex = if (isEraser) "#060A14" else selectedColorHex
                                        val s = shapeStart
                                        val e = shapeEnd
                                        if (s != null && e != null) {
                                            val shapePts = buildShapePoints(selectedTool, s, e)
                                            if (shapePts.size >= 2) {
                                                onAddUserStroke(
                                                    DrawStroke(
                                                        id = UUID.randomUUID().toString(),
                                                        colorHex = colorHex,
                                                        strokeWidth = effWidth,
                                                        filled = false,
                                                        closed = selectedTool != DrawTool.LINE,
                                                        points = shapePts,
                                                        isUserDrawn = true,
                                                        label = selectedTool.label.lowercase(),
                                                        layerId = drawingState.activeLayerId,
                                                    )
                                                )
                                            }
                                            shapeStart = null
                                            shapeEnd = null
                                        } else if (liveUserPoints.size >= 2) {
                                            onAddUserStroke(
                                                DrawStroke(
                                                    id = UUID.randomUUID().toString(),
                                                    colorHex = colorHex,
                                                    strokeWidth = if (isEraser) brushWidth * 1.8f else effWidth,
                                                    filled = false,
                                                    closed = false,
                                                    points = liveUserPoints.toList(),
                                                    isUserDrawn = true,
                                                    label = if (isEraser) "eraser" else selectedTool.label.lowercase(),
                                                    layerId = drawingState.activeLayerId,
                                                    isEraser = isEraser,
                                                )
                                            )
                                            liveUserPoints.clear()
                                        }
                                    },
                                    onDragCancel = {
                                        liveUserPoints.clear()
                                        shapeStart = null
                                        shapeEnd = null
                                    },
                                )
                            }
                    ) {
                        // Subtle canvas grid
                        val step = size.width / 10f
                        for (i in 1 until 10) {
                            drawLine(palette.primary.copy(alpha = 0.05f), Offset(step * i, 0f), Offset(step * i, size.height), 1.dp.toPx())
                            drawLine(palette.primary.copy(alpha = 0.05f), Offset(0f, step * i), Offset(size.width, step * i), 1.dp.toPx())
                        }

                        // Committed strokes grouped by visible layers
                        drawingState.layers.forEach { layer ->
                            if (!layer.visible) return@forEach
                            drawingState.strokes.filter { it.layerId == layer.id || (it.layerId !in visibleLayerIds && layer.id == 0 && !drawingState.layers.any { l -> l.id == it.layerId }) }
                                .forEach { stroke ->
                                    if (stroke.points.size < 2) return@forEach
                                    val color = if (stroke.isEraser) SkyVoid else parseHexColor(stroke.colorHex, palette.primary)
                                    val path = Path()
                                    stroke.points.forEachIndexed { idx, pt ->
                                        val px = (pt.x / 1000f) * size.width
                                        val py = (pt.y / 1000f) * size.height
                                        if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                                    }
                                    if (stroke.closed || stroke.filled) path.close()
                                    if (stroke.filled && stroke.points.size >= 3 && !stroke.isEraser) {
                                        drawPath(path, color = color.copy(alpha = 0.92f))
                                        drawPath(path, color = color, style = Stroke(1.5.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round))
                                    } else {
                                        drawPath(
                                            path,
                                            color = color,
                                            style = Stroke(
                                                width = (stroke.strokeWidth / 1000f) * size.width * 1.35f,
                                                join = StrokeJoin.Round,
                                                cap = StrokeCap.Round,
                                            ),
                                        )
                                    }
                                }
                        }

                        // Live freehand preview
                        if (liveUserPoints.size >= 2) {
                            val color = if (selectedTool == DrawTool.ERASER) SkyVoid else parseHexColor(selectedColorHex, palette.primary)
                            val w = if (selectedTool == DrawTool.PENCIL) brushWidth * 0.45f else if (selectedTool == DrawTool.ERASER) brushWidth * 1.8f else brushWidth
                            val path = Path()
                            liveUserPoints.forEachIndexed { idx, pt ->
                                val px = (pt.x / 1000f) * size.width
                                val py = (pt.y / 1000f) * size.height
                                if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                            }
                            drawPath(path, color = color, style = Stroke((w / 1000f) * size.width * 1.35f, join = StrokeJoin.Round, cap = StrokeCap.Round))
                        }

                        // Live shape preview
                        val s = shapeStart
                        val e = shapeEnd
                        if (s != null && e != null) {
                            val previewPts = buildShapePoints(selectedTool, s, e)
                            if (previewPts.size >= 2) {
                                val path = Path()
                                previewPts.forEachIndexed { idx, pt ->
                                    val px = (pt.x / 1000f) * size.width
                                    val py = (pt.y / 1000f) * size.height
                                    if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                                }
                                if (selectedTool != DrawTool.LINE) path.close()
                                drawPath(
                                    path,
                                    color = parseHexColor(selectedColorHex, palette.primary),
                                    style = Stroke((brushWidth / 1000f) * size.width * 1.35f, join = StrokeJoin.Round, cap = StrokeCap.Round),
                                )
                            }
                        }

                        // Live AI cursor drawing indicator
                        drawingState.activeAiCursorPos?.let { aiPos ->
                            val center = Offset((aiPos.x / 1000f) * size.width, (aiPos.y / 1000f) * size.height)
                            drawAiCursorGlyph(
                                center = center,
                                radius = 16.dp.toPx() * cursorConfig.sizeScale.coerceIn(0.75f, 1.35f),
                                style = cursorConfig.style,
                                primary = palette.primary,
                                secondary = palette.secondary,
                                glow = palette.glow,
                                glowIntensity = cursorConfig.glowIntensity.coerceAtLeast(0.65f),
                                rotation = (System.currentTimeMillis() % 3600L) / 10f,
                                phase = 0f,
                            )
                        }
                    }

                    if (drawingState.strokes.isEmpty() && !drawingState.isGenerating && liveUserPoints.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(Icons.Rounded.Brush, contentDescription = null, tint = palette.primary.copy(alpha = 0.4f), modifier = Modifier.size(44.dp))
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("Universal Drawing Workspace", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Draw by hand or tell GPT SKYDIVE what to illustrate.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f))
                        }
                    }

                    if (drawingState.isGenerating) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = SkySurface.copy(alpha = 0.92f),
                            border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.5f)),
                            modifier = Modifier.align(Alignment.Center),
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp, color = palette.primary)
                                Spacer(modifier = Modifier.width(12.dp))
                                Text("Planning artwork…", style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = !drawingState.errorMessage.isNullOrBlank()) {
                Text(drawingState.errorMessage.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 6.dp))
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Voice + AI Draw prompt row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = promptDraft,
                    onValueChange = { promptDraft = it },
                    placeholder = { Text("Describe anything to draw…") },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.primary, unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.weight(1f).testTag("draw_prompt_input"),
                )
                Surface(
                    onClick = {
                        if (hasMicPermission) onMicTap() else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    shape = CircleShape,
                    color = if (voicePhase == VoicePhase.LISTENING) palette.primary else SkySurfaceVariant,
                    border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.5f)),
                    modifier = Modifier.size(50.dp).testTag("draw_mic_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (voicePhase == VoicePhase.LISTENING) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                            contentDescription = "Speak what to draw",
                            tint = if (voicePhase == VoicePhase.LISTENING) SkyVoid else palette.primary,
                        )
                    }
                }
                Surface(
                    onClick = {
                        val trimmed = promptDraft.trim()
                        if (trimmed.isNotEmpty()) {
                            onDrawPrompt(trimmed, drawingState.strokes.isNotEmpty() && trimmed.startsWith("add", ignoreCase = true))
                            promptDraft = ""
                        }
                    },
                    shape = CircleShape,
                    color = if (promptDraft.isNotBlank() && !drawingState.isGenerating) palette.primary else SkySurfaceVariant,
                    modifier = Modifier.size(50.dp).testTag("draw_generate_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = "AI draw prompt", tint = if (promptDraft.isNotBlank()) SkyVoid else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Idea chips
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DrawIdeaPresets) { (fullPrompt, label) ->
                    AssistChip(
                        onClick = { onDrawPrompt(fullPrompt, false) },
                        enabled = !drawingState.isGenerating,
                        label = { Text(label) },
                        leadingIcon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = palette.primary, modifier = Modifier.size(16.dp)) },
                        colors = AssistChipDefaults.assistChipColors(containerColor = SkySurface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Tools: Brush, Pencil, Eraser, Line, Box, Circle, Triangle
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SkySurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(DrawTool.entries) { tool ->
                            val selected = selectedTool == tool
                            FilterChip(
                                selected = selected,
                                onClick = { selectedTool = tool },
                                label = { Text(tool.label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = palette.primary.copy(alpha = 0.2f),
                                    selectedLabelColor = palette.primary,
                                ),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(BrushSwatches) { hex ->
                            val swatchColor = parseHexColor(hex, palette.primary)
                            val selected = selectedColorHex == hex && selectedTool != DrawTool.ERASER
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.outline,
                                        shape = CircleShape,
                                    )
                                    .semantics { contentDescription = "Brush color $hex" }
                                    .clickable {
                                        selectedColorHex = hex
                                        if (selectedTool == DrawTool.ERASER) selectedTool = DrawTool.BRUSH
                                    },
                            )
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Size", style = MaterialTheme.typography.labelMedium)
                        Spacer(modifier = Modifier.width(12.dp))
                        Slider(
                            value = brushWidth,
                            onValueChange = { brushWidth = it },
                            valueRange = 4f..26f,
                            colors = SliderDefaults.colors(thumbColor = palette.primary, activeTrackColor = palette.primary),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Layers bar
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SkySurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Layers, contentDescription = null, tint = palette.primary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Layers", style = MaterialTheme.typography.titleSmall)
                        }
                        IconButton(onClick = onAddLayer) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add layer", tint = palette.primary)
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(drawingState.layers, key = { it.id }) { layer ->
                            val isActive = layer.id == drawingState.activeLayerId
                            Surface(
                                onClick = { onSelectLayer(layer.id) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isActive) palette.primary.copy(alpha = 0.2f) else SkySurfaceVariant,
                                border = BorderStroke(1.dp, if (isActive) palette.primary else MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(layer.name, style = MaterialTheme.typography.labelSmall, color = if (isActive) palette.primary else MaterialTheme.colorScheme.onSurface)
                                    IconButton(onClick = { onToggleLayerVisibility(layer.id) }) {
                                        Icon(
                                            imageVector = if (layer.visible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                            contentDescription = "Toggle ${layer.name} visibility",
                                            tint = if (layer.visible) palette.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Method B: Optional External Drawing App Automation via Accessibility Service
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SkySurface,
                border = BorderStroke(1.dp, if (isAccessibilityActive) SkySuccess.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.AccessibilityNew,
                            contentDescription = null,
                            tint = if (isAccessibilityActive) SkySuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("External Drawing App Mode (Optional)", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (isAccessibilityActive) {
                                    "Accessibility gesture playback is ON. Works with compatible drawing apps."
                                } else {
                                    "Enable Android Accessibility Service to optionally replay strokes in a compatible drawing app."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isAccessibilityActive) {
                            OutlinedButton(
                                onClick = onRequestExternalAutomation,
                                enabled = drawingState.strokes.isNotEmpty(),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Replay in External App")
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    context.startActivity(
                                        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text("Open Accessibility Settings")
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))
        }
    }
}

private fun buildShapePoints(tool: DrawTool, start: NormalizedPoint, end: NormalizedPoint): List<NormalizedPoint> {
    return when (tool) {
        DrawTool.LINE -> listOf(start, end)
        DrawTool.RECT -> listOf(
            NormalizedPoint(start.x, start.y),
            NormalizedPoint(end.x, start.y),
            NormalizedPoint(end.x, end.y),
            NormalizedPoint(start.x, end.y),
        )
        DrawTool.TRIANGLE -> listOf(
            NormalizedPoint((start.x + end.x) / 2f, start.y),
            NormalizedPoint(end.x, end.y),
            NormalizedPoint(start.x, end.y),
        )
        DrawTool.CIRCLE -> {
            val cx = (start.x + end.x) / 2f
            val cy = (start.y + end.y) / 2f
            val rx = kotlin.math.abs(end.x - start.x) / 2f
            val ry = kotlin.math.abs(end.y - start.y) / 2f
            if (rx < 4f && ry < 4f) return emptyList()
            (0..28).map { i ->
                val a = (i / 28f) * 2f * PI.toFloat()
                NormalizedPoint(
                    (cx + cos(a) * rx).coerceIn(0f, 1000f),
                    (cy + sin(a) * ry).coerceIn(0f, 1000f),
                )
            }
        }
        else -> listOf(start, end)
    }
}

private fun parseHexColor(hex: String, fallback: Color): Color {
    return try {
        Color(hex.toColorInt())
    } catch (_: Exception) {
        fallback
    }
}
