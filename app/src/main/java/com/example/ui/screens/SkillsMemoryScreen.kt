package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.actions.SkyDiveAccessibilityService
import com.example.data.CursorConfig
import com.example.data.UserMemoryItem
import com.example.skills.SkillRegistry
import com.example.ui.theme.SkySuccess
import com.example.ui.theme.SkySurface
import com.example.ui.theme.SkySurfaceVariant
import com.example.ui.theme.SkyVoid
import com.example.ui.theme.findCursorPalette

@Composable
fun SkillsMemoryScreen(
    enabledSkillIds: Set<String>,
    memories: List<UserMemoryItem>,
    cursorConfig: CursorConfig,
    onToggleSkill: (skillId: String, enabled: Boolean) -> Unit,
    onAddMemory: (String) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onClearAllMemories: () -> Unit,
    onClearAllChats: () -> Unit,
    onTryCommand: (String) -> Unit,
    onOpenFilePicker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val palette = remember(cursorConfig.paletteId) { findCursorPalette(cursorConfig.paletteId) }
    var newMemoryText by remember { mutableStateOf("") }
    var accessibilityOn by remember {
        mutableStateOf(SkyDiveAccessibilityService.isEnabledInSettings(context))
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                accessibilityOn = SkyDiveAccessibilityService.isEnabledInSettings(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(modifier = Modifier.widthIn(max = 600.dp)) {
            Text("Skills & Memory", style = MaterialTheme.typography.headlineLarge)
            Text(
                text = "Modular capabilities, permissions, and persistent facts GPT SKYDIVE remembers.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Quick Permission & System Status Card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = SkySurface,
                border = BorderStroke(1.dp, if (accessibilityOn) SkySuccess.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.AccessibilityNew,
                            contentDescription = null,
                            tint = if (accessibilityOn) SkySuccess else palette.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Android Accessibility Service", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (accessibilityOn) "Enabled · Ready for optional drawing gesture replay" else "Off · Optional for external drawing apps",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (accessibilityOn) SkySuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                context.startActivity(
                                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(if (accessibilityOn) "Manage" else "Enable Service")
                        }
                        OutlinedButton(
                            onClick = onOpenFilePicker,
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Browse Files")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Persistent Memory Manager
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Psychology, contentDescription = null, tint = palette.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Saved Memory (${memories.size})", style = MaterialTheme.typography.titleLarge)
                }
                if (memories.isNotEmpty()) {
                    TextButton(onClick = onClearAllMemories) {
                        Text("Clear All", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            Text(
                text = "Separate from temporary chat history. Always kept in mind when answering you.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = newMemoryText,
                    onValueChange = { newMemoryText = it },
                    placeholder = { Text("e.g. I prefer short spoken answers") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier.weight(1f).testTag("memory_input"),
                )
                Button(
                    onClick = {
                        val trimmed = newMemoryText.trim()
                        if (trimmed.isNotEmpty()) {
                            onAddMemory(trimmed)
                            newMemoryText = ""
                        }
                    },
                    enabled = newMemoryText.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(52.dp).testTag("add_memory_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Save memory", tint = SkyVoid)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            if (memories.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SkySurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "No saved memories yet. Say \"Remember that…\" or add one above.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            } else {
                memories.forEach { mem ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = SkySurface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = mem.content,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { onDeleteMemory(mem.id) }) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete memory",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Modular Skills Dashboard
            Text("Modular Skills (${enabledSkillIds.size}/${SkillRegistry.allSkills.size})", style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(10.dp))

            SkillRegistry.allSkills.forEach { skill ->
                val enabled = skill.id in enabledSkillIds
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (enabled) SkySurfaceVariant else SkySurface,
                    border = BorderStroke(1.dp, if (enabled) palette.primary.copy(alpha = 0.42f) else MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .testTag("skill_card_${skill.id}"),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = if (enabled) palette.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(skill.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = skill.category.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.primary.copy(alpha = 0.85f),
                                )
                            }
                            Switch(
                                checked = enabled,
                                onCheckedChange = { onToggleSkill(skill.id, it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = SkyVoid,
                                    checkedTrackColor = palette.primary,
                                ),
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(skill.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(skill.permissionNote, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f))
                        if (enabled && skill.examples.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                skill.examples.take(2).forEach { example ->
                                    Surface(
                                        onClick = { onTryCommand(example) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = SkyVoid.copy(alpha = 0.55f),
                                        border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.3f)),
                                    ) {
                                        Text(
                                            text = "“$example”",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onClearAllChats,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Clear All Conversation History", color = MaterialTheme.colorScheme.error)
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
