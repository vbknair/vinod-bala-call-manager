package com.vinodbala.callmanager.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vinodbala.callmanager.data.db.VoiceNoteEntity
import com.vinodbala.callmanager.model.TimeFormatters
import com.vinodbala.callmanager.ui.MainUiState

@Composable
fun VoiceNotesScreen(
    uiState: MainUiState,
    onStartRecord: (VoiceNoteEntity) -> Unit,
    onStopRecord: (VoiceNoteEntity) -> Unit,
    onTogglePlay: (String) -> Unit,
    onRename: (VoiceNoteEntity, String) -> Unit,
    onClearAudio: (VoiceNoteEntity) -> Unit,
    onAddSlot: () -> Unit,
    onToggleSpeakerAssist: (Boolean) -> Unit
) {
    var renameTarget by remember { mutableStateOf<VoiceNoteEntity?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                )
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Outgoing Voice Note Library (${uiState.voiceNotes.size} Slots)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Record & preview at least 5 outgoing greetings to assign to blacklisted groups or unknown callers.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        OutlinedButton(onClick = onAddSlot) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Slot")
                        }
                    }
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(14.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "One UI Speaker-Assist Playback",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Routes Voice Note playback via speakerphone during screened calls so callers hear your prompt even when One UI blocks direct modem audio injection.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    androidx.compose.material3.Switch(
                        checked = uiState.prefs.speakerAssistForVoiceNotes,
                        onCheckedChange = onToggleSpeakerAssist
                    )
                }
            }
        }

        if (!uiState.capabilities.hasRecordAudio) {
            item {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = "Microphone permission (RECORD_AUDIO) is required to record Voice Notes. Grant permissions on the Dashboard tab.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        items(uiState.voiceNotes, key = { it.id }) { note ->
            val isRecordingThis = uiState.recordingState.isRecording &&
                uiState.recordingState.activeSlotId == note.id
            val isPlayingThis = uiState.playbackState.isPlaying &&
                uiState.playbackState.playingPath == note.filePath

            Card(shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = note.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (note.hasRecordedAudio) {
                                    "Recorded • Duration ${TimeFormatters.formatDurationMs(note.durationMs)}"
                                } else {
                                    "No audio recorded yet (uses TTS greeting fallback if assigned)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { renameTarget = note }) {
                            Icon(Icons.Default.Edit, contentDescription = "Rename Slot")
                        }
                        if (note.hasRecordedAudio) {
                            IconButton(onClick = { onClearAudio(note) }) {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = "Clear Audio",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    if (isRecordingThis) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.GraphicEq,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                            LinearProgressIndicator(
                                progress = { uiState.recordingState.normalizedAmplitude },
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = TimeFormatters.formatDurationMs(uiState.recordingState.elapsedMs),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (isPlayingThis && uiState.playbackState.durationMs > 0L) {
                        Spacer(modifier = Modifier.height(8.dp))
                        val progress = (uiState.playbackState.positionMs.toFloat() /
                            uiState.playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isRecordingThis) {
                            Button(
                                onClick = { onStopRecord(note) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Stop & Save")
                            }
                        } else {
                            Button(
                                onClick = { onStartRecord(note) },
                                enabled = !uiState.recordingState.isRecording && uiState.capabilities.hasRecordAudio,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (note.hasRecordedAudio) "Re-record" else "Record")
                            }
                        }

                        if (note.hasRecordedAudio && !note.filePath.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = { onTogglePlay(note.filePath) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (isPlayingThis) Icons.Default.Stop else Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isPlayingThis) "Stop" else "Preview")
                            }
                        }
                    }
                }
            }
        }
    }

    renameTarget?.let { target ->
        var text by remember(target.id) { mutableStateOf(target.title) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Voice Note Slot") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Voice Note Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRename(target, text)
                        renameTarget = null
                    },
                    enabled = text.isNotBlank()
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }
}
