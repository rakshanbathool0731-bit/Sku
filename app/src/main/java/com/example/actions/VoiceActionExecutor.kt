package com.example.actions

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import androidx.core.net.toUri
import com.example.data.CursorStyle
import com.example.skills.SafeMathEvaluator
import java.net.URLEncoder
import java.util.Calendar
import java.util.Locale

private const val TAG = "VoiceActionExecutor"

object VoiceActionExecutor {

    private val knownWebsites = mapOf(
        "google" to ("https://www.google.com" to "Google"),
        "youtube" to ("https://www.youtube.com" to "YouTube"),
        "gmail" to ("https://mail.google.com" to "Gmail"),
        "reddit" to ("https://www.reddit.com" to "Reddit"),
        "wikipedia" to ("https://www.wikipedia.org" to "Wikipedia"),
        "github" to ("https://github.com" to "GitHub"),
        "twitter" to ("https://x.com" to "X"),
        "x" to ("https://x.com" to "X"),
        "instagram" to ("https://www.instagram.com" to "Instagram"),
        "tiktok" to ("https://www.tiktok.com" to "TikTok"),
        "amazon" to ("https://www.amazon.com" to "Amazon"),
        "netflix" to ("https://www.netflix.com" to "Netflix"),
        "spotify" to ("https://open.spotify.com" to "Spotify"),
        "chatgpt" to ("https://chatgpt.com" to "ChatGPT"),
        "weather" to ("https://weather.com" to "Weather"),
        "news" to ("https://news.google.com" to "Google News"),
    )

    private val drawingAppKeywords = listOf(
        "drawing app",
        "drawing application",
        "paint app",
        "sketch app",
        "canvas",
        "whiteboard",
        "skydive draw",
        "draw pad",
        "sketchbook",
    )

    private val ordinalMap = mapOf(
        "first" to 0, "1st" to 0, "one" to 0, "1" to 0,
        "second" to 1, "2nd" to 1, "two" to 1, "2" to 1,
        "third" to 2, "3rd" to 2, "three" to 2, "3" to 2,
        "fourth" to 3, "4th" to 3, "four" to 3, "4" to 3,
    )

    /**
     * Parses a spoken or typed command into a concrete DeviceAction.
     * Supports optional "GPT SKYDIVE" wake prefix. Returns null for ordinary AI conversation.
     */
    fun parseVoiceCommand(rawText: String): DeviceAction? {
        val text = rawText.trim()
        if (text.isEmpty()) return null
        val stripped = text
            .replace(Regex("^(?:(?:hey|ok|okay|hi)\\s+)?(?:gpt\\s+)?skydive[,\\s]*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^(?:(?:hey|ok|okay|please|can you|could you|just)\\s+)+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("[.!?]+$"), "")
            .trim()
        val lower = stripped.lowercase(Locale.US)

        // 1. Contextual follow-up: "open the first result"
        Regex("^(?:open|click|show|visit)\\s+(?:the\\s+)?(first|1st|second|2nd|third|3rd|fourth|4th|1|2|3|4)(?:\\s+(?:search\\s+)?(?:result|link|one))?$")
            .find(lower)?.let { m ->
                ordinalMap[m.groupValues[1]]?.let { idx ->
                    return DeviceAction.OpenSearchResult(idx)
                }
            }

        // 2. Persistent Memory commands (preserve original casing)
        Regex("^(?:remember(?:\\s+that)?|save to memory(?:\\s+that)?|note that)\\s+(.+)$", RegexOption.IGNORE_CASE)
            .find(stripped)?.let { m ->
                val fact = m.groupValues[1].trim()
                if (fact.length >= 3) return DeviceAction.RememberFact(fact)
            }
        if (lower.contains("what do you remember") || lower == "show my memory" || lower == "show memories") {
            return DeviceAction.RecallMemories
        }
        Regex("^forget(?:\\s+about|\\s+that)?\\s+(.+)$", RegexOption.IGNORE_CASE).find(stripped)?.let { m ->
            val q = m.groupValues[1].trim()
            if (q.isNotEmpty()) return DeviceAction.ForgetFact(q)
        }

        // 3. Calculator instant math
        if (SafeMathEvaluator.tryEvaluateSpokenMath(lower) != null) {
            return DeviceAction.Calculate(lower)
        }

        // 4. File & Document operations
        if (lower.contains("find a file") || lower.contains("open a file") || lower.contains("pick a file") ||
            lower == "open files" || lower == "browse files"
        ) {
            return DeviceAction.OpenFilePicker
        }
        Regex("^(?:write|create|draft)\\s+(?:a\\s+)?(?:document|note|essay|story|report)\\s+(?:about|on|called|titled)?\\s*(.+)$")
            .find(lower)?.let { m ->
                val topic = m.groupValues[1].trim()
                if (topic.isNotEmpty()) {
                    return DeviceAction.WriteDocument(
                        title = topic.replaceFirstChar { it.uppercase() }.take(36),
                        prompt = rawText,
                    )
                }
            }

        // 5. Reminders, Alarms & Timers
        Regex("^remind me(?:\\s+to)?\\s+(.+)$").find(lower)?.let { m ->
            val body = m.groupValues[1].trim()
            val isTomorrow = body.contains("tomorrow")
            val cleaned = body.replace(Regex("\\b(tomorrow|today|later)\\b"), "").trim().ifBlank { body }
            return DeviceAction.CreateReminder(cleaned.replaceFirstChar { it.uppercase() }, tomorrow = isTomorrow)
        }
        Regex("(?:set\\s+(?:an?\\s+)?alarm\\s+for|wake me up at)\\s+(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|a\\.m\\.|p\\.m\\.)?")
            .find(lower)?.let { match ->
                var hour = match.groupValues[1].toIntOrNull() ?: return@let
                val minute = match.groupValues[2].toIntOrNull() ?: 0
                val ampm = match.groupValues[3].replace(".", "")
                if (ampm == "pm" && hour in 1..11) hour += 12
                if (ampm == "am" && hour == 12) hour = 0
                if (hour in 0..23 && minute in 0..59) {
                    return DeviceAction.SetAlarm(hour, minute, "GPT SKYDIVE Alarm")
                }
            }
        Regex("(?:set\\s+(?:a\\s+)?timer\\s+for|timer\\s+for)\\s+(\\d+)\\s*(second|seconds|sec|minute|minutes|min|hour|hours)")
            .find(lower)?.let { match ->
                val amount = match.groupValues[1].toIntOrNull() ?: return@let
                val unit = match.groupValues[2]
                val seconds = when {
                    unit.startsWith("hour") -> amount * 3600
                    unit.startsWith("min") -> amount * 60
                    else -> amount
                }
                if (seconds in 1..86400) {
                    return DeviceAction.SetTimer(seconds, "GPT SKYDIVE Timer")
                }
            }

        // 6. Communication (always gated behind explicit confirmation dialog in ViewModel!)
        Regex("^(?:send (?:a )?(?:text|sms|message) to|text|message)\\s+(.+?)\\s+saying\\s+(.+)$", RegexOption.IGNORE_CASE)
            .find(stripped)?.let { m ->
                val recipient = m.groupValues[1].trim()
                val msg = m.groupValues[2].trim()
                if (recipient.isNotEmpty() && msg.isNotEmpty()) {
                    return DeviceAction.DraftSms(recipient, msg)
                }
            }
        Regex("^(?:send (?:a )?(?:text|sms|message) to|text|message)\\s+(\\+?\\d[\\d-]{2,15}|[A-Za-z][A-Za-z0-9]{1,18})\\s+(.+)$", RegexOption.IGNORE_CASE)
            .find(stripped)?.let { m ->
                val recipient = m.groupValues[1].trim()
                val msg = m.groupValues[2].trim()
                if (recipient.isNotEmpty() && msg.isNotEmpty()) {
                    return DeviceAction.DraftSms(recipient, msg)
                }
            }
        Regex("^(?:send (?:an )?email|email)\\s+(?:about\\s+)?(.+)$", RegexOption.IGNORE_CASE)
            .find(stripped)?.let { m ->
                val subject = m.groupValues[1].trim()
                if (subject.isNotEmpty()) return DeviceAction.DraftEmail(subject, "")
            }

        // 7. Canvas Controls & Live AI Drawing
        if (lower in listOf("clear drawing", "clear the drawing", "clear canvas", "clear the canvas", "erase everything", "erase canvas")) {
            return DeviceAction.ClearCanvas
        }
        if (lower in listOf("undo", "undo that", "undo last stroke", "undo drawing")) {
            return DeviceAction.UndoCanvas
        }
        if (lower in listOf("redo", "redo that", "redo stroke", "redo drawing")) {
            return DeviceAction.RedoCanvas
        }
        if (lower.contains("share drawing") || lower.contains("share my drawing") || lower.contains("export drawing")) {
            return DeviceAction.ShareCanvas
        }
        Regex("^(?:add|draw another|also draw|also add)\\s+(.+?)(?:\\s+(?:to|on|in)\\s+(?:the\\s+|my\\s+)?(?:drawing|canvas|picture|sketch))?$", RegexOption.IGNORE_CASE)
            .find(stripped)?.let { match ->
                val target = match.groupValues[1].trim()
                if (target.isNotEmpty() && !lower.contains("app")) {
                    return DeviceAction.DrawOnCanvas(prompt = target, append = true)
                }
            }
        Regex("^(?:draw|sketch|paint|doodle|illustrate)(?:\\s+me)?\\s+(.+?)(?:\\s+(?:in|on)\\s+(?:the\\s+|my\\s+)?(?:drawing app|drawing application|draw app|canvas|sketch app|paint app|skydive))?$", RegexOption.IGNORE_CASE)
            .find(stripped)?.let { match ->
                val target = match.groupValues[1].trim()
                if (target.isNotEmpty()) {
                    return DeviceAction.DrawOnCanvas(prompt = target, append = false)
                }
            }

        // 8. In-app tab navigation
        when {
            lower == "open draw" || lower == "go to draw" || lower == "open canvas" ||
                lower == "open drawing" || lower == "open drawing app" || lower == "open my drawing application" ||
                lower == "open the drawing app" ->
                return DeviceAction.NavigateTab("DRAW")
            lower == "go to skills" || lower == "open skills" || lower == "skills dashboard" || lower == "open memory" ->
                return DeviceAction.NavigateTab("SKILLS")
            lower == "go to cursor" || lower == "open cursor" || lower == "customize cursor" || lower == "cursor studio" ->
                return DeviceAction.NavigateTab("CURSOR")
            lower == "go to keys" || lower == "open keys" || lower == "api keys" || lower == "manage keys" || lower == "open settings" ->
                return DeviceAction.NavigateTab("KEYS")
            lower == "go to sky" || lower == "go home" || lower == "open voice" ->
                return DeviceAction.NavigateTab("SKY")
        }

        // 9. Cursor & Voice controls
        if (lower.contains("cursor")) {
            when {
                "arrow" in lower || "pointer" in lower -> return DeviceAction.ChangeCursorStyle(CursorStyle.ARROW)
                "orb" in lower || "sphere" in lower || "ball" in lower -> return DeviceAction.ChangeCursorStyle(CursorStyle.ORB)
                "ring" in lower || "radar" in lower -> return DeviceAction.ChangeCursorStyle(CursorStyle.PULSE_RING)
                "spark" in lower || "star" in lower -> return DeviceAction.ChangeCursorStyle(CursorStyle.NEURAL_SPARK)
                "wing" in lower || "chevron" in lower || "glider" in lower -> return DeviceAction.ChangeCursorStyle(CursorStyle.HOLO_WING)
                "orbit" in lower || "dot" in lower -> return DeviceAction.ChangeCursorStyle(CursorStyle.ORBIT_DOT)
            }
            when {
                "cyan" in lower || "blue" in lower || "sky" in lower -> return DeviceAction.ChangeCursorPalette("sky_cyan", "Sky")
                "mint" in lower || "green" in lower || "aurora" in lower -> return DeviceAction.ChangeCursorPalette("aurora_mint", "Aurora")
                "purple" in lower || "violet" in lower || "nebula" in lower || "pink" in lower -> return DeviceAction.ChangeCursorPalette("cosmic_violet", "Nebula")
                "coral" in lower || "red" in lower || "horizon" in lower -> return DeviceAction.ChangeCursorPalette("sunset_coral", "Horizon")
                "amber" in lower || "gold" in lower || "yellow" in lower || "orange" in lower || "solar" in lower -> return DeviceAction.ChangeCursorPalette("solar_amber", "Solar")
                "white" in lower || "silver" in lower || "frost" in lower -> return DeviceAction.ChangeCursorPalette("frost_silver", "Frost")
            }
        }
        if (lower.contains("speak faster") || lower.contains("talk faster") || lower.contains("faster voice")) {
            return DeviceAction.SetSpeechRate(1.30f, "faster (1.3x)")
        }
        if (lower.contains("speak slower") || lower.contains("talk slower") || lower.contains("slower voice")) {
            return DeviceAction.SetSpeechRate(0.82f, "slower (0.8x)")
        }
        if (lower.contains("normal speed") || lower.contains("reset voice speed")) {
            return DeviceAction.SetSpeechRate(1.0f, "normal (1.0x)")
        }

        // 10. Switch AI provider
        Regex("^(?:switch|change)\\s+(?:ai\\s+)?(?:to|provider to)\\s+(.+)$").find(lower)?.let { match ->
            val target = match.groupValues[1].trim()
            if (target.isNotEmpty() && !target.contains("cursor") && !target.contains("tab")) {
                return DeviceAction.SwitchProvider(target)
            }
        }

        // 11. Live Research vs Web/YouTube Search
        Regex("^(?:find information about|research|look up info on|tell me what the web says about)\\s+(.+)$")
            .find(lower)?.let { m ->
                val topic = m.groupValues[1].trim()
                if (topic.isNotEmpty()) return DeviceAction.ResearchTopic(topic)
            }
        Regex("^(?:play|search youtube for|find on youtube)\\s+(.+?)(?:\\s+on\\s+youtube)?$").find(lower)?.let { match ->
            val query = match.groupValues[1].trim()
            if (query.isNotEmpty() && (lower.contains("youtube") || lower.startsWith("play "))) {
                return DeviceAction.SearchYouTube(query)
            }
        }
        Regex("^(?:search(?:\\s+google)?\\s+for|google|look up|find online)\\s+(.+)$").find(lower)?.let { match ->
            val query = match.groupValues[1].trim()
            if (query.isNotEmpty()) {
                return DeviceAction.SearchWeb(query)
            }
        }

        // 12. Maps / Navigation
        Regex("^(?:directions to|navigate to|open map(?:s)? (?:of|for)|take me to)\\s+(.+)$").find(lower)?.let { match ->
            val place = match.groupValues[1].trim()
            if (place.isNotEmpty()) return DeviceAction.OpenMaps(place)
        }

        // 13. Device Settings shortcuts (Wi-Fi / Bluetooth)
        if (lower.contains("turn on wi-fi") || lower.contains("turn on wifi") ||
            lower.contains("enable wifi") || lower.contains("turn off wifi") ||
            lower.contains("open wifi")
        ) {
            return DeviceAction.OpenSettings("wifi")
        }
        if (lower.contains("turn on bluetooth") || lower.contains("enable bluetooth") ||
            lower.contains("turn off bluetooth") || lower.contains("open bluetooth")
        ) {
            return DeviceAction.OpenSettings("bluetooth")
        }

        // 14. Open Gallery, Camera, Settings, Websites, or Installed Apps
        Regex("^(?:open|launch|start|go to)\\s+(?:my\\s+|the\\s+)?(.+?)(?:\\s+app(?:lication)?)?$").find(lower)?.let { match ->
            val target = match.groupValues[1].trim()
            if (target.isEmpty()) return@let

            if (drawingAppKeywords.any { target.contains(it) }) {
                return DeviceAction.NavigateTab("DRAW")
            }
            if (target == "gallery" || target == "photos" || target == "pictures") {
                return DeviceAction.OpenGallery
            }
            if (target == "camera" || target == "selfie") {
                return DeviceAction.OpenCamera
            }
            if (target.contains("wifi") || target.contains("wi-fi")) {
                return DeviceAction.OpenSettings("wifi")
            }
            if (target.contains("bluetooth")) {
                return DeviceAction.OpenSettings("bluetooth")
            }
            if (target == "phone settings" || target == "device settings" || target == "android settings") {
                return DeviceAction.OpenSettings("main")
            }
            if (target.startsWith("http://") || target.startsWith("https://")) {
                val safeHttps = target.replaceFirst("http://", "https://")
                return DeviceAction.OpenUrl(safeHttps, target.removePrefix("https://").removePrefix("http://"))
            }
            if (target.matches(Regex("""^[a-z0-9-]+(\.[a-z]{2,})+$"""))) {
                return DeviceAction.OpenUrl("https://$target", target)
            }
            knownWebsites[target]?.let { (url, label) ->
                return DeviceAction.OpenUrl(url, label)
            }
            return DeviceAction.OpenApp(target)
        }

        return null
    }

    fun executeSystemAction(context: Context, action: DeviceAction): ActionOutcome {
        return when (action) {
            is DeviceAction.OpenUrl -> launchUrl(context, action.url, action.label)
            is DeviceAction.SearchWeb -> {
                val encoded = URLEncoder.encode(action.query, "UTF-8")
                launchUrl(context, "https://www.google.com/search?q=$encoded", "Google search for ${action.query}")
            }
            is DeviceAction.SearchYouTube -> {
                val encoded = URLEncoder.encode(action.query, "UTF-8")
                launchUrl(context, "https://www.youtube.com/results?search_query=$encoded", "YouTube for ${action.query}")
            }
            is DeviceAction.OpenMaps -> {
                val encoded = URLEncoder.encode(action.query, "UTF-8")
                val intent = Intent(Intent.ACTION_VIEW, "geo:0,0?q=$encoded".toUri()).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                safeStart(context, intent, "Opening maps for ${action.query}.") {
                    launchUrl(context, "https://maps.google.com/?q=$encoded", "Maps for ${action.query}")
                }
            }
            DeviceAction.OpenGallery -> {
                val intent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_APP_GALLERY)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                safeStart(context, intent, "Opening your gallery.") {
                    launchInstalledAppOrFallback(context, "photos")
                }
            }
            DeviceAction.OpenCamera -> {
                val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                safeStart(context, intent, "Opening camera.")
            }
            is DeviceAction.OpenSettings -> {
                val (settingsAction, note) = when (action.section) {
                    "wifi" -> Settings.ACTION_WIFI_SETTINGS to "Android requires you to toggle Wi-Fi directly — opening Wi-Fi settings."
                    "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS to "Android requires you to toggle Bluetooth directly — opening Bluetooth settings."
                    else -> Settings.ACTION_SETTINGS to "Opening phone settings."
                }
                val intent = Intent(settingsAction).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                safeStart(context, intent, note)
            }
            is DeviceAction.SetAlarm -> {
                val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_HOUR, action.hour)
                    putExtra(AlarmClock.EXTRA_MINUTES, action.minute)
                    putExtra(AlarmClock.EXTRA_MESSAGE, action.label)
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                safeStart(context, intent, "Setting an alarm for ${formatTime(action.hour, action.minute)}.")
            }
            is DeviceAction.SetTimer -> {
                val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                    putExtra(AlarmClock.EXTRA_LENGTH, action.seconds)
                    putExtra(AlarmClock.EXTRA_MESSAGE, action.label)
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                safeStart(context, intent, "Starting a timer.")
            }
            is DeviceAction.CreateReminder -> {
                val cal = Calendar.getInstance().apply {
                    if (action.tomorrow) add(Calendar.DAY_OF_YEAR, 1)
                    set(Calendar.HOUR_OF_DAY, if (action.tomorrow) 9 else get(Calendar.HOUR_OF_DAY) + 1)
                    set(Calendar.MINUTE, 0)
                }
                val intent = Intent(Intent.ACTION_INSERT).apply {
                    data = CalendarContract.Events.CONTENT_URI
                    putExtra(CalendarContract.Events.TITLE, action.title)
                    putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, cal.timeInMillis)
                    putExtra(CalendarContract.EXTRA_EVENT_END_TIME, cal.timeInMillis + 30 * 60_000L)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                safeStart(context, intent, "Opening Calendar to save your reminder: ${action.title}.")
            }
            is DeviceAction.DraftSms -> {
                val intent = Intent(Intent.ACTION_SENDTO, "smsto:${Uri.encode(action.recipient)}".toUri()).apply {
                    putExtra("sms_body", action.body)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                safeStart(context, intent, "Opened your Messages app with the drafted text to ${action.recipient}.")
            }
            is DeviceAction.DraftEmail -> {
                val intent = Intent(Intent.ACTION_SENDTO, "mailto:".toUri()).apply {
                    putExtra(Intent.EXTRA_SUBJECT, action.subject)
                    putExtra(Intent.EXTRA_TEXT, action.body)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                safeStart(context, intent, "Opened your email app with subject ${action.subject}.")
            }
            is DeviceAction.OpenApp -> launchInstalledAppOrFallback(context, action.appQuery)
            else -> ActionOutcome(false, "That action could not be launched directly.")
        }
    }

    private fun launchInstalledAppOrFallback(context: Context, rawQuery: String): ActionOutcome {
        val query = rawQuery.trim().lowercase()
        val pm = context.packageManager

        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val apps = try {
            pm.queryIntentActivities(mainIntent, PackageManager.MATCH_DEFAULT_ONLY)
        } catch (e: Exception) {
            Log.w(TAG, "queryIntentActivities failed", e)
            emptyList()
        }

        val bestMatch = apps.firstOrNull { ri ->
            ri.loadLabel(pm).toString().lowercase() == query
        } ?: apps.firstOrNull { ri ->
            val label = ri.loadLabel(pm).toString().lowercase()
            label.contains(query) || query.contains(label)
        }

        if (bestMatch != null) {
            val pkg = bestMatch.activityInfo.packageName
            val label = bestMatch.loadLabel(pm).toString()
            val launchIntent = pm.getLaunchIntentForPackage(pkg)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (launchIntent != null) {
                return safeStart(context, launchIntent, "Opening $label.")
            }
        }

        knownWebsites[query]?.let { (url, label) ->
            return launchUrl(context, url, label)
        }

        return ActionOutcome(
            success = false,
            spokenMessage = "I couldn't find $rawQuery installed on this phone. Try saying 'search for $rawQuery' instead.",
            badgeLabel = "App not found",
        )
    }

    private fun launchUrl(context: Context, url: String, label: String): ActionOutcome {
        val safeUrl = url.trim()
        if (!safeUrl.startsWith("https://")) {
            return ActionOutcome(false, "I only open secure HTTPS links.")
        }
        val intent = Intent(Intent.ACTION_VIEW, safeUrl.toUri()).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return safeStart(context, intent, "Opening $label.")
    }

    private fun safeStart(
        context: Context,
        intent: Intent,
        successMessage: String,
        onMissing: (() -> ActionOutcome)? = null,
    ): ActionOutcome {
        return try {
            context.startActivity(intent)
            ActionOutcome(success = true, spokenMessage = successMessage, badgeLabel = successMessage)
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No activity for intent $intent", e)
            onMissing?.invoke()
                ?: ActionOutcome(false, "No app on this device can handle that action yet.")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch intent $intent", e)
            ActionOutcome(false, "Could not launch that action on this device.")
        }
    }

    private fun formatTime(hour: Int, minute: Int): String {
        val suffix = if (hour >= 12) "PM" else "AM"
        val displayHour = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        return if (minute == 0) "$displayHour $suffix" else String.format(Locale.US, "%d:%02d %s", displayHour, minute, suffix)
    }
}
