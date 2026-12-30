package com.example.actions

import com.example.data.CursorStyle

data class NormalizedPoint(
    val x: Float,
    val y: Float,
)

data class DrawStroke(
    val id: String,
    val colorHex: String,
    val strokeWidth: Float = 8f,
    val filled: Boolean = false,
    val closed: Boolean = false,
    val points: List<NormalizedPoint>,
    val isUserDrawn: Boolean = false,
    val label: String = "",
    val layerId: Int = 0,
    val isEraser: Boolean = false,
)

data class DrawingLayer(
    val id: Int,
    val name: String,
    val visible: Boolean = true,
)

enum class DrawTool(val label: String) {
    BRUSH("Brush"),
    PENCIL("Pencil"),
    ERASER("Eraser"),
    LINE("Line"),
    RECT("Box"),
    CIRCLE("Circle"),
    TRIANGLE("Triangle"),
}

data class AiDrawingResult(
    val title: String,
    val spokenReply: String,
    val strokes: List<DrawStroke>,
)

sealed interface DeviceAction {
    data class OpenUrl(val url: String, val label: String) : DeviceAction
    data class SearchWeb(val query: String) : DeviceAction
    data class ResearchTopic(val query: String) : DeviceAction
    data class OpenSearchResult(val index: Int) : DeviceAction
    data class SearchYouTube(val query: String) : DeviceAction
    data class OpenApp(val appQuery: String) : DeviceAction
    data object OpenGallery : DeviceAction
    data object OpenCamera : DeviceAction
    data class OpenSettings(val section: String) : DeviceAction
    data class SetAlarm(val hour: Int, val minute: Int, val label: String) : DeviceAction
    data class SetTimer(val seconds: Int, val label: String) : DeviceAction
    data class CreateReminder(val title: String, val tomorrow: Boolean = false) : DeviceAction
    data class OpenMaps(val query: String) : DeviceAction
    data class Calculate(val expressionText: String) : DeviceAction
    data object OpenFilePicker : DeviceAction
    data class WriteDocument(val title: String, val prompt: String) : DeviceAction
    data class DraftSms(val recipient: String, val body: String) : DeviceAction
    data class DraftEmail(val subject: String, val body: String) : DeviceAction
    data class RememberFact(val fact: String) : DeviceAction
    data object RecallMemories : DeviceAction
    data class ForgetFact(val query: String) : DeviceAction
    data class DrawOnCanvas(val prompt: String, val append: Boolean = false) : DeviceAction
    data object ClearCanvas : DeviceAction
    data object UndoCanvas : DeviceAction
    data object RedoCanvas : DeviceAction
    data object ShareCanvas : DeviceAction
    data class ChangeCursorStyle(val style: CursorStyle) : DeviceAction
    data class ChangeCursorPalette(val paletteId: String, val displayName: String) : DeviceAction
    data class NavigateTab(val tabName: String) : DeviceAction
    data class SwitchProvider(val query: String) : DeviceAction
    data class SetSpeechRate(val rate: Float, val label: String) : DeviceAction
}

data class ActionOutcome(
    val success: Boolean,
    val spokenMessage: String,
    val badgeLabel: String? = null,
)
