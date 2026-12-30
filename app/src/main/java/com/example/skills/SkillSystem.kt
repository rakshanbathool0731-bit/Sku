package com.example.skills

enum class CommandCategory(val label: String) {
    APP_LAUNCH("App Launch"),
    WEB_SEARCH("Web Search"),
    RESEARCH("Research"),
    DRAWING("Drawing"),
    WRITING("Writing"),
    CALCULATION("Calculation"),
    FILE_OPERATION("File Operation"),
    DEVICE_SETTINGS("Device Settings"),
    COMMUNICATION("Communication"),
    NAVIGATION("Navigation"),
    REMINDER("Reminder"),
    MEMORY("Memory"),
    CURSOR_CONTROL("Cursor Control"),
    GENERAL_AI("General AI"),
}

data class PipelineStep(
    val stage: String,
    val detail: String,
    val done: Boolean = true,
)

data class PipelineTrace(
    val category: CommandCategory,
    val summary: String,
    val steps: List<PipelineStep>,
    val timestamp: Long = System.currentTimeMillis(),
)

data class SkillDefinition(
    val id: String,
    val name: String,
    val description: String,
    val category: CommandCategory,
    val permissionNote: String,
    val examples: List<String>,
    val enabledByDefault: Boolean = true,
)

object SkillRegistry {
    val allSkills: List<SkillDefinition> = listOf(
        SkillDefinition(
            id = "app_control",
            name = "App Control",
            description = "Launch installed Android apps, gallery, camera, calculator, and system settings.",
            category = CommandCategory.APP_LAUNCH,
            permissionNote = "Uses standard Android Intents & PackageManager.",
            examples = listOf("Open Google", "Open YouTube", "Open my gallery", "Turn on Wi-Fi"),
        ),
        SkillDefinition(
            id = "browser_research",
            name = "Browser & Research",
            description = "Search Google/YouTube, run live research summaries, and follow up on the first result.",
            category = CommandCategory.RESEARCH,
            permissionNote = "Uses HTTPS Internet access & browser Intents.",
            examples = listOf("Search for ancient Egypt", "Find info about Persephone", "Open the first result"),
        ),
        SkillDefinition(
            id = "drawing",
            name = "Universal Drawing",
            description = "Draw structured AI artwork live on the integrated canvas or via optional Accessibility gestures.",
            category = CommandCategory.DRAWING,
            permissionNote = "Optional Accessibility Service only for external apps.",
            examples = listOf("Draw a rocket", "Draw an anime character", "Add a glowing moon"),
        ),
        SkillDefinition(
            id = "calculator",
            name = "Calculator",
            description = "Instant accurate math calculations from spoken or typed expressions.",
            category = CommandCategory.CALCULATION,
            permissionNote = "Runs locally with zero permissions.",
            examples = listOf("What is 25% of 480", "Calculate 14 times 27", "Square root of 144"),
        ),
        SkillDefinition(
            id = "reminders",
            name = "Alarms & Reminders",
            description = "Create real Android alarms, countdown timers, and calendar reminders.",
            category = CommandCategory.REMINDER,
            permissionNote = "Uses Clock & Calendar Intents (no background spying).",
            examples = listOf("Set an alarm for 7 AM", "Timer for 5 minutes", "Remind me to study tomorrow"),
        ),
        SkillDefinition(
            id = "files",
            name = "Files & Documents",
            description = "Open documents or save AI-written notes directly to your phone via Storage Access Framework.",
            category = CommandCategory.FILE_OPERATION,
            permissionNote = "Zero broad storage permissions (Android SAF picker).",
            examples = listOf("Find a file on my phone", "Save a document"),
        ),
        SkillDefinition(
            id = "camera",
            name = "Camera",
            description = "Launch the phone camera immediately by voice or text.",
            category = CommandCategory.DEVICE_SETTINGS,
            permissionNote = "Uses standard Camera Intent.",
            examples = listOf("Open camera", "Take a photo"),
        ),
        SkillDefinition(
            id = "communication",
            name = "Communication",
            description = "Draft SMS messages or emails with mandatory user confirmation before opening.",
            category = CommandCategory.COMMUNICATION,
            permissionNote = "Always asks explicit confirmation before action.",
            examples = listOf("Text mom hello", "Send email about project"),
        ),
        SkillDefinition(
            id = "memory",
            name = "Persistent Memory",
            description = "Save facts, preferences, and custom instructions independently from temporary chats.",
            category = CommandCategory.MEMORY,
            permissionNote = "Stored locally inside Room database.",
            examples = listOf("Remember I like short answers", "What do you remember about me?"),
        ),
        SkillDefinition(
            id = "voice_cursor",
            name = "Voice & AI Cursor",
            description = "Change speaking speed, cursor shape, glow color, or active AI model by voice.",
            category = CommandCategory.CURSOR_CONTROL,
            permissionNote = "Runs locally in preferences.",
            examples = listOf("Cursor arrow", "Cursor nebula", "Speak faster", "Switch to OpenAI"),
        ),
    )

    fun defaultEnabledIds(): Set<String> = allSkills.filter { it.enabledByDefault }.map { it.id }.toSet()
}
