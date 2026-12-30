package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.data.CursorConfig
import com.example.data.CursorStyle
import com.example.data.VoicePhase
import com.example.ui.theme.findCursorPalette
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private data class TrailPoint(val position: Offset, val bornAt: Long)

/**
 * Full-bleed atmospheric SkyDive Voice Orb rendered dynamically in the user's chosen
 * AI Cursor style & color palette, responding smoothly to mic RMS amplitude and voice phase.
 */
@Composable
fun SkyDiveVoiceOrb(
    cursorConfig: CursorConfig,
    phase: VoicePhase,
    audioLevel: Float,
    modifier: Modifier = Modifier,
) {
    val palette = remember(cursorConfig.paletteId) { findCursorPalette(cursorConfig.paletteId) }
    val infinite = rememberInfiniteTransition(label = "orb_motion")

    val speedFactor = (1f / cursorConfig.motionSpeed.coerceIn(0.25f, 2.0f))
    val rotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = (when (phase) {
                    VoicePhase.THINKING -> 2200
                    VoicePhase.SPEAKING -> 4200
                    VoicePhase.LISTENING -> 5000
                    else -> 9500
                } * speedFactor).toInt().coerceAtLeast(800),
                easing = LinearEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orb_rotation",
    )

    val breath by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = (when (phase) {
                    VoicePhase.SPEAKING -> 580
                    VoicePhase.LISTENING -> 900
                    VoicePhase.THINKING -> 760
                    else -> 2600
                } * speedFactor).toInt().coerceAtLeast(350),
                easing = LinearEasing,
            ),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "orb_breath",
    )

    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = (2000 * speedFactor).toInt().coerceAtLeast(600),
                easing = LinearEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orb_wave",
    )

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val minDim = min(size.width, size.height)
        val baseRadius = minDim * 0.25f * cursorConfig.sizeScale.coerceIn(0.75f, 1.32f)

        val energy = when (phase) {
            VoicePhase.LISTENING -> (0.28f + audioLevel * 0.85f).coerceIn(0f, 1.2f)
            VoicePhase.SPEAKING -> (0.45f + breath * 0.55f)
            VoicePhase.THINKING -> (0.35f + breath * 0.25f)
            VoicePhase.ERROR -> 0.15f
            VoicePhase.IDLE -> breath * 0.14f
        }

        val primaryColor = if (phase == VoicePhase.ERROR) Color(0xFFFF6B7A) else palette.primary
        val secondaryColor = if (phase == VoicePhase.ERROR) Color(0xFFFF98A6) else palette.secondary
        val glowColor = if (phase == VoicePhase.ERROR) Color(0xFFFF4D66) else palette.glow

        // Deep ambient aura glow
        val glowRadius = baseRadius * (2.1f + energy * 0.55f)
        val glowAlpha = (0.16f + cursorConfig.glowIntensity * 0.28f + energy * 0.12f).coerceIn(0f, 0.7f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    glowColor.copy(alpha = glowAlpha),
                    secondaryColor.copy(alpha = glowAlpha * 0.4f),
                    Color.Transparent,
                ),
                center = center,
                radius = glowRadius,
            ),
            radius = glowRadius,
            center = center,
        )

        // Concentric harmonic acoustic rings
        val ringCount = when (phase) {
            VoicePhase.SPEAKING, VoicePhase.LISTENING -> 3
            VoicePhase.THINKING -> 2
            else -> 1
        }
        for (i in 1..ringCount) {
            val t = ((breath + i * 0.31f) % 1f)
            val r = baseRadius * (1.12f + t * (0.42f + energy * 0.38f))
            val alpha = (1f - t) * (0.28f + energy * 0.22f) * cursorConfig.glowIntensity.coerceAtLeast(0.2f)
            drawCircle(
                color = if (i % 2 == 0) secondaryColor.copy(alpha = alpha) else primaryColor.copy(alpha = alpha),
                radius = r,
                center = center,
                style = Stroke(width = (1.5f + (1f - t) * 2.5f).dp.toPx()),
            )
        }

        // Voice-reactive organic wave halo when listening or speaking
        if (phase == VoicePhase.LISTENING || phase == VoicePhase.SPEAKING || phase == VoicePhase.THINKING) {
            val wavePath = Path()
            val samples = 72
            for (s in 0..samples) {
                val angle = (s.toFloat() / samples) * 2f * PI.toFloat()
                val ripple = sin(angle * 4f + wavePhase) * 0.5f + cos(angle * 6f - wavePhase * 1.4f) * 0.5f
                val r = baseRadius * (1.06f + energy * 0.14f) + ripple * baseRadius * (0.04f + energy * 0.09f)
                val x = center.x + cos(angle) * r
                val y = center.y + sin(angle) * r
                if (s == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
            }
            wavePath.close()
            drawPath(
                path = wavePath,
                brush = Brush.sweepGradient(
                    colors = listOf(primaryColor, secondaryColor, primaryColor),
                    center = center,
                ),
                style = Stroke(width = (2.5f + energy * 1.6f).dp.toPx()),
            )
        }

        // Central luminous sphere inspired by SkyDive fluid clouds
        val coreRadius = baseRadius * (1f + energy * 0.12f)
        rotate(degrees = rotation, pivot = center) {
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.96f),
                        secondaryColor.copy(alpha = 0.92f),
                        Color(0xFF0A1428),
                    ),
                    start = Offset(center.x - coreRadius, center.y - coreRadius),
                    end = Offset(center.x + coreRadius, center.y + coreRadius),
                ),
                radius = coreRadius,
                center = center,
            )
            // Soft swirling sky ribbons inside the sphere
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.55f), Color.Transparent),
                    center = Offset(center.x - coreRadius * 0.28f, center.y - coreRadius * 0.30f),
                    radius = coreRadius * 0.85f,
                ),
                radius = coreRadius * 0.95f,
                center = center,
            )
        }

        // Subtle inner cursor silhouette glyph matching the user's selected CursorStyle!
        drawAiCursorGlyph(
            center = center,
            radius = coreRadius * 0.44f,
            style = cursorConfig.style,
            primary = Color.White.copy(alpha = 0.95f),
            secondary = primaryColor,
            glow = glowColor,
            glowIntensity = cursorConfig.glowIntensity * 0.6f,
            rotation = if (cursorConfig.style == CursorStyle.ORBIT_DOT || cursorConfig.style == CursorStyle.NEURAL_SPARK) rotation else 0f,
            phase = wavePhase,
        )
    }
}

/**
 * Interactive floating AI Cursor canvas used both in the Cursor Studio playground
 * and optionally as a live translucent overlay gliding smoothly across the app.
 */
@Composable
fun InteractiveCursorCanvas(
    cursorConfig: CursorConfig,
    phase: VoicePhase,
    modifier: Modifier = Modifier,
    audioLevel: Float = 0f,
    interactive: Boolean = true,
    initialFraction: Offset = Offset(0.5f, 0.5f),
) {
    val palette = remember(cursorConfig.paletteId) { findCursorPalette(cursorConfig.paletteId) }
    var cursorPos by remember { mutableStateOf<Offset?>(null) }
    var targetPos by remember { mutableStateOf<Offset?>(null) }
    val trail = remember { mutableStateListOf<TrailPoint>() }
    var rippleOrigin by remember { mutableStateOf<Offset?>(null) }
    var rippleProgress by remember { mutableFloatStateOf(1f) }

    val infinite = rememberInfiniteTransition(label = "cursor_loop")
    val spin by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = (4200 / cursorConfig.motionSpeed.coerceIn(0.25f, 2f)).toInt().coerceAtLeast(1000),
                easing = LinearEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "cursor_spin",
    )
    val pulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "cursor_pulse",
    )

    // Smooth spring-like cursor chase & trail decay
    LaunchedEffect(cursorConfig.motionSpeed, cursorConfig.showTrails) {
        while (true) {
            val cur = cursorPos
            val tgt = targetPos
            if (cur != null && tgt != null) {
                val lerp = (0.14f * cursorConfig.motionSpeed).coerceIn(0.06f, 0.42f)
                val next = Offset(
                    cur.x + (tgt.x - cur.x) * lerp,
                    cur.y + (tgt.y - cur.y) * lerp,
                )
                cursorPos = next
                if (cursorConfig.showTrails && (next - cur).getDistance() > 1.8f) {
                    trail.add(TrailPoint(next, System.currentTimeMillis()))
                    if (trail.size > 24) trail.removeAt(0)
                }
            }
            val now = System.currentTimeMillis()
            trail.removeAll { now - it.bornAt > 480L }
            if (rippleProgress < 1f) {
                rippleProgress = (rippleProgress + 0.055f).coerceAtMost(1f)
            }
            delay(16L)
        }
    }

    val gestureModifier = if (interactive) {
        Modifier
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    targetPos = offset
                    if (cursorPos == null) cursorPos = offset
                    rippleOrigin = offset
                    rippleProgress = 0f
                }
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset ->
                        targetPos = offset
                        if (cursorPos == null) cursorPos = offset
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        targetPos = change.position
                    },
                )
            }
    } else {
        Modifier
    }

    Box(modifier = modifier.then(gestureModifier)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val resolvedPos = cursorPos ?: Offset(
                size.width * initialFraction.x,
                size.height * initialFraction.y,
            ).also {
                cursorPos = it
                targetPos = it
            }

            // Tap ripple ring
            val ro = rippleOrigin
            if (ro != null && rippleProgress < 1f) {
                val radius = (18f + rippleProgress * 58f).dp.toPx() * cursorConfig.sizeScale.coerceIn(0.7f, 1.4f)
                drawCircle(
                    color = palette.primary.copy(alpha = (1f - rippleProgress) * 0.55f),
                    radius = radius,
                    center = ro,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }

            // Luminous cursor trail
            if (cursorConfig.showTrails && trail.isNotEmpty()) {
                val now = System.currentTimeMillis()
                trail.forEach { pt ->
                    val age = ((now - pt.bornAt) / 480f).coerceIn(0f, 1f)
                    val alpha = (1f - age) * 0.42f * cursorConfig.glowIntensity.coerceAtLeast(0.35f)
                    val r = (10f * (1f - age * 0.7f) * cursorConfig.sizeScale).dp.toPx()
                    drawCircle(
                        color = palette.primary.copy(alpha = alpha),
                        radius = r,
                        center = pt.position,
                    )
                }
            }

            val voiceBoost = when (phase) {
                VoicePhase.LISTENING -> 1f + audioLevel * 0.35f
                VoicePhase.SPEAKING -> 1f + (sin(pulse * 2f) * 0.14f + 0.14f)
                VoicePhase.THINKING -> 1f + sin(pulse) * 0.08f
                else -> 1f
            }
            val cursorRadius = 20.dp.toPx() * cursorConfig.sizeScale * voiceBoost

            drawAiCursorGlyph(
                center = resolvedPos,
                radius = cursorRadius,
                style = cursorConfig.style,
                primary = palette.primary,
                secondary = palette.secondary,
                glow = palette.glow,
                glowIntensity = cursorConfig.glowIntensity,
                rotation = spin,
                phase = pulse,
            )
        }
    }
}

internal fun DrawScope.drawAiCursorGlyph(
    center: Offset,
    radius: Float,
    style: CursorStyle,
    primary: Color,
    secondary: Color,
    glow: Color,
    glowIntensity: Float,
    rotation: Float,
    phase: Float,
) {
    // Soft outer halo
    if (glowIntensity > 0.02f) {
        val haloRadius = radius * (1.85f + glowIntensity * 0.8f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(glow.copy(alpha = 0.45f * glowIntensity), Color.Transparent),
                center = center,
                radius = haloRadius,
            ),
            radius = haloRadius,
            center = center,
        )
    }

    when (style) {
        CursorStyle.ORB -> {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.9f), primary, secondary.copy(alpha = 0.8f)),
                    center = Offset(center.x - radius * 0.25f, center.y - radius * 0.25f),
                    radius = radius * 1.15f,
                ),
                radius = radius * 0.78f,
                center = center,
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.55f),
                radius = radius * 0.98f,
                center = center,
                style = Stroke(width = (radius * 0.1f).coerceAtLeast(1.5f)),
            )
        }

        CursorStyle.ARROW -> {
            val path = Path().apply {
                moveTo(center.x - radius * 0.52f, center.y - radius * 0.82f)
                lineTo(center.x + radius * 0.78f, center.y + radius * 0.06f)
                lineTo(center.x + radius * 0.08f, center.y + radius * 0.22f)
                lineTo(center.x - radius * 0.18f, center.y + radius * 0.88f)
                close()
            }
            drawPath(
                path = path,
                brush = Brush.linearGradient(listOf(primary, secondary)),
            )
            drawPath(
                path = path,
                color = Color.White.copy(alpha = 0.9f),
                style = Stroke(width = (radius * 0.09f).coerceAtLeast(1.5f), join = StrokeJoin.Round),
            )
        }

        CursorStyle.PULSE_RING -> {
            drawCircle(
                color = primary,
                radius = radius * 0.92f,
                center = center,
                style = Stroke(width = (radius * 0.16f).coerceAtLeast(2f)),
            )
            drawCircle(
                color = secondary.copy(alpha = 0.65f),
                radius = radius * (0.52f + sin(phase) * 0.08f),
                center = center,
                style = Stroke(width = (radius * 0.08f).coerceAtLeast(1.2f)),
            )
            drawCircle(
                color = Color.White,
                radius = radius * 0.24f,
                center = center,
            )
        }

        CursorStyle.NEURAL_SPARK -> {
            rotate(degrees = rotation * 0.35f, pivot = center) {
                val inner = radius * 0.32f
                val outer = radius * 1.02f
                val path = Path().apply {
                    moveTo(center.x, center.y - outer)
                    quadraticTo(center.x + inner * 0.55f, center.y - inner * 0.55f, center.x + outer, center.y)
                    quadraticTo(center.x + inner * 0.55f, center.y + inner * 0.55f, center.x, center.y + outer)
                    quadraticTo(center.x - inner * 0.55f, center.y + inner * 0.55f, center.x - outer, center.y)
                    quadraticTo(center.x - inner * 0.55f, center.y - inner * 0.55f, center.x, center.y - outer)
                    close()
                }
                drawPath(
                    path = path,
                    brush = Brush.linearGradient(listOf(Color.White, primary, secondary)),
                )
            }
        }

        CursorStyle.HOLO_WING -> {
            val path = Path().apply {
                moveTo(center.x, center.y - radius * 0.92f)
                lineTo(center.x + radius * 0.85f, center.y + radius * 0.72f)
                lineTo(center.x, center.y + radius * 0.24f)
                lineTo(center.x - radius * 0.85f, center.y + radius * 0.72f)
                close()
            }
            drawPath(
                path = path,
                brush = Brush.verticalGradient(listOf(primary, secondary)),
            )
            drawPath(
                path = path,
                color = Color.White.copy(alpha = 0.88f),
                style = Stroke(width = (radius * 0.08f).coerceAtLeast(1.4f), join = StrokeJoin.Round, cap = StrokeCap.Round),
            )
        }

        CursorStyle.ORBIT_DOT -> {
            drawCircle(
                color = primary.copy(alpha = 0.45f),
                radius = radius * 0.92f,
                center = center,
                style = Stroke(width = (radius * 0.07f).coerceAtLeast(1.2f)),
            )
            drawCircle(
                brush = Brush.radialGradient(listOf(Color.White, primary)),
                radius = radius * 0.36f,
                center = center,
            )
            val rad1 = Math.toRadians(rotation.toDouble())
            val rad2 = Math.toRadians((rotation + 180f).toDouble())
            drawCircle(
                color = secondary,
                radius = radius * 0.16f,
                center = Offset(
                    center.x + (cos(rad1) * radius * 0.92f).toFloat(),
                    center.y + (sin(rad1) * radius * 0.92f).toFloat(),
                ),
            )
            drawCircle(
                color = Color.White,
                radius = radius * 0.13f,
                center = Offset(
                    center.x + (cos(rad2) * radius * 0.92f).toFloat(),
                    center.y + (sin(rad2) * radius * 0.92f).toFloat(),
                ),
            )
        }
    }
}
