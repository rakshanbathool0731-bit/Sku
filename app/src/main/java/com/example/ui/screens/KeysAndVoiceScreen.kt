package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.util.Locale
import com.example.R
import com.example.data.AiProviderProfile
import com.example.data.AiProviderType
import com.example.data.CursorConfig
import com.example.data.PersonaPreset
import com.example.data.PersonaPresets
import com.example.data.SupportedLanguages
import com.example.data.TtsVoiceOption
import com.example.data.VoiceConfig
import com.example.ui.theme.SkySuccess
import com.example.ui.theme.SkySurface
import com.example.ui.theme.SkySurfaceVariant
import com.example.ui.theme.SkyVoid
import com.example.ui.theme.findCursorPalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeysAndVoiceScreen(
    providers: List<AiProviderProfile>,
    activeProviderId: String,
    testingProviderId: String?,
    cursorConfig: CursorConfig,
    voiceConfig: VoiceConfig,
    availableVoices: List<TtsVoiceOption>,
    onSelectProvider: (String) -> Unit,
    onSaveProvider: (
        existingId: String?,
        label: String,
        type: AiProviderType,
        baseUrl: String,
        model: String,
        apiKey: String,
        onDone: (Result<AiProviderProfile>) -> Unit,
    ) -> Unit,
    onDeleteProvider: (String) -> Unit,
    onClearAllCredentials: () -> Unit,
    onTestProvider: (AiProviderProfile) -> Unit,
    onSelectPersona: (PersonaPreset) -> Unit,
    onUpdatePrompt: (String) -> Unit,
    onSetTemperature: (Float) -> Unit,
    onSetMaxTokens: (Int) -> Unit,
    onSetLanguageTag: (String) -> Unit,
    onSetSpeechRate: (Float) -> Unit,
    onSetVoicePitch: (Float) -> Unit,
    onSelectTtsVoice: (String) -> Unit,
    onTestVoice: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = remember(cursorConfig.paletteId) { findCursorPalette(cursorConfig.paletteId) }

    var showEditorSheet by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<AiProviderProfile?>(null) }
    var deleteCandidate by remember { mutableStateOf<AiProviderProfile?>(null) }

    val bannerPreview = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_studio_banner)
    } else {
        null
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(modifier = Modifier.widthIn(max = 600.dp)) {
            // Hero Studio Banner
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = SkySurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 7.2f),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AsyncImage(
                        model = R.drawable.img_studio_banner,
                        contentDescription = "AI Provider Studio",
                        placeholder = bannerPreview,
                        error = bannerPreview,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(SkyVoid.copy(alpha = 0.94f), SkyVoid.copy(alpha = 0.35f))
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                    ) {
                        Text(
                            text = "Any AI. Your Key.",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = palette.primary,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Encrypted locally with Android Keystore",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.primary,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Section header + Add Key button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("AI Providers", style = MaterialTheme.typography.titleLarge)
                Button(
                    onClick = {
                        editingProfile = null
                        showEditorSheet = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("add_api_key_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = SkyVoid,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Key", color = SkyVoid, style = MaterialTheme.typography.labelLarge)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Provider Cards
            providers.forEach { profile ->
                val isActive = profile.id == activeProviderId
                val isTesting = testingProviderId == profile.id

                Surface(
                    onClick = { onSelectProvider(profile.id) },
                    shape = RoundedCornerShape(22.dp),
                    color = if (isActive) SkySurfaceVariant else SkySurface,
                    border = BorderStroke(
                        width = if (isActive) 1.5.dp else 1.dp,
                        color = if (isActive) palette.primary else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .testTag("provider_card_${profile.id}"),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isActive) palette.primary.copy(alpha = 0.2f) else SkyVoid.copy(alpha = 0.55f),
                                modifier = Modifier.size(40.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (profile.isBuiltIn) Icons.Rounded.AutoAwesome else Icons.Rounded.Key,
                                        contentDescription = null,
                                        tint = if (isActive) palette.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = profile.label,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (isActive) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "ACTIVE",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SkyVoid,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(palette.primary)
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = "${profile.model} · ${profile.maskedKey}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (isActive) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Active provider",
                                    tint = palette.primary,
                                )
                            }
                        }

                        if (!profile.lastTestStatus.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (profile.lastTestSuccess == true) {
                                        Icons.Rounded.CheckCircle
                                    } else {
                                        Icons.Rounded.ErrorOutline
                                    },
                                    contentDescription = null,
                                    tint = if (profile.lastTestSuccess == true) SkySuccess else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = profile.lastTestStatus,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (profile.lastTestSuccess == true) SkySuccess else MaterialTheme.colorScheme.error,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedButton(
                                onClick = { onTestProvider(profile) },
                                enabled = !isTesting,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.testTag("test_provider_${profile.id}"),
                            ) {
                                if (isTesting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(15.dp),
                                        strokeWidth = 2.dp,
                                        color = palette.primary,
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.NetworkCheck,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isTesting) "Testing…" else "Test", style = MaterialTheme.typography.labelLarge)
                            }
                            if (!profile.isBuiltIn) {
                                Spacer(modifier = Modifier.weight(1f))
                                IconButton(
                                    onClick = {
                                        editingProfile = profile
                                        showEditorSheet = true
                                    },
                                    modifier = Modifier.testTag("edit_provider_${profile.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = stringResource(R.string.cd_edit_item),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { deleteCandidate = profile },
                                    modifier = Modifier.testTag("delete_provider_${profile.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(R.string.cd_delete_item),
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Voice & Persona Studio Section
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Voice & Persona", style = MaterialTheme.typography.titleLarge)
                TextButton(
                    onClick = onTestVoice,
                    modifier = Modifier.testTag("test_voice_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = null,
                        tint = palette.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Hear Voice", color = palette.primary)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PersonaPresets, key = { it.id }) { preset ->
                    val selected = voiceConfig.personaId == preset.id
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectPersona(preset) },
                        label = { Text(preset.name) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = palette.primary.copy(alpha = 0.2f),
                            selectedLabelColor = palette.primary,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            selectedBorderColor = palette.primary,
                            borderColor = MaterialTheme.colorScheme.outlineVariant,
                        ),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = SkySurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    var promptDraft by remember { mutableStateOf(voiceConfig.customSystemPrompt) }
                    LaunchedEffect(voiceConfig.personaId) {
                        if (voiceConfig.personaId != "custom") {
                            promptDraft = voiceConfig.customSystemPrompt
                        }
                    }
                    OutlinedTextField(
                        value = promptDraft,
                        onValueChange = {
                            promptDraft = it
                            onUpdatePrompt(it)
                        },
                        label = { Text("System Prompt / Personality") },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Speech Rate", style = MaterialTheme.typography.titleSmall)
                        Text(
                            String.format(Locale.US, "%.2fx", voiceConfig.speechRate),
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.primary,
                        )
                    }
                    Slider(
                        value = voiceConfig.speechRate,
                        onValueChange = onSetSpeechRate,
                        valueRange = 0.65f..1.65f,
                        colors = SliderDefaults.colors(thumbColor = palette.primary, activeTrackColor = palette.primary),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Voice Pitch", style = MaterialTheme.typography.titleSmall)
                        Text(
                            String.format(Locale.US, "%.2fx", voiceConfig.pitch),
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.primary,
                        )
                    }
                    Slider(
                        value = voiceConfig.pitch,
                        onValueChange = onSetVoicePitch,
                        valueRange = 0.65f..1.55f,
                        colors = SliderDefaults.colors(thumbColor = palette.primary, activeTrackColor = palette.primary),
                    )

                    if (availableVoices.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Device Voice", style = MaterialTheme.typography.titleSmall)
                        Spacer(modifier = Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(availableVoices.take(10), key = { it.name }) { voice ->
                                val selected = voiceConfig.voiceName == voice.name
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectTtsVoice(voice.name) },
                                    label = { Text(voice.displayLabel, maxLines = 1) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = palette.primary.copy(alpha = 0.2f),
                                        selectedLabelColor = palette.primary,
                                    ),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text("Voice Language", style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(SupportedLanguages, key = { it.tag.ifEmpty { "auto" } }) { lang ->
                            val selected = voiceConfig.languageTag == lang.tag
                            FilterChip(
                                selected = selected,
                                onClick = { onSetLanguageTag(lang.tag) },
                                label = { Text(lang.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = palette.primary.copy(alpha = 0.2f),
                                    selectedLabelColor = palette.primary,
                                ),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("AI Temperature", style = MaterialTheme.typography.titleSmall)
                        Text(
                            String.format(Locale.US, "%.2f", voiceConfig.temperature),
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.primary,
                        )
                    }
                    Slider(
                        value = voiceConfig.temperature,
                        onValueChange = onSetTemperature,
                        valueRange = 0f..1.5f,
                        colors = SliderDefaults.colors(thumbColor = palette.primary, activeTrackColor = palette.primary),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Max Output Tokens", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${voiceConfig.maxOutputTokens}",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.primary,
                        )
                    }
                    Slider(
                        value = voiceConfig.maxOutputTokens.toFloat(),
                        onValueChange = { onSetMaxTokens((it / 64f).toInt().coerceAtLeast(4) * 64) },
                        valueRange = 256f..4096f,
                        colors = SliderDefaults.colors(thumbColor = palette.primary, activeTrackColor = palette.primary),
                    )
                }
            }

            if (providers.any { !it.isBuiltIn }) {
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedButton(
                    onClick = onClearAllCredentials,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("clear_all_credentials_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Clear All Stored API Keys", color = MaterialTheme.colorScheme.error)
                }
            }

            Spacer(modifier = Modifier.height(28.dp))
        }
    }

    if (showEditorSheet) {
        ProviderEditorSheet(
            initial = editingProfile,
            accent = palette.primary,
            onDismiss = { showEditorSheet = false },
            onSave = { id, label, type, baseUrl, model, apiKey, onError ->
                onSaveProvider(id, label, type, baseUrl, model, apiKey) { res ->
                    if (res.isSuccess) {
                        showEditorSheet = false
                    } else {
                        onError(res.exceptionOrNull()?.localizedMessage ?: "Could not save provider.")
                    }
                }
            },
        )
    }

    val pendingDelete = deleteCandidate
    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            containerColor = SkySurface,
            title = { Text("Remove ${pendingDelete.label}?") },
            text = { Text("The encrypted API key will be permanently removed from this device.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteProvider(pendingDelete.id)
                        deleteCandidate = null
                    }
                ) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProviderEditorSheet(
    initial: AiProviderProfile?,
    accent: Color,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        label: String,
        type: AiProviderType,
        baseUrl: String,
        model: String,
        apiKey: String,
        onError: (String) -> Unit,
    ) -> Unit,
) {
    val editableTypes = remember { AiProviderType.entries.filter { it.requiresKey } }
    var selectedType by remember { mutableStateOf(initial?.type ?: AiProviderType.OPENAI) }
    var label by remember { mutableStateOf(initial?.label ?: AiProviderType.OPENAI.displayName) }
    var baseUrl by remember { mutableStateOf(initial?.baseUrl ?: AiProviderType.OPENAI.defaultBaseUrl) }
    var model by remember { mutableStateOf(initial?.model ?: AiProviderType.OPENAI.defaultModel) }
    var apiKey by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SkySurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
        ) {
            Text(
                text = if (initial == null) "Connect Any AI Provider" else "Edit ${initial.label}",
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = "Your key stays encrypted locally in Android Keystore.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text("Provider Preset", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(editableTypes, key = { it.name }) { type ->
                    val selected = selectedType == type
                    FilterChip(
                        selected = selected,
                        onClick = {
                            selectedType = type
                            if (initial == null) {
                                label = type.displayName
                                baseUrl = type.defaultBaseUrl
                                model = type.defaultModel
                            } else {
                                baseUrl = type.defaultBaseUrl
                                model = type.defaultModel
                            }
                            formError = null
                        },
                        label = { Text(type.displayName) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.2f),
                            selectedLabelColor = accent,
                        ),
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text("Display Name") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("provider_label_input"),
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = apiKey,
                onValueChange = {
                    apiKey = it
                    formError = null
                },
                label = {
                    Text(if (initial?.hasApiKey == true) "New API Key (leave blank to keep)" else "API Key")
                },
                placeholder = { Text("Paste key (sk-…, AIza…, gsk_…)") },
                singleLine = true,
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showKey = !showKey }) {
                        Icon(
                            imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = stringResource(R.string.cd_toggle_secret),
                        )
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("provider_apikey_input"),
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = model,
                onValueChange = { model = it },
                label = { Text("Model ID") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("provider_model_input"),
            )

            if (selectedType.suggestedModels.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(selectedType.suggestedModels) { suggestion ->
                        FilterChip(
                            selected = model == suggestion,
                            onClick = { model = suggestion },
                            label = { Text(suggestion, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = baseUrl,
                onValueChange = {
                    baseUrl = it
                    formError = null
                },
                label = { Text("HTTPS Base URL") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("provider_baseurl_input"),
            )

            if (!formError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = formError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    onSave(initial?.id, label, selectedType, baseUrl, model, apiKey) { err ->
                        formError = err
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_provider_button"),
            ) {
                Text("Save & Activate", color = SkyVoid, style = MaterialTheme.typography.labelLarge)
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
