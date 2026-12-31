package com.vinodbala.callmanager

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vinodbala.callmanager.service.CallManagerInCallService
import com.vinodbala.callmanager.ui.CallManagerViewModel
import com.vinodbala.callmanager.ui.screens.BlacklistScreen
import com.vinodbala.callmanager.ui.screens.DashboardScreen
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
    DASHBOARD("Dashboard", Icons.Default.Dashboard),
    PROFILES("Schedules", Icons.Default.Schedule),
    BLACKLIST("Blacklist", Icons.Default.Block),
    VOICE_NOTES("Voice Notes", Icons.Default.Mic),
    VOICEMAIL("Voicemail", Icons.Default.Voicemail)
}

class MainActivity : ComponentActivity() {

    private val viewModel: CallManagerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VinodBalaCallManagerTheme {
                CallManagerRoot(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun CallManagerRoot(viewModel: CallManagerViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    var currentTab by remember { mutableStateOf(AppTab.DASHBOARD) }
    var showGuideDialog by remember { mutableStateOf(false) }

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
                        label = { Text(tab.label) }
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
                    modifier = Modifier.fillMaxWidth()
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
                                text = uiState.activeCallBanner.statusText,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (!uiState.activeCallBanner.isScreeningVoicemail) {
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
                        onAddSlot = viewModel::addNewVoiceNoteSlot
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
