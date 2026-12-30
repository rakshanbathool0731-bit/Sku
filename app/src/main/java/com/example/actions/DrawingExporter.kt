package com.example.actions

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import androidx.core.graphics.toColorInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private const val CANVAS_BG_HEX = "#060A14"
private const val DEFAULT_STROKE_HEX = "#5CE1FF"

object DrawingExporter {
    suspend fun exportAndShare(
        context: Context,
        strokes: List<DrawStroke>,
        title: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val size = 1080
            val bitmap = createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val bgColor = CANVAS_BG_HEX.toColorInt()
            canvas.drawColor(bgColor)

            strokes.forEach { stroke ->
                if (stroke.points.size < 2) return@forEach
                val parsedColor = if (stroke.isEraser) {
                    bgColor
                } else {
                    try {
                        stroke.colorHex.toColorInt()
                    } catch (_: Exception) {
                        DEFAULT_STROKE_HEX.toColorInt()
                    }
                }

                val path = Path()
                stroke.points.forEachIndexed { idx, pt ->
                    val px = (pt.x / 1000f) * size
                    val py = (pt.y / 1000f) * size
                    if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                if (stroke.closed || stroke.filled) {
                    path.close()
                }

                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = parsedColor
                    strokeWidth = (stroke.strokeWidth / 1000f) * size * 1.35f
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                    style = if (stroke.filled && !stroke.isEraser) Paint.Style.FILL else Paint.Style.STROKE
                }
                canvas.drawPath(path, paint)

                // Crisp outline for filled strokes for depth
                if (stroke.filled && stroke.points.size >= 3 && !stroke.isEraser) {
                    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = parsedColor
                        alpha = 200
                        strokeWidth = 3f
                        style = Paint.Style.STROKE
                        strokeJoin = Paint.Join.ROUND
                    }
                    canvas.drawPath(path, strokePaint)
                }
            }

            val dir = File(context.cacheDir, "drawings").apply { mkdirs() }
            // Prune cached exports older than 24h so storage stays tidy
            val cutoff = System.currentTimeMillis() - 86_400_000L
            dir.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }

            val safeName = title.lowercase().replace(Regex("[^a-z0-9]+"), "_").take(24).ifBlank { "skydive_art" }
            val file = File(dir, "${safeName}_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 96, out)
            }
            bitmap.recycle()

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )

            withContext(Dispatchers.Main) {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, title)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val chooser = Intent.createChooser(shareIntent, "Share drawing to any app").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
