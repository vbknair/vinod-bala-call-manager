package com.vinodbala.callmanager.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vinodbala.callmanager.data.db.ProfileConfigEntity
import com.vinodbala.callmanager.data.db.VoiceNoteEntity
import com.vinodbala.callmanager.model.DayMask
import com.vinodbala.callmanager.model.ProfileType
import com.vinodbala.callmanager.model.TimeFormatters
import com.vinodbala.callmanager.model.UnknownCallerAction
import com.vinodbala.callmanager.ui.MainUiState

private data class ProfileTimeEditTarget(
    val profile: ProfileConfigEntity,
    val isStart: Boolean
)

@Composable
fun ProfilesScreen(
    uiState: MainUiState,
    onUpdateProfile: (ProfileConfigEntity) -> Unit
) {
    var timeEditTarget by remember { mutableStateOf<ProfileTimeEditTarget?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
            ) {
                Text(
                    text = "Auto-Fallback Rule: Whenever the current day/time is outside all enabled schedules for HOME, MEETING, VACATION, SLEEP, or CUSTOM, the app automatically reverts to WORK (all calls ring normally). Overnight windows like 10:30 PM – 6:30 AM are supported.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        items(uiState.profiles, key = { it.profileType }) { profile ->
            val isActive = uiState.resolvedProfile.activeProfile == profile.type
            ProfileScheduleCard(
                profile = profile,
                voiceNotes = uiState.voiceNotes,
                isActive = isActive,
                onUpdate = onUpdateProfile,
                onPickStart = { timeEditTarget = ProfileTimeEditTarget(profile, isStart = true) },
                onPickEnd = { timeEditTarget = ProfileTimeEditTarget(profile, isStart = false) }
            )
        }
    }

    timeEditTarget?.let { target ->
        val initialMinutes = if (target.isStart) target.profile.startMinutes else target.profile.endMinutes
        Material3TimePickerDialog(
            title = "${target.profile.type.displayName} ${if (target.isStart) "Start" else "End"} Time",
            initialMinutes = initialMinutes,
            onDismiss = { timeEditTarget = null },
            onConfirm = { newMinutes ->
                val updated = if (target.isStart) {
                    target.profile.copy(startMinutes = newMinutes)
                } else {
                    target.profile.copy(endMinutes = newMinutes)
                }
                onUpdateProfile(updated)
                timeEditTarget = null
            }
        )
    }
}

@Composable
private fun ProfileScheduleCard(
    profile: ProfileConfigEntity,
    voiceNotes: List<VoiceNoteEntity>,
    isActive: Boolean,
    onUpdate: (ProfileConfigEntity) -> Unit,
    onPickStart: () -> Unit,
    onPickEnd: () -> Unit
) {
    val accent = profileAccentColor(profile.type)
    val isWork = profile.type == ProfileType.WORK

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) accent.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = profileIcon(profile.type),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = profile.type.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            if (isActive) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = accent
                                ) {
                                    Text(
                                        text = "ACTIVE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = profile.type.shortDescription,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (!isWork) {
                    Switch(
                        checked = profile.scheduleEnabled,
                        onCheckedChange = { checked ->
                            onUpdate(profile.copy(scheduleEnabled = checked))
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Days: ${DayMask.formatMask(profile.activeDaysMask)} • ${TimeFormatters.formatWindow(profile.startMinutes, profile.endMinutes)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(6.dp))
            DayOfWeekSelectorRow(
                activeDaysMask = profile.activeDaysMask,
                onToggleDay = { newMask ->
                    onUpdate(profile.copy(activeDaysMask = newMask))
                }
            )
            Spacer(modifier = Modifier.height(8.dp))
            TimeWindowButtonsRow(
                startMinutes = profile.startMinutes,
                endMinutes = profile.endMinutes,
                onPickStart = onPickStart,
                onPickEnd = onPickEnd
            )

            if (!isWork) {
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Unknown / Unsaved Numbers Policy",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    UnknownCallerAction.entries.forEach { action ->
                        val selected = profile.unknownAction == action
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onUpdate(profile.copy(unknownCallerAction = action.name))
                            },
                            label = {
                                Text("${action.label} — ${action.description}")
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (profile.unknownAction == UnknownCallerAction.SEND_TO_VOICEMAIL) {
                    Spacer(modifier = Modifier.height(8.dp))
                    var menuExpanded by remember { mutableStateOf(false) }
                    val selectedNote = voiceNotes.firstOrNull { it.id == profile.unknownVoiceNoteId }
                    Box {
                        OutlinedButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Unknown Voicemail Greeting: ${selectedNote?.title ?: "Default Spoken Prompt"}"
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Default Spoken Prompt (TTS)") },
                                onClick = {
                                    onUpdate(profile.copy(unknownVoiceNoteId = null))
                                    menuExpanded = false
                                }
                            )
                            voiceNotes.forEach { note ->
                                DropdownMenuItem(
                                    text = {
                                        Text("${note.title}${if (note.hasRecordedAudio) "" else " (Empty)"}")
                                    },
                                    onClick = {
                                        onUpdate(profile.copy(unknownVoiceNoteId = note.id))
                                        menuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
