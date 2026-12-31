package com.vinodbala.callmanager.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vinodbala.callmanager.data.db.BlacklistRuleEntity
import com.vinodbala.callmanager.model.BlacklistTargetType
import com.vinodbala.callmanager.model.ContactsLoadStatus
import com.vinodbala.callmanager.model.DayMask
import com.vinodbala.callmanager.model.DeviceContact
import com.vinodbala.callmanager.model.DeviceContactGroup
import com.vinodbala.callmanager.model.ProfileType
import com.vinodbala.callmanager.model.TimeFormatters
import com.vinodbala.callmanager.ui.MainUiState

private data class RuleTimeEditTarget(
    val rule: BlacklistRuleEntity,
    val isStart: Boolean
)

@Composable
fun BlacklistScreen(
    uiState: MainUiState,
    onRefreshContacts: () -> Unit,
    onAddSystemGroup: (ProfileType, DeviceContactGroup) -> Unit,
    onAddIndividualContact: (ProfileType, DeviceContact) -> Unit,
    onCreateCustomGroup: (ProfileType, String, List<DeviceContact>) -> Unit,
    onResyncSystemGroup: (BlacklistRuleEntity) -> Unit,
    onUpdateRuleVoiceNote: (BlacklistRuleEntity, Long?) -> Unit,
    onUpdateRuleSchedule: (BlacklistRuleEntity, Boolean, Int, Int, Int) -> Unit,
    onToggleRuleEnabled: (BlacklistRuleEntity, Boolean) -> Unit,
    onDeleteRule: (Long) -> Unit
) {
    val configurableProfiles = remember {
        listOf(
            ProfileType.HOME,
            ProfileType.MEETING,
            ProfileType.VACATION,
            ProfileType.SLEEP,
            ProfileType.CUSTOM
        )
    }
    var selectedProfile by remember { mutableStateOf(ProfileType.HOME) }
    var showGroupPickerDialog by remember { mutableStateOf(false) }
    var showContactPickerDialog by remember { mutableStateOf(false) }
    var showCustomGroupDialog by remember { mutableStateOf(false) }
    var timeEditTarget by remember { mutableStateOf<RuleTimeEditTarget?>(null) }

    val profileRules = remember(uiState.rules, selectedProfile) {
        uiState.rules.filter { it.profile == selectedProfile }
    }
    val voiceNotesById = remember(uiState.voiceNotes) {
        uiState.voiceNotes.associateBy { it.id }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Blacklist Rules by Profile",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Contacts & groups NOT in the blacklist ring normally (allowlist). WORK never blocks calls.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                configurableProfiles.forEach { profile ->
                    FilterChip(
                        selected = selectedProfile == profile,
                        onClick = { selectedProfile = profile },
                        leadingIcon = {
                            Icon(
                                imageVector = profileIcon(profile),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(profile.displayName) }
                    )
                }
            }
        }

        // ContactsProvider status & Fallback action buttons
        item {
            val snapshot = uiState.contactsSnapshot
            Card(shape = RoundedCornerShape(14.dp)) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Add to ${selectedProfile.displayName} Blacklist",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        IconButton(onClick = onRefreshContacts) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh Contacts")
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (snapshot.status == ContactsLoadStatus.READY_WITH_GROUPS) {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                        } else {
                            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
                        }
                    ) {
                        Text(
                            text = snapshot.diagnosticMessage,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showGroupPickerDialog = true },
                            enabled = snapshot.groups.isNotEmpty(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Contact Groups (${snapshot.groups.size})")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showContactPickerDialog = true },
                            enabled = snapshot.contacts.isNotEmpty(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Individual Contact")
                        }
                        OutlinedButton(
                            onClick = { showCustomGroupDialog = true },
                            enabled = snapshot.contacts.isNotEmpty(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.GroupAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Custom Group")
                        }
                    }
                }
            }
        }

        if (profileRules.isEmpty()) {
            item {
                Card(shape = RoundedCornerShape(14.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "No blacklisted groups or contacts in ${selectedProfile.displayName} yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Add unlimited Android Contact Groups or use the Individual Contact / Custom Group fallback above.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(profileRules, key = { it.id }) { rule ->
                val members = uiState.membersByRuleId[rule.id].orEmpty()
                val assignedNote = rule.voiceNoteId?.let { voiceNotesById[it] }
                BlacklistRuleCard(
                    rule = rule,
                    memberCount = members.size,
                    assignedVoiceNoteTitle = assignedNote?.title,
                    voiceNotes = uiState.voiceNotes,
                    onResync = { onResyncSystemGroup(rule) },
                    onToggleEnabled = { enabled -> onToggleRuleEnabled(rule, enabled) },
                    onSelectVoiceNote = { noteId -> onUpdateRuleVoiceNote(rule, noteId) },
                    onToggleCustomSchedule = { enabled ->
                        onUpdateRuleSchedule(
                            rule,
                            enabled,
                            rule.activeDaysMask,
                            rule.startMinutes,
                            rule.endMinutes
                        )
                    },
                    onToggleDayMask = { newMask ->
                        onUpdateRuleSchedule(
                            rule,
                            rule.customScheduleEnabled,
                            newMask,
                            rule.startMinutes,
                            rule.endMinutes
                        )
                    },
                    onPickStart = { timeEditTarget = RuleTimeEditTarget(rule, isStart = true) },
                    onPickEnd = { timeEditTarget = RuleTimeEditTarget(rule, isStart = false) },
                    onDelete = { onDeleteRule(rule.id) }
                )
            }
        }
    }

    if (showGroupPickerDialog) {
        SystemGroupPickerDialog(
            groups = uiState.contactsSnapshot.groups,
            existingTargetKeys = profileRules.map { it.targetKey }.toSet(),
            onDismiss = { showGroupPickerDialog = false },
            onAddGroups = { chosen ->
                chosen.forEach { onAddSystemGroup(selectedProfile, it) }
                showGroupPickerDialog = false
            }
        )
    }

    if (showContactPickerDialog) {
        IndividualContactPickerDialog(
            contacts = uiState.contactsSnapshot.contacts,
            onDismiss = { showContactPickerDialog = false },
            onSelectContacts = { chosen ->
                chosen.forEach { onAddIndividualContact(selectedProfile, it) }
                showContactPickerDialog = false
            }
        )
    }

    if (showCustomGroupDialog) {
        CreateCustomGroupDialog(
            contacts = uiState.contactsSnapshot.contacts,
            onDismiss = { showCustomGroupDialog = false },
            onCreate = { title, members ->
                onCreateCustomGroup(selectedProfile, title, members)
                showCustomGroupDialog = false
            }
        )
    }

    timeEditTarget?.let { target ->
        val initialMinutes = if (target.isStart) target.rule.startMinutes else target.rule.endMinutes
        Material3TimePickerDialog(
            title = "${target.rule.displayName} ${if (target.isStart) "Start" else "End"} Time",
            initialMinutes = initialMinutes,
            onDismiss = { timeEditTarget = null },
            onConfirm = { newMinutes ->
                onUpdateRuleSchedule(
                    target.rule,
                    target.rule.customScheduleEnabled,
                    target.rule.activeDaysMask,
                    if (target.isStart) newMinutes else target.rule.startMinutes,
                    if (!target.isStart) newMinutes else target.rule.endMinutes
                )
                timeEditTarget = null
            }
        )
    }
}

@Composable
private fun BlacklistRuleCard(
    rule: BlacklistRuleEntity,
    memberCount: Int,
    assignedVoiceNoteTitle: String?,
    voiceNotes: List<com.vinodbala.callmanager.data.db.VoiceNoteEntity>,
    onResync: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectVoiceNote: (Long?) -> Unit,
    onToggleCustomSchedule: (Boolean) -> Unit,
    onToggleDayMask: (Int) -> Unit,
    onPickStart: () -> Unit,
    onPickEnd: () -> Unit,
    onDelete: () -> Unit
) {
    var voiceMenuExpanded by remember { mutableStateOf(false) }

    Card(shape = RoundedCornerShape(16.dp)) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = rule.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = buildString {
                            append(if (rule.targetKind == BlacklistTargetType.GROUP) "Group" else "Contact")
                            append(" • $memberCount synced number(s)")
                            if (!rule.accountLabel.isNullOrBlank()) {
                                append(" • ${rule.accountLabel}")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (rule.targetKind == BlacklistTargetType.GROUP && !rule.targetKey.startsWith("local_")) {
                        IconButton(onClick = onResync) {
                            Icon(Icons.Default.Sync, contentDescription = "Sync Group Members")
                        }
                    }
                    Switch(
                        checked = rule.isEnabled,
                        onCheckedChange = onToggleEnabled
                    )
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Delete Rule",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Box {
                OutlinedButton(
                    onClick = { voiceMenuExpanded = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Rejection Audio: ${assignedVoiceNoteTitle ?: "Busy Tone (No Voice Note)"}"
                    )
                }
                DropdownMenu(
                    expanded = voiceMenuExpanded,
                    onDismissRequest = { voiceMenuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("None — Busy Tone Behavior") },
                        onClick = {
                            onSelectVoiceNote(null)
                            voiceMenuExpanded = false
                        }
                    )
                    voiceNotes.forEach { note ->
                        DropdownMenuItem(
                            text = {
                                Text("${note.title}${if (note.hasRecordedAudio) "" else " (TTS/Empty)"}")
                            },
                            onClick = {
                                onSelectVoiceNote(note.id)
                                voiceMenuExpanded = false
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Custom Rule Schedule",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(
                        text = if (rule.customScheduleEnabled) {
                            "${DayMask.formatMask(rule.activeDaysMask)} • ${TimeFormatters.formatWindow(rule.startMinutes, rule.endMinutes)}"
                        } else {
                            "Follows ${rule.profile.displayName} profile schedule"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = rule.customScheduleEnabled,
                    onCheckedChange = onToggleCustomSchedule
                )
            }

            if (rule.customScheduleEnabled) {
                Spacer(modifier = Modifier.height(6.dp))
                DayOfWeekSelectorRow(
                    activeDaysMask = rule.activeDaysMask,
                    onToggleDay = onToggleDayMask
                )
                Spacer(modifier = Modifier.height(8.dp))
                TimeWindowButtonsRow(
                    startMinutes = rule.startMinutes,
                    endMinutes = rule.endMinutes,
                    onPickStart = onPickStart,
                    onPickEnd = onPickEnd
                )
            }
        }
    }
}

@Composable
private fun SystemGroupPickerDialog(
    groups: List<DeviceContactGroup>,
    existingTargetKeys: Set<String>,
    onDismiss: () -> Unit,
    onAddGroups: (List<DeviceContactGroup>) -> Unit
) {
    val selectedIds = remember { mutableStateListOf<String>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Contact Groups (Unlimited)") },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                items(groups, key = { it.groupId }) { group ->
                    val alreadyAdded = group.groupId in existingTargetKeys
                    val checked = group.groupId in selectedIds || alreadyAdded
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !alreadyAdded) {
                                if (group.groupId in selectedIds) {
                                    selectedIds.remove(group.groupId)
                                } else {
                                    selectedIds.add(group.groupId)
                                }
                            }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            enabled = !alreadyAdded,
                            onCheckedChange = {
                                if (!alreadyAdded) {
                                    if (group.groupId in selectedIds) selectedIds.remove(group.groupId)
                                    else selectedIds.add(group.groupId)
                                }
                            }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = group.title + if (alreadyAdded) " (Added)" else "",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "${group.memberCount} contacts • ${group.accountName ?: "Device"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val chosen = groups.filter { it.groupId in selectedIds }
                    onAddGroups(chosen)
                },
                enabled = selectedIds.isNotEmpty()
            ) {
                Text("Add Selected (${selectedIds.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun IndividualContactPickerDialog(
    contacts: List<DeviceContact>,
    onDismiss: () -> Unit,
    onSelectContacts: (List<DeviceContact>) -> Unit
) {
    var search by remember { mutableStateOf("") }
    val selectedNumbers = remember { mutableStateListOf<String>() }
    val filtered = remember(contacts, search) {
        if (search.isBlank()) contacts
        else contacts.filter {
            it.displayName.contains(search, ignoreCase = true) ||
                it.phoneNumber.contains(search, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pick Individual Contacts (Fallback)") },
        text = {
            Column {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Search name or number") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                    items(filtered, key = { "${it.contactId}_${it.normalizedNumber}" }) { contact ->
                        val checked = contact.normalizedNumber in selectedNumbers
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (checked) selectedNumbers.remove(contact.normalizedNumber)
                                    else selectedNumbers.add(contact.normalizedNumber)
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    if (checked) selectedNumbers.remove(contact.normalizedNumber)
                                    else selectedNumbers.add(contact.normalizedNumber)
                                }
                            )
                            Column {
                                Text(contact.displayName, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    contact.phoneNumber,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val chosen = contacts.filter { it.normalizedNumber in selectedNumbers }
                        .distinctBy { it.normalizedNumber }
                    onSelectContacts(chosen)
                },
                enabled = selectedNumbers.isNotEmpty()
            ) {
                Text("Add (${selectedNumbers.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun CreateCustomGroupDialog(
    contacts: List<DeviceContact>,
    onDismiss: () -> Unit,
    onCreate: (String, List<DeviceContact>) -> Unit
) {
    var groupTitle by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    val selectedNumbers = remember { mutableStateListOf<String>() }
    val filtered = remember(contacts, search) {
        if (search.isBlank()) contacts
        else contacts.filter {
            it.displayName.contains(search, ignoreCase = true) ||
                it.phoneNumber.contains(search, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Custom App Group") },
        text = {
            Column {
                OutlinedTextField(
                    value = groupTitle,
                    onValueChange = { groupTitle = it },
                    label = { Text("Group Name (e.g. Clients)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Filter contacts") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 240.dp)) {
                    items(filtered, key = { "${it.contactId}_${it.normalizedNumber}" }) { contact ->
                        val checked = contact.normalizedNumber in selectedNumbers
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (checked) selectedNumbers.remove(contact.normalizedNumber)
                                    else selectedNumbers.add(contact.normalizedNumber)
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    if (checked) selectedNumbers.remove(contact.normalizedNumber)
                                    else selectedNumbers.add(contact.normalizedNumber)
                                }
                            )
                            Column {
                                Text(contact.displayName, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    contact.phoneNumber,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val chosen = contacts.filter { it.normalizedNumber in selectedNumbers }
                        .distinctBy { it.normalizedNumber }
                    onCreate(groupTitle, chosen)
                },
                enabled = groupTitle.isNotBlank() && selectedNumbers.isNotEmpty()
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Create Group")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
