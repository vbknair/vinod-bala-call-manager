package com.vinodbala.callmanager.model

data class DeviceContactGroup(
    val groupId: String,
    val title: String,
    val accountName: String?,
    val accountType: String?,
    val memberCount: Int,
    val isAppLocalFallback: Boolean = false
)

data class DeviceContact(
    val contactId: String,
    val displayName: String,
    val phoneNumber: String,
    val normalizedNumber: String
)

enum class ContactsLoadStatus {
    READY_WITH_GROUPS,
    GROUPS_RESTRICTED_OR_EMPTY_FALLBACK,
    PERMISSION_MISSING
}

data class ContactsSnapshot(
    val status: ContactsLoadStatus,
    val groups: List<DeviceContactGroup>,
    val contacts: List<DeviceContact>,
    val diagnosticMessage: String
)
