package com.example.ui

import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.ui.screens.AiDrawScreen
import com.example.ui.screens.ChatsHistoryScreen
import com.example.ui.screens.CursorStudioScreen
import com.example.ui.screens.KeysAndVoiceScreen
import com.example.ui.screens.SkillsMemoryScreen
import com.example.ui.screens.SkyVoiceScreen
import com.example.ui.theme.SkyNight
import com.example.ui.theme.SkySurface
import com.example.ui.theme.SkyVoid
import com.example.ui.theme.findCursorPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SkyDiveTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    SKY("route_sky", R.string.nav_sky, Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq),
    DRAW("route_draw", R.string.nav_draw, Icons.Rounded.Brush, Icons.Outlined.Brush),
    SKILLS("route_skills", R.string.nav_skills, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
    CURSOR("route_cursor", R.string.nav_cursor, Icons.Rounded.TouchApp, Icons.Outlined.TouchApp),
    KEYS("route_keys", R.string.nav_keys, Icons.Rounded.Key, Icons.Outlined.Key),
}

@Composable
fun SkyDiveApp(
    viewModel: SkyDiveViewModel = viewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val voiceUi by viewModel.voiceUi.collectAsStateWithLifecycle()
    val activeMessages by viewModel.activeSessionMessages.collectAsStateWithLifecycle()
    val drawingState by viewModel.drawingState.collectAsStateWithLifecycle()
    val pendingNav by viewModel.pendingTabNavigation.collectAsStateWithLifecycle()
    val pendingConfirmation by viewModel.pendingConfirmation.collectAsStateWithLifecycle()
    val triggerFilePicker by viewModel.triggerFilePicker.collectAsStateWithLifecycle()
    val pendingDocDraft by viewModel.pendingDocumentDraft.collectAsStateWithLifecycle()
    val cursorConfig by viewModel.cursorConfig.collectAsStateWithLifecycle()
    val voiceConfig by viewModel.voiceConfig.collectAsStateWithLifecycle()
    val enabledSkillIds by viewModel.enabledSkillIds.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val activeProvider by viewModel.activeProvider.collectAsStateWithLifecycle()
    val activeProviderId by viewModel.activeProviderId.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val historyMessages by viewModel.historyDetailMessages.collectAsStateWithLifecycle()
    val availableVoices by viewModel.availableVoices.collectAsStateWithLifecycle()

    val palette = remember(cursorConfig.paletteId) { findCursorPalette(cursorConfig.paletteId) }
    var currentTab by rememberSaveable { mutableStateOf(SkyDiveTab.SKY) }
    var showHistoryOverlay by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Android SAF OpenDocument launcher (zero broad storage permissions)
    val openFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) {
            viewModel.onFilePicked(null)
            return@rememberLauncherForActivityResult
        }
        val displayName = try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else uri.lastPathSegment
            }
        } catch (_: Exception) {
            uri.lastPathSegment
        }
        viewModel.onFilePicked(displayName)
    }

    // Android SAF CreateDocument launcher for AI-written documents
    var draftBodyToWrite by remember { mutableStateOf<Pair<String, String>?>(null) }
    val createDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val pending = draftBodyToWrite
        draftBodyToWrite = null
        if (uri == null || pending == null) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(pending.second.toByteArray(Charsets.UTF_8))
                    } != null
                } catch (_: Exception) {
                    false
                }
            }
            viewModel.onDocumentSaved(saved, pending.first)
        }
    }

    LaunchedEffect(triggerFilePicker) {
        if (triggerFilePicker) {
            viewModel.consumeFilePicker()
            openFileLauncher.launch(arrayOf("*/*"))
        }
    }

    LaunchedEffect(pendingDocDraft) {
        val draft = pendingDocDraft ?: return@LaunchedEffect
        draftBodyToWrite = draft
        viewModel.consumeDocumentDraft()
        createDocLauncher.launch(draft.first)
    }

    LaunchedEffect(pendingNav) {
        val target = pendingNav ?: return@LaunchedEffect
        if (target.equals("CHATS", ignoreCase = true) || target.equals("HISTORY", ignoreCase = true)) {
            showHistoryOverlay = true
        } else {
            SkyDiveTab.entries.firstOrNull { it.name.equals(target, ignoreCase = true) }?.let {
                showHistoryOverlay = false
                currentTab = it
            }
        }
        viewModel.consumeTabNavigation()
    }

    LaunchedEffect(voiceUi.statusToast) {
        val toast = voiceUi.statusToast
        if (!toast.isNullOrBlank()) {
            snackbarHostState.showSnackbar(toast)
            viewModel.consumeToast()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            containerColor = SkyVoid,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail && !showHistoryOverlay) {
                    NavigationBar(
                        containerColor = SkyNight.copy(alpha = 0.96f),
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        SkyDiveTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes), maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = palette.primary,
                                    selectedTextColor = palette.primary,
                                    indicatorColor = palette.primary.copy(alpha = 0.16f),
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = innerPadding.calculateBottomPadding())
                    .statusBarsPadding(),
            ) {
                if (useRail && !showHistoryOverlay) {
                    NavigationRail(
                        containerColor = SkyNight,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        Spacer(modifier = Modifier.weight(1f))
                        SkyDiveTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = palette.primary,
                                    selectedTextColor = palette.primary,
                                    indicatorColor = palette.primary.copy(alpha = 0.16f),
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    if (showHistoryOverlay) {
                        BackHandler {
                            viewModel.openHistoryDetail(null)
                            showHistoryOverlay = false
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(WindowInsets.navigationBars),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(
                                    onClick = {
                                        viewModel.openHistoryDetail(null)
                                        showHistoryOverlay = false
                                    },
                                    modifier = Modifier.testTag("history_close_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = stringResource(R.string.cd_back),
                                    )
                                }
                                Text(
                                    text = "Back to Assistant",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.primary,
                                )
                            }
                            ChatsHistoryScreen(
                                sessions = sessions,
                                selectedMessages = historyMessages,
                                cursorConfig = cursorConfig,
                                onOpenSession = viewModel::openHistoryDetail,
                                onResumeInVoice = { sessionId ->
                                    viewModel.resumeSession(sessionId)
                                    showHistoryOverlay = false
                                    currentTab = SkyDiveTab.SKY
                                },
                                onStartNewChat = {
                                    viewModel.startNewSession()
                                    showHistoryOverlay = false
                                    currentTab = SkyDiveTab.SKY
                                },
                                onDeleteSession = viewModel::deleteSession,
                                onSpeakText = viewModel::speakMessageAloud,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    } else {
                        when (currentTab) {
                            SkyDiveTab.SKY -> SkyVoiceScreen(
                                voiceUi = voiceUi,
                                messages = activeMessages,
                                cursorConfig = cursorConfig,
                                voiceConfig = voiceConfig,
                                activeProvider = activeProvider,
                                providers = providers,
                                onMicTap = viewModel::onMicPrimaryTapped,
                                onSendText = { viewModel.sendUserMessage(it, triggeredByVoice = false) },
                                onSetCommMode = viewModel::setCommunicationMode,
                                onToggleHandsFree = viewModel::setHandsFreeLoop,
                                onToggleAutoSpeak = viewModel::setAutoSpeakReplies,
                                onNewChat = viewModel::startNewSession,
                                onSelectProvider = viewModel::selectActiveProvider,
                                onOpenKeysTab = { currentTab = SkyDiveTab.KEYS },
                                onOpenHistory = { showHistoryOverlay = true },
                                onReplayVoice = viewModel::speakMessageAloud,
                                onClearError = viewModel::clearError,
                            )

                            SkyDiveTab.DRAW -> AiDrawScreen(
                                drawingState = drawingState,
                                cursorConfig = cursorConfig,
                                voicePhase = voiceUi.phase,
                                onDrawPrompt = viewModel::generateAndAnimateDrawing,
                                onAddUserStroke = viewModel::addUserStroke,
                                onUndo = viewModel::undoDrawingStroke,
                                onRedo = viewModel::redoDrawingStroke,
                                onClear = viewModel::clearDrawing,
                                onShare = viewModel::shareCurrentDrawing,
                                onAddLayer = viewModel::addDrawingLayer,
                                onSelectLayer = viewModel::selectDrawingLayer,
                                onToggleLayerVisibility = viewModel::toggleDrawingLayerVisibility,
                                onRequestExternalAutomation = viewModel::requestExternalDrawAutomation,
                                onMicTap = viewModel::onMicPrimaryTapped,
                            )

                            SkyDiveTab.SKILLS -> SkillsMemoryScreen(
                                enabledSkillIds = enabledSkillIds,
                                memories = memories,
                                cursorConfig = cursorConfig,
                                onToggleSkill = viewModel::toggleSkill,
                                onAddMemory = viewModel::addMemory,
                                onDeleteMemory = viewModel::deleteMemory,
                                onClearAllMemories = viewModel::requestClearAllMemories,
                                onClearAllChats = viewModel::requestClearAllChats,
                                onTryCommand = { cmd ->
                                    currentTab = SkyDiveTab.SKY
                                    viewModel.sendUserMessage(cmd, triggeredByVoice = false)
                                },
                                onOpenFilePicker = { openFileLauncher.launch(arrayOf("*/*")) },
                            )

                            SkyDiveTab.CURSOR -> CursorStudioScreen(
                                cursorConfig = cursorConfig,
                                onSetStyle = viewModel::setCursorStyle,
                                onSetPalette = viewModel::setCursorPalette,
                                onSetSize = viewModel::setCursorSize,
                                onSetGlow = viewModel::setCursorGlow,
                                onSetSpeed = viewModel::setCursorSpeed,
                                onSetTrails = viewModel::setCursorTrails,
                                onSetGlobalOverlay = viewModel::setCursorGlobalOverlay,
                            )

                            SkyDiveTab.KEYS -> KeysAndVoiceScreen(
                                providers = providers,
                                activeProviderId = activeProviderId,
                                testingProviderId = voiceUi.testingProviderId,
                                cursorConfig = cursorConfig,
                                voiceConfig = voiceConfig,
                                availableVoices = availableVoices,
                                onSelectProvider = viewModel::selectActiveProvider,
                                onSaveProvider = { id, label, type, baseUrl, model, apiKey, onDone ->
                                    viewModel.saveProvider(
                                        existingId = id,
                                        label = label,
                                        type = type,
                                        baseUrl = baseUrl,
                                        model = model,
                                        apiKey = apiKey,
                                        activateImmediately = true,
                                        onResult = onDone,
                                    )
                                },
                                onDeleteProvider = viewModel::deleteProvider,
                                onClearAllCredentials = viewModel::requestClearAllCredentials,
                                onTestProvider = { viewModel.testProviderConnection(it) },
                                onSelectPersona = viewModel::selectPersona,
                                onUpdatePrompt = viewModel::updateCustomSystemPrompt,
                                onSetTemperature = viewModel::setTemperature,
                                onSetMaxTokens = viewModel::setMaxTokens,
                                onSetLanguageTag = viewModel::setLanguageTag,
                                onSetSpeechRate = viewModel::setSpeechRate,
                                onSetVoicePitch = viewModel::setVoicePitch,
                                onSelectTtsVoice = viewModel::setTtsVoice,
                                onTestVoice = viewModel::testVoice,
                            )
                        }
                    }
                }
            }
        }
    }

    val confirm = pendingConfirmation
    if (confirm != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissConfirmation,
            containerColor = SkySurface,
            title = { Text(confirm.title) },
            text = { Text(confirm.description) },
            confirmButton = {
                TextButton(
                    onClick = confirm.onConfirm,
                    modifier = Modifier.testTag("confirm_action_button"),
                ) {
                    Text(confirm.confirmLabel, color = palette.primary)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::dismissConfirmation,
                    modifier = Modifier.testTag("cancel_action_button"),
                ) {
                    Text("Cancel")
                }
            },
        )
    }
}
