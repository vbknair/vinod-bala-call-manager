package com.vinodbala.callmanager.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallMade
import androidx.compose.material.icons.filled.CallMissed
import androidx.compose.material.icons.filled.CallReceived
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PhoneDisabled
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinodbala.callmanager.model.RecentCallDirection
import com.vinodbala.callmanager.model.TimeFormatters
import com.vinodbala.callmanager.ui.MainUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class DialerSubTab(val label: String) {
    KEYPAD("Keypad"),
    RECENTS("Recents"),
    CONTACTS("Contacts")
}

@Composable
fun DialerScreen(
    uiState: MainUiState,
    onNumberChange: (String) -> Unit,
    onAppendChar: (Char) -> Unit,
    onBackspace: () -> Unit,
    onPlaceCall: (String) -> Unit,
    onRequestDialerRole: () -> Unit,
    onOpenDefaultAppsSettings: () -> Unit
) {
    var subTab by remember { mutableStateOf(DialerSubTab.KEYPAD) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Default Dialer status & quick switch banner
        Surface(
            color = if (uiState.capabilities.hasDefaultDialerRole) {
                Color(0xFF0D7C66).copy(alpha = 0.12f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (uiState.capabilities.hasDefaultDialerRole) {
                            "Default Phone App Active (Voice Note Mode)"
                        } else {
                            "Built-in Dialer (Samsung Phone is Default)"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (uiState.capabilities.hasDefaultDialerRole) {
                            "All calls use this Dialer & In-Call UI."
                        } else {
                            "You can place calls here or switch Default Phone anytime."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = if (uiState.capabilities.hasDefaultDialerRole) {
                        onOpenDefaultAppsSettings
                    } else {
                        onRequestDialerRole
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (uiState.capabilities.hasDefaultDialerRole) "Switch App" else "Set Default",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }

        // Sub-tabs: Keypad | Recents | Contacts
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = subTab == DialerSubTab.KEYPAD,
                onClick = { subTab = DialerSubTab.KEYPAD },
                leadingIcon = { Icon(Icons.Default.Dialpad, null, Modifier.size(16.dp)) },
                label = { Text("Keypad") },
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = subTab == DialerSubTab.RECENTS,
                onClick = { subTab = DialerSubTab.RECENTS },
                leadingIcon = { Icon(Icons.Default.History, null, Modifier.size(16.dp)) },
                label = { Text("Recents") },
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = subTab == DialerSubTab.CONTACTS,
                onClick = { subTab = DialerSubTab.CONTACTS },
                leadingIcon = { Icon(Icons.Default.Contacts, null, Modifier.size(16.dp)) },
                label = { Text("Contacts") },
                modifier = Modifier.weight(1f)
            )
        }

        when (subTab) {
            DialerSubTab.KEYPAD -> KeypadView(
                uiState = uiState,
                onNumberChange = onNumberChange,
                onAppendChar = onAppendChar,
                onBackspace = onBackspace,
                onPlaceCall = onPlaceCall
            )

            DialerSubTab.RECENTS -> RecentsView(
                uiState = uiState,
                onPlaceCall = onPlaceCall
            )

            DialerSubTab.CONTACTS -> DialerContactsView(
                uiState = uiState,
                onPlaceCall = onPlaceCall
            )
        }
    }
}

@Composable
private fun KeypadView(
    uiState: MainUiState,
    onNumberChange: (String) -> Unit,
    onAppendChar: (Char) -> Unit,
    onBackspace: () -> Unit,
    onPlaceCall: (String) -> Unit
) {
    val number = uiState.dialerNumber
    val quickMatches = remember(number, uiState.contactsSnapshot.contacts) {
        if (number.length < 2) emptyList()
        else uiState.contactsSnapshot.contacts.filter {
            it.normalizedNumber.contains(number.filter { c -> c.isDigit() }) ||
                it.displayName.contains(number, ignoreCase = true)
        }.take(3)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Quick contact matches while typing
        Column(modifier = Modifier.fillMaxWidth()) {
            if (quickMatches.isNotEmpty()) {
                quickMatches.forEach { contact ->
                    Card(
                        onClick = { onPlaceCall(contact.phoneNumber) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(contact.displayName, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                Text(contact.phoneNumber, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.Default.Call, contentDescription = "Call", tint = Color(0xFF0D7C66))
                        }
                    }
                }
            }
        }

        // Number display + Backspace
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = number.ifBlank { "Enter number" },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (number.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                    maxLines = 1
                )
                if (number.isNotEmpty()) {
                    IconButton(onClick = onBackspace) {
                        Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Backspace")
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val dialRows = listOf(
                listOf("1" to "", "2" to "ABC", "3" to "DEF"),
                listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
                listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
                listOf("*" to "", "0" to "+", "#" to "")
            )

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                dialRows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        row.forEach { (digit, sub) ->
                            DialPadKey(
                                digit = digit,
                                subLabel = sub,
                                onClick = { onAppendChar(digit[0]) },
                                onLongClick = {
                                    if (digit == "0") onAppendChar('+')
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { onPlaceCall(number) },
                    enabled = number.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0D7C66)),
                    shape = RoundedCornerShape(32.dp),
                    modifier = Modifier
                        .height(58.dp)
                        .width(180.dp)
                ) {
                    Icon(Icons.Default.Call, contentDescription = "Call", modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Call", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                if (number.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(12.dp))
                    OutlinedButton(onClick = { onNumberChange("") }) {
                        Text("Clear")
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DialPadKey(
    digit: String,
    subLabel: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = digit,
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (subLabel.isNotEmpty()) {
                Text(
                    text = subLabel,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun RecentsView(
    uiState: MainUiState,
    onPlaceCall: (String) -> Unit
) {
    val formatter = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }

    if (!uiState.capabilities.hasReadCallLog) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Grant Call Log permission (Allow on Dashboard) to view Recent Calls here.",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
        }
        return
    }

    if (uiState.recentCalls.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("No recent calls found.", style = MaterialTheme.typography.bodyMedium)
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(uiState.recentCalls, key = { it.id }) { entry ->
            val icon = when (entry.direction) {
                RecentCallDirection.OUTGOING -> Icons.Default.CallMade
                RecentCallDirection.INCOMING -> Icons.Default.CallReceived
                RecentCallDirection.MISSED -> Icons.Default.CallMissed
                RecentCallDirection.REJECTED -> Icons.Default.PhoneDisabled
            }
            val tint = when (entry.direction) {
                RecentCallDirection.MISSED, RecentCallDirection.REJECTED -> MaterialTheme.colorScheme.error
                RecentCallDirection.OUTGOING -> MaterialTheme.colorScheme.primary
                RecentCallDirection.INCOMING -> Color(0xFF0D7C66)
            }

            Card(
                shape = RoundedCornerShape(12.dp),
                onClick = { onPlaceCall(entry.number) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = entry.cachedName ?: entry.number,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${entry.number} • ${formatter.format(Date(entry.timestampMs))}" +
                                    if (entry.durationSeconds > 0) " • ${TimeFormatters.formatDurationMs(entry.durationSeconds * 1000L)}" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = { onPlaceCall(entry.number) }) {
                        Icon(Icons.Default.Call, contentDescription = "Call", tint = Color(0xFF0D7C66))
                    }
                }
            }
        }
    }
}

@Composable
private fun DialerContactsView(
    uiState: MainUiState,
    onPlaceCall: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(uiState.contactsSnapshot.contacts, query) {
        val list = uiState.contactsSnapshot.contacts
        if (query.isBlank()) list
        else list.filter {
            it.displayName.contains(query, ignoreCase = true) ||
                it.phoneNumber.contains(query, ignoreCase = true)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Search contacts") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered, key = { "${it.contactId}_${it.normalizedNumber}" }) { contact ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    onClick = { onPlaceCall(contact.phoneNumber) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = contact.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = contact.phoneNumber,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onPlaceCall(contact.phoneNumber) }) {
                            Icon(Icons.Default.Call, contentDescription = "Call", tint = Color(0xFF0D7C66))
                        }
                    }
                }
            }
        }
    }
}
