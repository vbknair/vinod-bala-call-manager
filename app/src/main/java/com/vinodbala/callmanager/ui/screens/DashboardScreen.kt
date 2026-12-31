package com.vinodbala.callmanager.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Voicemail
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vinodbala.callmanager.data.storage.VoicemailStorageManager
import com.vinodbala.callmanager.engine.ProfileSource
import com.vinodbala.callmanager.model.ProfileType
import com.vinodbala.callmanager.ui.MainUiState
import java.text.SimpleDateFormat
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    uiState: MainUiState,
    onEnableAutoSchedule: () -> Unit,
    onSelectManualProfile: (ProfileType) -> Unit,
    onRequestScreeningRole: () -> Unit,
    onRequestDialerRole: () -> Unit,
    onOpenDefaultAppsSettings: () -> Unit,
    onRequestRuntimePermissions: () -> Unit,
    onRequestExactAlarm: () -> Unit,
    onRequestBatteryUnrestricted: () -> Unit,
    onOpenArchitectureGuide: () -> Unit,
    onOpenVoicemailInbox: () -> Unit,
    onSimulateCall: (String) -> Unit,
    onClearLogs: () -> Unit
) {
    var testNumber by remember { mutableStateOf("") }
    val resolved = uiState.resolvedProfile
    val activeAccent = profileAccentColor(resolved.activeProfile)
    val transitionFormatter = remember { DateTimeFormatter.ofPattern("EEE, h:mm a", Locale.getDefault()) }
    val logTimeFormatter = remember { SimpleDateFormat("MMM d, h:mm:ss a", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Active Profile Card
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (resolved.masterEnabled) {
                        activeAccent.copy(alpha = 0.12f)
                    } else {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                    }
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = profileIcon(resolved.activeProfile),
                                contentDescription = null,
                                tint = activeAccent,
                                modifier = Modifier.size(30.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = if (resolved.masterEnabled) {
                                        "Active Profile: ${resolved.activeProfile.displayName}"
                                    } else {
                                        "Screening Disabled (Master OFF)"
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                val sourceText = when (resolved.source) {
                                    ProfileSource.MASTER_OFF -> "Master switch is OFF — all calls ring normally"
                                    ProfileSource.MANUAL_OVERRIDE -> "Manual override active (Auto-schedule paused)"
                                    ProfileSource.SCHEDULED -> "Active via scheduled time window"
                                    ProfileSource.AUTO_FALLBACK_WORK -> "Auto-fallback to WORK (outside scheduled profiles)"
                                }
                                Text(
                                    text = sourceText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = resolved.activeProfile.shortDescription,
                        style = MaterialTheme.typography.bodyMedium
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            val nextText = when {
                                !resolved.masterEnabled -> "Next transition paused while Master is OFF"
                                !uiState.prefs.autoScheduleEnabled -> "Auto-schedule paused — switch back below to resume WORK auto-fallback"
                                resolved.nextTransition != null ->
                                    "Next transition: ${resolved.nextTransition.targetProfile.displayName} at ${resolved.nextTransition.transitionTime.format(transitionFormatter)}"
                                else -> "No other profile scheduled — staying in WORK (all calls ring normally)"
                            }
                            Text(
                                text = nextText,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        // Quick Profile Switcher
        item {
            Card(shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Quick Profile Switcher",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        FilterChip(
                            selected = uiState.prefs.autoScheduleEnabled,
                            onClick = onEnableAutoSchedule,
                            label = { Text("Auto-Schedule") }
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ProfileType.entries.forEach { type ->
                            val isSelected = resolved.activeProfile == type
                            FilterChip(
                                selected = isSelected,
                                onClick = { onSelectManualProfile(type) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = profileIcon(type),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(type.displayName) }
                            )
                        }
                    }
                }
            }
        }

        // Voicemail Storage Summary (X / 10)
        item {
            val vmCount = uiState.voicemails.size
            val unreadCount = uiState.voicemails.count { !it.isRead }
            Card(
                shape = RoundedCornerShape(16.dp),
                onClick = onOpenVoicemailInbox
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Voicemail,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Voicemail Inbox",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "$vmCount / ${VoicemailStorageManager.MAX_VOICEMAIL_MESSAGES} stored",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = {
                            (vmCount.toFloat() / VoicemailStorageManager.MAX_VOICEMAIL_MESSAGES).coerceIn(0f, 1f)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "$unreadCount unread • 2-min max duration • FIFO auto-deletes oldest on 11th message",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // One UI & Android Roles/Permissions Checklist
        item {
            val cap = uiState.capabilities
            Card(shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Galaxy S24 Ultra / One UI Setup",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        TextButton(onClick = onOpenArchitectureGuide) {
                            Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reality Guide")
                        }
                    }

                    CapabilityRow(
                        label = "Call Screening Role (Core Blocking & Allowlist)",
                        granted = cap.hasCallScreeningRole,
                        actionLabel = "Grant Role",
                        onAction = onRequestScreeningRole
                    )
                    CapabilityRow(
                        label = "Runtime Permissions (Contacts, Phone, Call Log, Mic)",
                        granted = cap.hasReadContacts && cap.hasCallPhone && cap.hasRecordAudio && cap.hasReadPhoneState,
                        actionLabel = "Allow",
                        onAction = onRequestRuntimePermissions
                    )
                    CapabilityRow(
                        label = "Default Phone Role (Built-in Dialer + Voice Note + 2-Min Voicemail)",
                        granted = cap.hasDefaultDialerRole,
                        actionLabel = "Set Dialer",
                        onAction = onRequestDialerRole,
                        grantedActionLabel = "Switch App",
                        onGrantedAction = onOpenDefaultAppsSettings
                    )
                    CapabilityRow(
                        label = "Exact Alarm Transitions (One UI Schedule Accuracy)",
                        granted = cap.canScheduleExactAlarms,
                        actionLabel = "Enable",
                        onAction = onRequestExactAlarm
                    )
                    CapabilityRow(
                        label = "Battery Unrestricted (Prevent One UI Sleep)",
                        granted = cap.isIgnoringBatteryOptimizations,
                        actionLabel = "Optimize",
                        onAction = onRequestBatteryUnrestricted
                    )
                }
            }
        }

        // Screening Rule Simulator
        item {
            Card(shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Test Call Screening Simulator",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Test any phone number against the active profile (${resolved.activeProfile.displayName}), contacts, and blacklist voice notes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = testNumber,
                            onValueChange = { testNumber = it },
                            label = { Text("Incoming phone number") },
                            placeholder = { Text("+919876543210") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = { onSimulateCall(testNumber) }) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Test")
                        }
                    }
                    if (!uiState.lastSimulationSummary.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = uiState.lastSimulationSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }

        // Recent Screening Logs
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Screening Activity",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (uiState.recentLogs.isNotEmpty()) {
                    TextButton(onClick = onClearLogs) {
                        Text("Clear")
                    }
                }
            }
        }

        if (uiState.recentLogs.isEmpty()) {
            item {
                Text(
                    text = "No calls screened yet. Use the Test Simulator above or wait for an incoming call.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(uiState.recentLogs.take(10), key = { it.id }) { log ->
                Card(shape = RoundedCornerShape(12.dp)) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = log.callerName ?: log.callerNumber,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${log.profileType} • ${logTimeFormatter.format(Date(log.timestamp))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = log.decision,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = log.reason,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Developer Attribution Footer
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Vinod Bala's Call Manager",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "App Developer: vinod.bala",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Optimized for Samsung Galaxy S24 Ultra / One UI • Jetpack Compose Material 3",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun CapabilityRow(
    label: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    grantedActionLabel: String? = null,
    onGrantedAction: (() -> Unit)? = null
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (granted) Icons.Default.CheckCircle else Icons.Default.Warning,
                    contentDescription = null,
                    tint = if (granted) Color(0xFF0D7C66) else Color(0xFFB45309),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (!granted) {
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onAction,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(actionLabel, style = MaterialTheme.typography.labelSmall)
                }
            } else if (grantedActionLabel != null && onGrantedAction != null) {
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onGrantedAction,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(grantedActionLabel, style = MaterialTheme.typography.labelSmall)
                }
            } else {
                AssistChip(
                    onClick = {},
                    label = { Text("Ready", style = MaterialTheme.typography.labelSmall) }
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
    }
}
