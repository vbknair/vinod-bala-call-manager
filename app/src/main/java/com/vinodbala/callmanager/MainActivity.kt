package com.vinodbala.callmanager

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Voicemail
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vinodbala.callmanager.service.CallManagerInCallService
import com.vinodbala.callmanager.ui.CallManagerViewModel
import com.vinodbala.callmanager.ui.screens.BlacklistScreen
import com.vinodbala.callmanager.ui.screens.DashboardScreen
import com.vinodbala.callmanager.ui.screens.DialerScreen
import com.vinodbala.callmanager.ui.screens.MasterControlTopBar
import com.vinodbala.callmanager.ui.screens.OneUiArchitectureGuideDialog
import com.vinodbala.callmanager.ui.screens.ProfilesScreen
import com.vinodbala.callmanager.ui.screens.VoiceNotesScreen
import com.vinodbala.callmanager.ui.screens.VoicemailInboxScreen
import com.vinodbala.callmanager.ui.theme.VinodBalaCallManagerTheme
import com.vinodbala.callmanager.util.PermissionAndRoleHelper

private enum class AppTab(
    val label: String,
    val icon: ImageVector
) {
    DASHBOARD("Home", Icons.Default.Dashboard),
    DIALER("Dialer", Icons.Default.Dialpad),
    PROFILES("Profiles", Icons.Default.Schedule),
    BLACKLIST("Blacklist", Icons.Default.Block),
    VOICE_NOTES("Notes", Icons.Default.Mic),
    VOICEMAIL("Inbox", Icons.Default.Voicemail)
}

class MainActivity : ComponentActivity() {

    private val viewModel: CallManagerViewModel by viewModels()
    private var openDialerSignal = mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingIntent(intent)
        enableEdgeToEdge()
        setContent {
            VinodBalaCallManagerTheme {
                CallManagerRoot(
                    viewModel = viewModel,
                    openDialerSignal = openDialerSignal.value
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action
        if (action == Intent.ACTION_DIAL || action == Intent.ACTION_CALL_BUTTON) {
            val number = intent.data?.schemeSpecificPart.orEmpty()
            if (number.isNotBlank()) {
                viewModel.setDialerNumber(number)
            }
            openDialerSignal.value += 1
        }
    }
}

@Composable
private fun CallManagerRoot(
    viewModel: CallManagerViewModel,
    openDialerSignal: Int
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    var currentTab by remember { mutableStateOf(AppTab.DASHBOARD) }
    var showGuideDialog by remember { mutableStateOf(false) }

    LaunchedEffect(openDialerSignal) {
        if (openDialerSignal > 0) {
            currentTab = AppTab.DIALER
        }
    }

    val roleOrSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshCapabilitiesAndContacts()
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshCapabilitiesAndContacts()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshCapabilitiesAndContacts()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(uiState.statusBannerMessage) {
        val msg = uiState.statusBannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    Scaffold(
        topBar = {
            MasterControlTopBar(
                masterEnabled = uiState.prefs.masterEnabled,
                onToggleMaster = viewModel::setMasterEnabled
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            NavigationBar {
                AppTab.entries.forEach { tab ->
                    val badgeCount = if (tab == AppTab.VOICEMAIL) {
                        uiState.voicemails.count { !it.isRead }
                    } else {
                        0
                    }
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                        icon = {
                            if (badgeCount > 0) {
                                BadgedBox(
                                    badge = { Badge { Text("$badgeCount") } }
                                ) {
                                    Icon(tab.icon, contentDescription = tab.label)
                                }
                            } else {
                                Icon(tab.icon, contentDescription = tab.label)
                            }
                        },
                        label = {
                            Text(
                                text = tab.label,
                                fontSize = 10.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (uiState.activeCallBanner.hasActiveCall) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            context.startActivity(
                                Intent(context, InCallActivity::class.java).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                                }
                            )
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = uiState.activeCallBanner.callerLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${uiState.activeCallBanner.statusText} (Tap for Call Screen)",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (uiState.activeCallBanner.isIncomingRinging && !uiState.activeCallBanner.isScreeningVoicemail) {
                            Button(
                                onClick = { CallManagerInCallService.answerActiveCallIfRinging() }
                            ) {
                                Text("Answer")
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Button(
                            onClick = { CallManagerInCallService.disconnectActiveCall() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Text("End")
                        }
                    }
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                when (currentTab) {
                    AppTab.DASHBOARD -> DashboardScreen(
                        uiState = uiState,
                        onEnableAutoSchedule = viewModel::enableAutoSchedule,
                        onSelectManualProfile = viewModel::selectProfileManually,
                        onRequestScreeningRole = {
                            PermissionAndRoleHelper.createCallScreeningRoleIntent(context)
                                ?.let { roleOrSettingsLauncher.launch(it) }
                        },
                        onRequestDialerRole = {
                            PermissionAndRoleHelper.createDefaultDialerRoleIntent(context)
                                ?.let { roleOrSettingsLauncher.launch(it) }
                        },
                        onOpenDefaultAppsSettings = {
                            roleOrSettingsLauncher.launch(
                                PermissionAndRoleHelper.createDefaultAppsSettingsIntent()
                            )
                        },
                        onRequestRuntimePermissions = {
                            permissionsLauncher.launch(PermissionAndRoleHelper.requiredRuntimePermissions())
                        },
                        onRequestExactAlarm = {
                            PermissionAndRoleHelper.createExactAlarmSettingsIntent(context)
                                ?.let { roleOrSettingsLauncher.launch(it) }
                        },
                        onRequestBatteryUnrestricted = {
                            roleOrSettingsLauncher.launch(
                                PermissionAndRoleHelper.createBatteryOptimizationIntent(context)
                            )
                        },
                        onOpenArchitectureGuide = { showGuideDialog = true },
                        onOpenVoicemailInbox = { currentTab = AppTab.VOICEMAIL },
                        onSimulateCall = viewModel::simulateIncomingCall,
                        onClearLogs = viewModel::clearLogs
                    )

                    AppTab.DIALER -> DialerScreen(
                        uiState = uiState,
                        onNumberChange = viewModel::setDialerNumber,
                        onAppendChar = viewModel::appendDialerChar,
                        onBackspace = viewModel::backspaceDialerChar,
                        onPlaceCall = viewModel::placeOutgoingCall,
                        onRequestDialerRole = {
                            PermissionAndRoleHelper.createDefaultDialerRoleIntent(context)
                                ?.let { roleOrSettingsLauncher.launch(it) }
                        },
                        onOpenDefaultAppsSettings = {
                            roleOrSettingsLauncher.launch(
                                PermissionAndRoleHelper.createDefaultAppsSettingsIntent()
                            )
                        }
                    )

                    AppTab.PROFILES -> ProfilesScreen(
                        uiState = uiState,
                        onUpdateProfile = viewModel::updateProfileConfig
                    )

                    AppTab.BLACKLIST -> BlacklistScreen(
                        uiState = uiState,
                        onRefreshContacts = viewModel::refreshCapabilitiesAndContacts,
                        onAddSystemGroup = viewModel::addSystemGroupToBlacklist,
                        onAddIndividualContact = viewModel::addIndividualContactToBlacklist,
                        onCreateCustomGroup = viewModel::createCustomFallbackGroup,
                        onResyncSystemGroup = viewModel::resyncSystemGroupMembers,
                        onUpdateRuleVoiceNote = viewModel::updateRuleVoiceNote,
                        onUpdateRuleSchedule = viewModel::updateRuleSchedule,
                        onToggleRuleEnabled = viewModel::toggleRuleEnabled,
                        onDeleteRule = viewModel::deleteRule
                    )

                    AppTab.VOICE_NOTES -> VoiceNotesScreen(
                        uiState = uiState,
                        onStartRecord = viewModel::startRecordingVoiceNote,
                        onStopRecord = viewModel::stopRecordingVoiceNote,
                        onTogglePlay = viewModel::togglePlayAudio,
                        onRename = viewModel::renameVoiceNote,
                        onClearAudio = viewModel::clearVoiceNoteAudio,
                        onAddSlot = viewModel::addNewVoiceNoteSlot,
                        onToggleSpeakerAssist = viewModel::setSpeakerAssistForVoiceNotes
                    )

                    AppTab.VOICEMAIL -> VoicemailInboxScreen(
                        uiState = uiState,
                        onTogglePlay = { vm ->
                            viewModel.markVoicemailRead(vm)
                            viewModel.togglePlayAudio(vm.filePath)
                        },
                        onDelete = viewModel::deleteVoicemail,
                        onCreateTestVoicemail = viewModel::createSampleVoicemailForFifoTest,
                        onOpenArchitectureGuide = { showGuideDialog = true }
                    )
                }
            }
        }
    }

    if (showGuideDialog) {
        OneUiArchitectureGuideDialog(onDismiss = { showGuideDialog = false })
    }
}
