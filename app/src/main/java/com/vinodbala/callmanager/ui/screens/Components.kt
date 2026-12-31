package com.vinodbala.callmanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vinodbala.callmanager.model.DayMask
import com.vinodbala.callmanager.model.ProfileType
import com.vinodbala.callmanager.model.TimeFormatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MasterControlTopBar(
    masterEnabled: Boolean,
    onToggleMaster: (Boolean) -> Unit
) {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface
        ),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            if (masterEnabled) Color(0xFF0D7C66) else MaterialTheme.colorScheme.surfaceVariant
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = null,
                        tint = if (masterEnabled) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Vinod Bala's Call Manager",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "by vinod.bala • ${if (masterEnabled) "Screening ON" else "Screening OFF"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (masterEnabled) {
                            Color(0xFF0D7C66)
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        actions = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(end = 12.dp)
            ) {
                Text(
                    text = if (masterEnabled) "ON" else "OFF",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (masterEnabled) Color(0xFF0D7C66) else MaterialTheme.colorScheme.error
                )
                Spacer(modifier = Modifier.width(6.dp))
                Switch(
                    checked = masterEnabled,
                    onCheckedChange = onToggleMaster,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Color(0xFF0D7C66)
                    )
                )
            }
        }
    )
}

@Composable
fun DayOfWeekSelectorRow(
    activeDaysMask: Int,
    onToggleDay: (Int) -> Unit,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        DayMask.orderedDays.forEach { day ->
            val selected = DayMask.contains(activeDaysMask, day)
            FilterChip(
                selected = selected,
                enabled = enabled,
                onClick = { onToggleDay(DayMask.toggle(activeDaysMask, day)) },
                label = {
                    Text(
                        text = DayMask.shortLabel(day),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            )
        }
    }
}

@Composable
fun TimeWindowButtonsRow(
    startMinutes: Int,
    endMinutes: Int,
    onPickStart: () -> Unit,
    onPickEnd: () -> Unit,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(
            onClick = onPickStart,
            enabled = enabled,
            modifier = Modifier.weight(1f)
        ) {
            Icon(Icons.Default.AccessTime, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Start: ${TimeFormatters.formatMinutes(startMinutes)}")
        }
        OutlinedButton(
            onClick = onPickEnd,
            enabled = enabled,
            modifier = Modifier.weight(1f)
        ) {
            Icon(Icons.Default.AccessTime, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("End: ${TimeFormatters.formatMinutes(endMinutes)}")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Material3TimePickerDialog(
    title: String,
    initialMinutes: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val clamped = initialMinutes.coerceIn(0, 23 * 60 + 59)
    val state = rememberTimePickerState(
        initialHour = clamped / 60,
        initialMinute = clamped % 60,
        is24Hour = false
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.SemiBold) },
        text = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                TimePicker(state = state)
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour * 60 + state.minute) }) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun OneUiArchitectureGuideDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                "Android & Samsung One UI Architecture Guide",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GuideSection(
                    title = "1. Native CallScreeningService (No Dialer Change Needed)",
                    body = "When granted the Call Screening role, Vinod Bala's Call Manager screens every incoming call while you keep Samsung Phone as your default dialer. It enforces WORK (allow all), HOME/MEETING/VACATION/SLEEP/CUSTOM schedules, Group/Contact blacklists, busy-tone rejection, and Unknown Number silence/reject."
                )
                GuideSection(
                    title = "2. Voice Note Audio & 2-Minute Voicemail (Requires Default Phone Role)",
                    body = "Android does not allow CallScreeningService alone to answer calls, play custom audio into a live call, or record incoming caller audio. Granting Default Phone (ROLE_DIALER) enables CallManagerInCallService to answer screened calls, play your Voice Note slot (or TTS fallback), record up to 2:00 locally under the strict 10-message FIFO cap, and automatically disconnect at 2:00."
                )
                GuideSection(
                    title = "3. Samsung Galaxy S24 Ultra / One UI Reality Notes",
                    body = "• Cellular Audio Injection: Stock Android & One UI restrict third-party apps from raw cellular uplink audio injection without carrier/system privileges; the app uses USAGE_VOICE_COMMUNICATION audio routing as the standard Android API path.\n• Contacts Groups Fallback: If One UI or Samsung Account hides custom Contact Groups from ContactsContract.Groups, use the built-in Individual Contact Picker or Create Custom App Group fallback.\n• Exact Schedules: Allow Alarms & Reminders + set Battery usage to Unrestricted in One UI Settings so scheduled transitions fire on time."
                )
                Text(
                    text = "App Developer: vinod.bala",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun GuideSection(title: String, body: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

fun profileIcon(type: ProfileType): ImageVector = when (type) {
    ProfileType.WORK -> Icons.Default.BusinessCenter
    ProfileType.HOME -> Icons.Default.Home
    ProfileType.MEETING -> Icons.Default.Groups
    ProfileType.VACATION -> Icons.Default.FlightTakeoff
    ProfileType.SLEEP -> Icons.Default.Bedtime
    ProfileType.CUSTOM -> Icons.Default.Tune
}

fun profileAccentColor(type: ProfileType): Color = when (type) {
    ProfileType.WORK -> Color(0xFF0D7C66)
    ProfileType.HOME -> Color(0xFF1D4ED8)
    ProfileType.MEETING -> Color(0xFFB45309)
    ProfileType.VACATION -> Color(0xFF7C3AED)
    ProfileType.SLEEP -> Color(0xFF312E81)
    ProfileType.CUSTOM -> Color(0xFF0F766E)
}
