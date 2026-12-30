package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale
import com.example.data.CursorConfig
import com.example.data.CursorStyle
import com.example.data.VoicePhase
import com.example.ui.components.InteractiveCursorCanvas
import com.example.ui.theme.CursorPalettes
import com.example.ui.theme.SkySurface
import com.example.ui.theme.SkySurfaceVariant
import com.example.ui.theme.SkyVoid
import com.example.ui.theme.findCursorPalette

@Composable
fun CursorStudioScreen(
    cursorConfig: CursorConfig,
    onSetStyle: (CursorStyle) -> Unit,
    onSetPalette: (String) -> Unit,
    onSetSize: (Float) -> Unit,
    onSetGlow: (Float) -> Unit,
    onSetSpeed: (Float) -> Unit,
    onSetTrails: (Boolean) -> Unit,
    onSetGlobalOverlay: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = remember(cursorConfig.paletteId) { findCursorPalette(cursorConfig.paletteId) }
    var previewPhase by remember { mutableStateOf(VoicePhase.IDLE) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(modifier = Modifier.widthIn(max = 600.dp)) {
            Text(
                text = "AI Cursor Studio",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "Drag or tap inside the canvas to feel your live AI cursor.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Interactive Cursor Playground Canvas
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = SkySurface,
                border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.38f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(230.dp)
                    .testTag("cursor_playground_canvas"),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Subtle architectural dot grid
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val step = 28.dp.toPx()
                        var x = step
                        while (x < size.width) {
                            var y = step
                            while (y < size.height) {
                                drawCircle(
                                    color = palette.primary.copy(alpha = 0.12f),
                                    radius = 1.4.dp.toPx(),
                                    center = Offset(x, y),
                                )
                                y += step
                            }
                            x += step
                        }
                    }

                    InteractiveCursorCanvas(
                        cursorConfig = cursorConfig,
                        phase = previewPhase,
                        audioLevel = if (previewPhase == VoicePhase.LISTENING) 0.72f else 0f,
                        interactive = true,
                        initialFraction = Offset(0.5f, 0.5f),
                        modifier = Modifier.fillMaxSize(),
                    )

                    Text(
                        text = "${cursorConfig.style.label} · ${previewPhase.name.lowercase().replaceFirstChar { it.uppercase() }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Simulate voice phase pills inside playground
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    VoicePhase.IDLE to "Idle",
                    VoicePhase.LISTENING to "Listen",
                    VoicePhase.THINKING to "Think",
                    VoicePhase.SPEAKING to "Speak",
                ).forEach { (phase, label) ->
                    FilterChip(
                        selected = previewPhase == phase,
                        onClick = { previewPhase = phase },
                        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = palette.primary.copy(alpha = 0.2f),
                            selectedLabelColor = palette.primary,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = previewPhase == phase,
                            selectedBorderColor = palette.primary,
                            borderColor = MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Cursor Style Grid
            Text("Cursor Shape", style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(10.dp))

            val styleRows = remember { CursorStyle.entries.chunked(2) }
            styleRows.forEach { pair ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    pair.forEach { style ->
                        val selected = cursorConfig.style == style
                        Surface(
                            onClick = { onSetStyle(style) },
                            shape = RoundedCornerShape(20.dp),
                            color = if (selected) SkySurfaceVariant else SkySurface,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) palette.primary else MaterialTheme.colorScheme.outlineVariant,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("cursor_style_${style.name.lowercase()}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MiniCursorIcon(
                                    style = style,
                                    primary = palette.primary,
                                    secondary = palette.secondary,
                                    modifier = Modifier.size(34.dp),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = style.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = style.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Color Palette Swatches
            Text("Glow Palette", style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(CursorPalettes, key = { it.id }) { option ->
                    val selected = option.id == cursorConfig.paletteId
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSetPalette(option.id) }
                            .padding(4.dp)
                            .testTag("cursor_palette_${option.id}"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(listOf(option.primary, option.secondary))
                                )
                                .then(
                                    if (selected) {
                                        Modifier.border(3.dp, Color.White, CircleShape)
                                    } else {
                                        Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                    }
                                )
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) option.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Physics & Glow Sliders
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = SkySurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    CursorSliderRow(
                        label = "Cursor Size",
                        valueLabel = String.format(Locale.US, "%.1fx", cursorConfig.sizeScale),
                        value = cursorConfig.sizeScale,
                        range = 0.6f..1.8f,
                        accent = palette.primary,
                        onValueChange = onSetSize,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    CursorSliderRow(
                        label = "Glow Intensity",
                        valueLabel = "${(cursorConfig.glowIntensity * 100).toInt()}%",
                        value = cursorConfig.glowIntensity,
                        range = 0f..1f,
                        accent = palette.primary,
                        onValueChange = onSetGlow,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    CursorSliderRow(
                        label = "Glide Speed",
                        valueLabel = String.format(Locale.US, "%.2fx", cursorConfig.motionSpeed),
                        value = cursorConfig.motionSpeed,
                        range = 0.25f..2.0f,
                        accent = palette.primary,
                        onValueChange = onSetSpeed,
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Toggles
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = SkySurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Luminous Motion Trails", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Leave fading stardust particles as the cursor glides.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = cursorConfig.showTrails,
                            onCheckedChange = onSetTrails,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = SkyVoid,
                                checkedTrackColor = palette.primary,
                            ),
                            modifier = Modifier.testTag("cursor_trails_switch"),
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Floating Cursor on Sky Stage", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Show your draggable AI pointer over the live voice screen.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = cursorConfig.globalOverlayEnabled,
                            onCheckedChange = onSetGlobalOverlay,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = SkyVoid,
                                checkedTrackColor = palette.primary,
                            ),
                            modifier = Modifier.testTag("cursor_overlay_switch"),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun CursorSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.titleSmall)
            Text(valueLabel, style = MaterialTheme.typography.labelMedium, color = accent)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
            ),
        )
    }
}

@Composable
private fun MiniCursorIcon(
    style: CursorStyle,
    primary: Color,
    secondary: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val r = size.minDimension * 0.36f
        when (style) {
            CursorStyle.ORB -> {
                drawCircle(
                    brush = Brush.radialGradient(listOf(Color.White, primary, secondary)),
                    radius = r,
                    center = c,
                )
            }
            CursorStyle.ARROW -> {
                val p = Path().apply {
                    moveTo(c.x - r * 0.6f, c.y - r * 0.85f)
                    lineTo(c.x + r * 0.8f, c.y + r * 0.08f)
                    lineTo(c.x + r * 0.08f, c.y + r * 0.25f)
                    lineTo(c.x - r * 0.2f, c.y + r * 0.85f)
                    close()
                }
                drawPath(p, color = primary)
            }
            CursorStyle.PULSE_RING -> {
                drawCircle(color = primary, radius = r, center = c, style = Stroke(2.2.dp.toPx()))
                drawCircle(color = Color.White, radius = r * 0.32f, center = c)
            }
            CursorStyle.NEURAL_SPARK -> {
                val p = Path().apply {
                    moveTo(c.x, c.y - r)
                    quadraticTo(c.x + r * 0.18f, c.y - r * 0.18f, c.x + r, c.y)
                    quadraticTo(c.x + r * 0.18f, c.y + r * 0.18f, c.x, c.y + r)
                    quadraticTo(c.x - r * 0.18f, c.y + r * 0.18f, c.x - r, c.y)
                    quadraticTo(c.x - r * 0.18f, c.y - r * 0.18f, c.x, c.y - r)
                    close()
                }
                drawPath(p, brush = Brush.linearGradient(listOf(Color.White, primary)))
            }
            CursorStyle.HOLO_WING -> {
                val p = Path().apply {
                    moveTo(c.x, c.y - r * 0.9f)
                    lineTo(c.x + r * 0.85f, c.y + r * 0.7f)
                    lineTo(c.x, c.y + r * 0.2f)
                    lineTo(c.x - r * 0.85f, c.y + r * 0.7f)
                    close()
                }
                drawPath(p, color = primary, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round))
            }
            CursorStyle.ORBIT_DOT -> {
                drawCircle(color = secondary.copy(alpha = 0.7f), radius = r, center = c, style = Stroke(1.6.dp.toPx()))
                drawCircle(color = primary, radius = r * 0.36f, center = c)
                drawCircle(color = Color.White, radius = r * 0.18f, center = Offset(c.x + r, c.y))
            }
        }
    }
}
