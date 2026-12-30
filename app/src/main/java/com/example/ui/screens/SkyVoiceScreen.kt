package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AiProviderProfile
import com.example.data.ChatMessage
import com.example.data.CommunicationMode
import com.example.data.CursorConfig
import com.example.data.MessageRole
import com.example.data.VoiceConfig
import com.example.data.VoicePhase
import com.example.ui.VoiceUiState
import com.example.ui.components.InteractiveCursorCanvas
import com.example.ui.components.SkyDiveVoiceOrb
import com.example.ui.theme.SkySuccess
import com.example.ui.theme.SkySurface
import com.example.ui.theme.SkySurfaceVariant
import com.example.ui.theme.SkyVoid
import com.example.ui.theme.findCursorPalette
import kotlin.math.PI
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkyVoiceScreen(
    voiceUi: VoiceUiState,
    messages: List<ChatMessage>,
    cursorConfig: CursorConfig,
    voiceConfig: VoiceConfig,
    activeProvider: AiProviderProfile,
    providers: List<AiProviderProfile>,
    onMicTap: () -> Unit,
    onSendText: (String) -> Unit,
    onSetCommMode: (CommunicationMode) -> Unit,
    onToggleHandsFree: (Boolean) -> Unit,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onNewChat: () -> Unit,
    onSelectProvider: (String) -> Unit,
    onOpenKeysTab: () -> Unit,
    onOpenHistory: () -> Unit,
    onReplayVoice: (String) -> Unit,
    onClearError: () -> Unit,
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
    var permissionDeniedOnce by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) {
            permissionDeniedOnce = false
            onMicTap()
        } else {
            permissionDeniedOnce = true
        }
    }

    var typedInput by remember { mutableStateOf("") }
    var showProviderSheet by remember { mutableStateOf(false) }
    var showPipelineDetails by remember { mutableStateOf(false) }
    val chatListState = rememberLazyListState()

    LaunchedEffect(messages.size, voiceUi.streamingReplyText) {
        val total = messages.size + (if (voiceUi.streamingReplyText.isNotBlank()) 1 else 0)
        if (total > 0) {
            chatListState.animateScrollToItem((total - 1).coerceAtLeast(0))
        }
    }

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_sky_backdrop)
    } else null

    val mode = voiceConfig.communicationMode

    Box(modifier = modifier.fillMaxSize()) {
        AsyncImage(
            model = R.drawable.img_sky_backdrop,
            contentDescription = null,
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            alpha = 0.56f,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(SkyVoid.copy(alpha = 0.88f), SkyVoid.copy(alpha = 0.32f), SkyVoid.copy(alpha = 0.92f))
                    )
                )
        )

        if (cursorConfig.globalOverlayEnabled && mode != CommunicationMode.TEXT) {
            InteractiveCursorCanvas(
                cursorConfig = cursorConfig,
                phase = voiceUi.phase,
                audioLevel = voiceUi.audioLevel,
                interactive = true,
                initialFraction = Offset(0.84f, 0.28f),
                modifier = Modifier.fillMaxSize(),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.Center)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top bar: GPT SKYDIVE logo + API indicator + History / New / Settings
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                    )
                    Surface(
                        onClick = { showProviderSheet = true },
                        color = Color.Transparent,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("provider_switcher_chip"),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (activeProvider.lastTestSuccess == false) MaterialTheme.colorScheme.error else SkySuccess
                                    )
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${activeProvider.label} · ${activeProvider.model}",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                Icons.Rounded.KeyboardArrowDown,
                                contentDescription = stringResource(R.string.cd_provider_chip),
                                tint = palette.primary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onOpenHistory, modifier = Modifier.testTag("open_history_button")) {
                        Icon(Icons.Rounded.History, contentDescription = stringResource(R.string.cd_open_history), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = onNewChat, modifier = Modifier.testTag("new_chat_button")) {
                        Icon(Icons.Rounded.AddComment, contentDescription = stringResource(R.string.cd_new_chat), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = onOpenKeysTab, modifier = Modifier.testTag("open_settings_button")) {
                        Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.cd_open_settings), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Mode Switcher: VOICE | TEXT | HYBRID
            Surface(
                shape = RoundedCornerShape(50),
                color = SkySurface.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    CommunicationMode.entries.forEach { option ->
                        val selected = mode == option
                        Surface(
                            onClick = { onSetCommMode(option) },
                            shape = RoundedCornerShape(50),
                            color = if (selected) palette.primary else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("mode_${option.name.lowercase()}"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) SkyVoid else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // Live 9-stage Command Pipeline Trace badge
            voiceUi.lastPipelineTrace?.let { trace ->
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    onClick = { showPipelineDetails = !showPipelineDetails },
                    shape = RoundedCornerShape(14.dp),
                    color = SkySurface.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "${trace.category.label} · ${trace.summary}",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = if (showPipelineDetails) "Hide" else "Steps",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        AnimatedVisibility(visible = showPipelineDetails) {
                            Column(modifier = Modifier.padding(top = 6.dp)) {
                                trace.steps.forEach { step ->
                                    Text(
                                        text = "✓ ${step.stage}: ${step.detail}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Permission card when mic is not granted and user is in Voice or Hybrid
            AnimatedVisibility(visible = !hasMicPermission && mode != CommunicationMode.TEXT) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SkySurface.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.MicOff, contentDescription = null, tint = palette.primary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (permissionDeniedOnce) stringResource(R.string.mic_permission_denied) else "Enable mic for real-time voice chat.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                            colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                            shape = RoundedCornerShape(12.dp),
                        ) { Text("Allow", color = SkyVoid) }
                    }
                }
            }

            // Central AI Core Orb (full in VOICE, compact in HYBRID, hidden in TEXT)
            if (mode == CommunicationMode.VOICE || mode == CommunicationMode.HYBRID) {
                val orbSize = if (mode == CommunicationMode.VOICE) 250.dp else 132.dp
                Box(
                    modifier = if (mode == CommunicationMode.VOICE) {
                        Modifier.weight(1f).fillMaxWidth()
                    } else {
                        Modifier.fillMaxWidth().padding(vertical = 8.dp)
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(orbSize)
                            .clip(CircleShape)
                            .clickable {
                                if (hasMicPermission) onMicTap() else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                            .testTag("voice_orb_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        SkyDiveVoiceOrb(
                            cursorConfig = cursorConfig,
                            phase = voiceUi.phase,
                            audioLevel = voiceUi.audioLevel,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            // Live Status + Waveform
            if (mode != CommunicationMode.TEXT) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    VoiceWaveformBars(
                        phase = voiceUi.phase,
                        audioLevel = voiceUi.audioLevel,
                        color = if (voiceUi.phase == VoicePhase.ERROR) MaterialTheme.colorScheme.error else palette.primary,
                        modifier = Modifier.width(60.dp).height(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when (voiceUi.phase) {
                            VoicePhase.IDLE -> stringResource(R.string.status_idle)
                            VoicePhase.LISTENING -> if (voiceUi.liveUserText.isNotBlank()) "“${voiceUi.liveUserText}”" else stringResource(R.string.status_listening)
                            VoicePhase.THINKING -> stringResource(R.string.status_thinking)
                            VoicePhase.SPEAKING -> stringResource(R.string.status_speaking)
                            VoicePhase.ERROR -> "Tap to retry"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (voiceUi.phase == VoicePhase.ERROR) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.testTag("voice_status_label"),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Error Banner
            AnimatedVisibility(visible = !voiceUi.errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.9f),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).testTag("voice_error_banner"),
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(voiceUi.errorMessage.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.weight(1f))
                        IconButton(onClick = onClearError) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // Conversation Transcript (scrollable in TEXT and HYBRID; suggestion chips when empty)
            if (mode == CommunicationMode.TEXT || mode == CommunicationMode.HYBRID) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (messages.isEmpty() && voiceUi.streamingReplyText.isBlank()) {
                        CommandHintStrip(
                            accent = palette.primary,
                            onSendText = onSendText,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    } else {
                        LazyColumn(
                            state = chatListState,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(messages, key = { it.id }) { msg ->
                                ChatBubble(msg = msg, accent = palette.primary, onReplay = onReplayVoice)
                            }
                            if (voiceUi.streamingReplyText.isNotBlank() &&
                                (messages.isEmpty() || messages.last().role == MessageRole.USER || messages.last().content != voiceUi.streamingReplyText)
                            ) {
                                item(key = "streaming_live") {
                                    ChatBubble(
                                        msg = ChatMessage(
                                            id = -1,
                                            sessionId = -1,
                                            role = MessageRole.ASSISTANT,
                                            content = voiceUi.streamingReplyText,
                                            providerLabel = activeProvider.label,
                                        ),
                                        accent = palette.primary,
                                        onReplay = onReplayVoice,
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // VOICE mode quick command hints or last reply caption
                if (voiceUi.streamingReplyText.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = SkySurface.copy(alpha = 0.82f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    ) {
                        Row(modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = voiceUi.streamingReplyText,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { onReplayVoice(voiceUi.streamingReplyText) }) {
                                Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = stringResource(R.string.cd_replay_voice), tint = palette.primary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                } else {
                    CommandHintStrip(accent = palette.primary, onSendText = onSendText, modifier = Modifier.padding(bottom = 10.dp))
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Bottom Dock: adapts cleanly for VOICE, TEXT, or HYBRID
            if (mode == CommunicationMode.VOICE) {
                Surface(
                    shape = RoundedCornerShape(36.dp),
                    color = SkySurface.copy(alpha = 0.9f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { onToggleHandsFree(!voiceConfig.handsFreeLoop) }, modifier = Modifier.testTag("hands_free_toggle")) {
                            Icon(
                                Icons.Rounded.AllInclusive,
                                contentDescription = stringResource(R.string.cd_hands_free),
                                tint = if (voiceConfig.handsFreeLoop) palette.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Surface(
                            onClick = {
                                if (hasMicPermission) onMicTap() else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            shape = CircleShape,
                            color = if (voiceUi.phase == VoicePhase.SPEAKING || voiceUi.phase == VoicePhase.THINKING) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                palette.primary
                            },
                            shadowElevation = 8.dp,
                            modifier = Modifier.size(64.dp).testTag("primary_mic_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = when (voiceUi.phase) {
                                        VoicePhase.LISTENING -> Icons.Rounded.GraphicEq
                                        VoicePhase.SPEAKING, VoicePhase.THINKING -> Icons.Rounded.Stop
                                        else -> Icons.Rounded.Mic
                                    },
                                    contentDescription = stringResource(R.string.cd_mic_button),
                                    tint = if (voiceUi.phase == VoicePhase.SPEAKING || voiceUi.phase == VoicePhase.THINKING) MaterialTheme.colorScheme.error else SkyVoid,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }
                        IconButton(onClick = { onToggleAutoSpeak(!voiceConfig.autoSpeakReplies) }, modifier = Modifier.testTag("mute_tts_toggle")) {
                            Icon(
                                if (voiceConfig.autoSpeakReplies) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                                contentDescription = stringResource(R.string.cd_mute_tts),
                                tint = if (voiceConfig.autoSpeakReplies) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            } else {
                // TEXT & HYBRID persistent input bar with independent Mic + Send
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = typedInput,
                        onValueChange = { typedInput = it },
                        placeholder = { Text("Ask or command GPT SKYDIVE…") },
                        maxLines = 3,
                        shape = RoundedCornerShape(22.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SkySurface.copy(alpha = 0.9f),
                            unfocusedContainerColor = SkySurface.copy(alpha = 0.85f),
                            focusedBorderColor = palette.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier.weight(1f).testTag("text_prompt_input"),
                    )

                    if (mode == CommunicationMode.HYBRID) {
                        Surface(
                            onClick = {
                                if (hasMicPermission) onMicTap() else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            shape = CircleShape,
                            color = if (voiceUi.phase == VoicePhase.LISTENING) palette.primary else SkySurfaceVariant,
                            border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.5f)),
                            modifier = Modifier.size(50.dp).testTag("primary_mic_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = when (voiceUi.phase) {
                                        VoicePhase.LISTENING -> Icons.Rounded.GraphicEq
                                        VoicePhase.SPEAKING, VoicePhase.THINKING -> Icons.Rounded.Stop
                                        else -> Icons.Rounded.Mic
                                    },
                                    contentDescription = stringResource(R.string.cd_mic_button),
                                    tint = if (voiceUi.phase == VoicePhase.LISTENING) SkyVoid else palette.primary,
                                )
                            }
                        }
                    }

                    Surface(
                        onClick = {
                            val clean = typedInput.trim()
                            if (clean.isNotEmpty()) {
                                onSendText(clean)
                                typedInput = ""
                            }
                        },
                        shape = CircleShape,
                        color = if (typedInput.isNotBlank()) palette.primary else SkySurfaceVariant,
                        modifier = Modifier.size(50.dp).testTag("send_text_prompt_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.AutoMirrored.Rounded.Send,
                                contentDescription = stringResource(R.string.cd_send_message),
                                tint = if (typedInput.isNotBlank()) SkyVoid else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showProviderSheet) {
        ModalBottomSheet(onDismissRequest = { showProviderSheet = false }, containerColor = SkySurface) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Switch AI Model", style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = { showProviderSheet = false; onOpenKeysTab() }) {
                        Text("Manage Keys", color = palette.primary)
                    }
                }
                providers.forEach { profile ->
                    val isSelected = profile.id == activeProvider.id
                    Surface(
                        onClick = { onSelectProvider(profile.id); showProviderSheet = false },
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) SkySurfaceVariant else Color.Transparent,
                        border = BorderStroke(1.dp, if (isSelected) palette.primary else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = if (isSelected) palette.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(profile.label, style = MaterialTheme.typography.titleMedium)
                                Text("${profile.model} · ${profile.maskedKey}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (isSelected) Icon(Icons.Rounded.CheckCircle, contentDescription = "Active", tint = palette.primary)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(22.dp))
            }
        }
    }
}

@Composable
private fun ChatBubble(
    msg: ChatMessage,
    accent: Color,
    onReplay: (String) -> Unit,
) {
    val isUser = msg.role == MessageRole.USER
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 5.dp,
                bottomEnd = if (isUser) 5.dp else 18.dp,
            ),
            color = if (isUser) accent.copy(alpha = 0.22f) else SkySurface.copy(alpha = 0.9f),
            border = BorderStroke(1.dp, if (isUser) accent.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.widthIn(max = 310.dp),
        ) {
            Row(modifier = Modifier.padding(start = 13.dp, top = 10.dp, bottom = 10.dp, end = if (isUser) 13.dp else 4.dp), verticalAlignment = Alignment.Top) {
                Text(msg.content, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f, fill = false))
                if (!isUser) {
                    IconButton(onClick = { onReplay(msg.content) }) {
                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = stringResource(R.string.cd_replay_voice), tint = accent, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CommandHintStrip(
    accent: Color,
    onSendText: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val quickCommands = remember {
        listOf(
            "Open Google",
            "Draw a rocket",
            "What is 25% of 480",
            "Set alarm for 7 am",
            "Open my gallery",
            "Research Persephone",
            "Remember I like cyan",
        )
    }
    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "Try saying or tapping a command",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(quickCommands) { cmd ->
                AssistChip(
                    onClick = { onSendText(cmd) },
                    label = { Text(cmd, style = MaterialTheme.typography.labelSmall) },
                    colors = AssistChipDefaults.assistChipColors(containerColor = SkySurface.copy(alpha = 0.85f)),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                )
            }
        }
    }
}

@Composable
private fun VoiceWaveformBars(
    phase: VoicePhase,
    audioLevel: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "waveform")
    val tick by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "waveform_tick",
    )

    Canvas(modifier = modifier) {
        val bars = 7
        val gap = 4.dp.toPx()
        val barWidth = (size.width - gap * (bars - 1)) / bars
        val maxH = size.height
        for (i in 0 until bars) {
            val factor = when (phase) {
                VoicePhase.LISTENING -> (0.22f + audioLevel * 0.85f * (0.25f + 0.75f * kotlin.math.abs(sin(tick * 1.4f + i * 0.7f)))).coerceIn(0.18f, 1f)
                VoicePhase.SPEAKING -> (0.28f + 0.72f * kotlin.math.abs(sin(tick * 1.7f + i * 0.85f))).coerceIn(0.22f, 1f)
                VoicePhase.THINKING -> (0.24f + 0.42f * kotlin.math.abs(sin(tick + i * 0.5f))).coerceIn(0.2f, 0.7f)
                else -> 0.20f
            }
            val barH = maxH * factor
            drawRoundRect(
                color = color.copy(alpha = 0.45f + factor * 0.55f),
                topLeft = Offset(i * (barWidth + gap), (maxH - barH) / 2f),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}
