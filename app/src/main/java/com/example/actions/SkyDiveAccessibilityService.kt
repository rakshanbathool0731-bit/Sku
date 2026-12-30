package com.example.actions

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.delay

private const val TAG = "SkyDiveAccessibility"

/**
 * Optional, user-enabled Android Accessibility Service used ONLY for confirmed gesture
 * stroke playback on compatible foreground drawing apps.
 * Does NOT retrieve window text, passwords, or run unsolicited automation.
 */
class SkyDiveAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Log.d(TAG, "SkyDiveAccessibilityService connected.")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    /**
     * Dispatches a single stroke as a real Android gesture mapped to the current screen bounds.
     * Note: Compatibility depends on the foreground drawing app accepting injected touch paths.
     */
    fun dispatchStrokeGesture(stroke: DrawStroke, durationMs: Long = 380L): Boolean {
        if (stroke.points.size < 2) return false

        val metrics = resources.displayMetrics
        val marginX = metrics.widthPixels * 0.12f
        val drawWidth = metrics.widthPixels * 0.76f
        val drawTop = metrics.heightPixels * 0.20f
        val drawHeight = metrics.heightPixels * 0.56f

        val path = Path()
        stroke.points.forEachIndexed { index, pt ->
            val x = (marginX + (pt.x / 1000f) * drawWidth).coerceIn(1f, metrics.widthPixels - 2f)
            val y = (drawTop + (pt.y / 1000f) * drawHeight).coerceIn(1f, metrics.heightPixels - 2f)
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        if (stroke.closed) path.close()

        return try {
            val strokeDesc = GestureDescription.StrokeDescription(
                path,
                0L,
                durationMs.coerceIn(100L, 1200L),
            )
            val gesture = GestureDescription.Builder().addStroke(strokeDesc).build()
            dispatchGesture(gesture, null, null)
        } catch (e: Exception) {
            Log.e(TAG, "Gesture dispatch failed", e)
            false
        }
    }

    companion object {
        @Volatile
        private var instance: SkyDiveAccessibilityService? = null

        fun isConnected(): Boolean = instance != null

        fun isEnabledInSettings(context: Context): Boolean {
            return try {
                val enabled = Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                ) ?: return false
                val expected = "${context.packageName}/${SkyDiveAccessibilityService::class.java.name}"
                val splitter = TextUtils.SimpleStringSplitter(':').apply { setString(enabled) }
                while (splitter.hasNext()) {
                    if (splitter.next().equals(expected, ignoreCase = true)) return true
                }
                false
            } catch (_: Exception) {
                false
            }
        }

        suspend fun playStrokesOnForegroundApp(
            strokes: List<DrawStroke>,
            onProgress: (index: Int, total: Int) -> Unit,
        ): Boolean {
            val service = instance ?: return false
            val maxStrokes = strokes.take(28)
            var dispatchedAny = false
            for ((idx, stroke) in maxStrokes.withIndex()) {
                onProgress(idx + 1, maxStrokes.size)
                val ok = service.dispatchStrokeGesture(stroke, durationMs = 340L)
                if (ok) dispatchedAny = true
                delay(420L)
            }
            return dispatchedAny
        }
    }
}
