package com.vinodbala.callmanager

import android.os.Bundle
import android.telecom.Call
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Voicemail
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vinodbala.callmanager.model.ProfileType
import com.vinodbala.callmanager.model.TimeFormatters
import com.vinodbala.callmanager.service.ActiveCallBannerState
import com.vinodbala.callmanager.service.CallManagerInCallService
import com.vinodbala.callmanager.ui.theme.VinodBalaCallManagerTheme
import kotlinx.coroutines.delay

class InCallActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        enableEdgeToEdge()

        setContent {
            VinodBalaCallManagerTheme {
                val callState by CallManagerInCallService.activeCallState.collectAsStateWithLifecycle()

                LaunchedEffect(callState.hasActiveCall) {
                    if (!callState.hasActiveCall) {
                        delay(350L)
                        if (!CallManagerInCallService.activeCallState.value.hasActiveCall) {
                            finish()
                        }
                    }
                }

                InCallScreen(callState = callState)
            }
        }
    }
}

@Composable
private fun InCallScreen(callState: ActiveCallBannerState) {
    var showDtmfPad by remember { mutableStateOf(false) }
    var elapsedMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(callState.callState, callState.connectTimeMillis, callState.isScreeningVoicemail) {
        while (callState.callState == Call.STATE_ACTIVE || callState.isScreeningVoicemail) {
            val base = if (callState.connectTimeMillis > 0L) callState.connectTimeMillis else System.currentTimeMillis()
            elapsedMs = (System.currentTimeMillis() - base).coerceAtLeast(0L)
            delay(500L)
        }
        elapsedMs = 0L
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF0E1621)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Caller Header
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 24.dp)
            ) {
                Text(
                    text = "Vinod Bala's Call Manager",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF9ECAFF)
                )
                Spacer(modifier = Modifier.height(20.dp))
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1F3247)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(48.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = callState.callerLabel.ifBlank { "Active Call" },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                if (callState.callerNumber.isNotBlank() && callState.callerNumber != callState.callerLabel) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = callState.callerNumber,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFB0C4D8)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                val timerSuffix = if (elapsedMs > 0L) " • ${TimeFormatters.formatDurationMs(elapsedMs)}" else ""
                Text(
                    text = callState.statusText + timerSuffix,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (callState.isScreeningVoicemail) Color(0xFFFBBF24) else Color(0xFF7CD9C0)
                )
            }

            // Optional In-Call DTMF Keypad
            if (showDtmfPad && !callState.isIncomingRinging) {
                val rows = listOf(
                    listOf('1', '2', '3'),
                    listOf('4', '5', '6'),
                    listOf('7', '8', '9'),
                    listOf('*', '0', '#')
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    rows.forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                            row.forEach { digit ->
                                Box(
                                    modifier = Modifier
                                        .size(62.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF1E2D3D))
                                        .clickable { CallManagerInCallService.playDtmf(digit) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = digit.toString(),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Call Action Controls
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (callState.isIncomingRinging && !callState.isScreeningVoicemail) {
                    OutlinedButton(
                        onClick = {
                            CallManagerInCallService.sendRingingCallToVoicemailScreening(
                                profileType = ProfileType.CUSTOM,
                                voiceNoteId = null,
                                voiceNoteTitle = "Manual Greeting",
                                voiceNoteFilePath = null
                            )
                        },
                        shape = RoundedCornerShape(24.dp)
                    ) {
                        Icon(Icons.Default.Voicemail, contentDescription = null, tint = Color(0xFFFBBF24))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Screen & Record Voicemail (2:00)", color = Color(0xFFFBBF24))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Button(
                            onClick = { CallManagerInCallService.declineOrDisconnectActiveCall() },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                            shape = CircleShape,
                            modifier = Modifier.size(72.dp)
                        ) {
                            Icon(Icons.Default.CallEnd, contentDescription = "Decline", modifier = Modifier.size(30.dp))
                        }
                        Button(
                            onClick = { CallManagerInCallService.answerActiveCallIfRinging() },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0D7C66)),
                            shape = CircleShape,
                            modifier = Modifier.size(72.dp)
                        ) {
                            Icon(Icons.Default.Call, contentDescription = "Answer", modifier = Modifier.size(30.dp))
                        }
                    }
                } else {
                    if (!callState.isScreeningVoicemail) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            InCallActionButton(
                                icon = if (callState.isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                                label = if (callState.isMuted) "Unmute" else "Mute",
                                active = callState.isMuted,
                                onClick = { CallManagerInCallService.toggleMute() }
                            )
                            InCallActionButton(
                                icon = Icons.Default.Dialpad,
                                label = "Keypad",
                                active = showDtmfPad,
                                onClick = { showDtmfPad = !showDtmfPad }
                            )
                            InCallActionButton(
                                icon = Icons.Default.VolumeUp,
                                label = "Speaker",
                                active = callState.isSpeakerOn,
                                onClick = { CallManagerInCallService.toggleSpeaker() }
                            )
                            if (callState.canHold || callState.isOnHold) {
                                InCallActionButton(
                                    icon = if (callState.isOnHold) Icons.Default.PlayArrow else Icons.Default.Pause,
                                    label = if (callState.isOnHold) "Resume" else "Hold",
                                    active = callState.isOnHold,
                                    onClick = { CallManagerInCallService.toggleHold() }
                                )
                            }
                        }
                    }

                    Button(
                        onClick = { CallManagerInCallService.declineOrDisconnectActiveCall() },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                        shape = CircleShape,
                        modifier = Modifier.size(72.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CallEnd,
                            contentDescription = "End Call",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InCallActionButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(if (active) Color.White else Color(0xFF1F3247))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) Color(0xFF0E1621) else Color.White,
                modifier = Modifier.size(26.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFFD1DCE8)
        )
    }
}
