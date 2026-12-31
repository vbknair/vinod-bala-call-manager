package com.vinodbala.callmanager.data.contacts

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.vinodbala.callmanager.data.db.GroupMemberEntity
import com.vinodbala.callmanager.model.ContactsLoadStatus
import com.vinodbala.callmanager.model.ContactsSnapshot
import com.vinodbala.callmanager.model.DeviceContact
import com.vinodbala.callmanager.model.DeviceContactGroup
import com.vinodbala.callmanager.model.RecentCallDirection
import com.vinodbala.callmanager.model.RecentCallEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ContactLookupResult(
    val isSavedContact: Boolean,
    val displayName: String?
)

class ContactsRepository(private val context: Context) {

    fun hasReadContactsPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasReadCallLogPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun loadRecentCallLog(limit: Int = 60): List<RecentCallEntry> = withContext(Dispatchers.IO) {
        if (!hasReadCallLogPermission()) return@withContext emptyList()
        val resolver = context.contentResolver
        val entries = mutableListOf<RecentCallEntry>()
        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION
        )
        runCatching {
            resolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                null,
                null,
                "${CallLog.Calls.DATE} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(CallLog.Calls._ID)
                val numIdx = cursor.getColumnIndex(CallLog.Calls.NUMBER)
                val nameIdx = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
                val typeIdx = cursor.getColumnIndex(CallLog.Calls.TYPE)
                val dateIdx = cursor.getColumnIndex(CallLog.Calls.DATE)
                val durIdx = cursor.getColumnIndex(CallLog.Calls.DURATION)

                while (cursor.moveToNext() && entries.size < limit) {
                    val id = if (idIdx >= 0) cursor.getLong(idIdx) else entries.size.toLong()
                    val number = if (numIdx >= 0) cursor.getString(numIdx).orEmpty() else ""
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                    val rawType = if (typeIdx >= 0) cursor.getInt(typeIdx) else CallLog.Calls.INCOMING_TYPE
                    val date = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
                    val duration = if (durIdx >= 0) cursor.getLong(durIdx) else 0L

                    val direction = when (rawType) {
                        CallLog.Calls.OUTGOING_TYPE -> RecentCallDirection.OUTGOING
                        CallLog.Calls.MISSED_TYPE -> RecentCallDirection.MISSED
                        CallLog.Calls.REJECTED_TYPE, CallLog.Calls.BLOCKED_TYPE -> RecentCallDirection.REJECTED
                        else -> RecentCallDirection.INCOMING
                    }

                    entries.add(
                        RecentCallEntry(
                            id = id,
                            number = number.ifBlank { "Private / Unknown" },
                            cachedName = name?.takeIf { it.isNotBlank() },
                            direction = direction,
                            timestampMs = date,
                            durationSeconds = duration
                        )
                    )
                }
            }
        }
        entries
    }

    suspend fun loadContactsSnapshot(): ContactsSnapshot = withContext(Dispatchers.IO) {
        if (!hasReadContactsPermission()) {
            return@withContext ContactsSnapshot(
                status = ContactsLoadStatus.PERMISSION_MISSING,
                groups = emptyList(),
                contacts = emptyList(),
                diagnosticMessage = "READ_CONTACTS permission is required to read Contact Groups and individual contacts."
            )
        }

        val resolver = context.contentResolver
        val contacts = queryAllPhoneContacts(resolver)
        val groupsResult = runCatching { queryContactGroups(resolver) }

        val groups = groupsResult.getOrElse { emptyList() }
        val status = if (groups.isEmpty()) {
            ContactsLoadStatus.GROUPS_RESTRICTED_OR_EMPTY_FALLBACK
        } else {
            ContactsLoadStatus.READY_WITH_GROUPS
        }

        val diagnostic = when {
            groupsResult.isFailure ->
                "ContactsProvider Groups query was restricted (${groupsResult.exceptionOrNull()?.message}). Individual contact & custom local group fallback is active."
            groups.isEmpty() ->
                "No visible ContactsProvider groups returned by Samsung/Android Contacts. Use Individual Contact Picker or Custom Local Groups below."
            else ->
                "Loaded ${groups.size} contact group(s) and ${contacts.size} phone contact(s)."
        }

        ContactsSnapshot(
            status = status,
            groups = groups,
            contacts = contacts,
            diagnosticMessage = diagnostic
        )
    }

    suspend fun loadMembersForSystemGroup(
        groupId: String,
        ruleId: Long
    ): List<GroupMemberEntity> = withContext(Dispatchers.IO) {
        if (!hasReadContactsPermission()) return@withContext emptyList()
        val resolver = context.contentResolver

        val contactIds = mutableSetOf<String>()
        val membershipProjection = arrayOf(
            ContactsContract.Data.CONTACT_ID
        )
        val membershipSelection =
            "${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.CommonDataKinds.GroupMembership.GROUP_ROW_ID} = ?"
        val membershipArgs = arrayOf(
            ContactsContract.CommonDataKinds.GroupMembership.CONTENT_ITEM_TYPE,
            groupId
        )

        runCatching {
            resolver.query(
                ContactsContract.Data.CONTENT_URI,
                membershipProjection,
                membershipSelection,
                membershipArgs,
                null
            )?.use { cursor ->
                val contactIdIdx = cursor.getColumnIndex(ContactsContract.Data.CONTACT_ID)
                while (cursor.moveToNext()) {
                    if (contactIdIdx >= 0) {
                        cursor.getString(contactIdIdx)?.let { contactIds.add(it) }
                    }
                }
            }
        }

        if (contactIds.isEmpty()) return@withContext emptyList()

        val allContacts = queryAllPhoneContacts(resolver)
        val seenNumbers = mutableSetOf<String>()
        val members = mutableListOf<GroupMemberEntity>()

        for (contact in allContacts) {
            if (contact.contactId in contactIds && contact.normalizedNumber.isNotEmpty()) {
                val key = PhoneNumberNormalizer.matchKey(contact.normalizedNumber)
                if (seenNumbers.add("${contact.contactId}:$key")) {
                    members.add(
                        GroupMemberEntity(
                            ruleId = ruleId,
                            contactId = contact.contactId,
                            displayName = contact.displayName,
                            phoneNumber = contact.phoneNumber,
                            normalizedNumber = contact.normalizedNumber
                        )
                    )
                }
            }
        }
        members
    }

    suspend fun lookupCallerInContacts(rawNumber: String): ContactLookupResult = withContext(Dispatchers.IO) {
        if (!hasReadContactsPermission() || rawNumber.isBlank()) {
            return@withContext ContactLookupResult(isSavedContact = false, displayName = null)
        }
        val resolver = context.contentResolver
        val lookupUri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(rawNumber)
        )
        val projection = arrayOf(
            ContactsContract.PhoneLookup.DISPLAY_NAME,
            ContactsContract.PhoneLookup.NUMBER
        )
        return@withContext runCatching {
            resolver.query(lookupUri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(ContactsContract.PhoneLookup.DISPLAY_NAME)
                    val displayName = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                    ContactLookupResult(isSavedContact = true, displayName = displayName)
                } else {
                    ContactLookupResult(isSavedContact = false, displayName = null)
                }
            } ?: ContactLookupResult(isSavedContact = false, displayName = null)
        }.getOrElse {
            ContactLookupResult(isSavedContact = false, displayName = null)
        }
    }

    private fun queryContactGroups(resolver: ContentResolver): List<DeviceContactGroup> {
        val groups = mutableListOf<DeviceContactGroup>()
        val projection = arrayOf(
            ContactsContract.Groups._ID,
            ContactsContract.Groups.TITLE,
            ContactsContract.Groups.ACCOUNT_NAME,
            ContactsContract.Groups.ACCOUNT_TYPE,
            ContactsContract.Groups.SUMMARY_COUNT
        )
        val selection = "${ContactsContract.Groups.DELETED} = 0"
        resolver.query(
            ContactsContract.Groups.CONTENT_SUMMARY_URI,
            projection,
            selection,
            null,
            "${ContactsContract.Groups.TITLE} COLLATE NOCASE ASC"
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndex(ContactsContract.Groups._ID)
            val titleIdx = cursor.getColumnIndex(ContactsContract.Groups.TITLE)
            val acctNameIdx = cursor.getColumnIndex(ContactsContract.Groups.ACCOUNT_NAME)
            val acctTypeIdx = cursor.getColumnIndex(ContactsContract.Groups.ACCOUNT_TYPE)
            val countIdx = cursor.getColumnIndex(ContactsContract.Groups.SUMMARY_COUNT)

            while (cursor.moveToNext()) {
                val id = if (idIdx >= 0) cursor.getString(idIdx) else null
                val title = if (titleIdx >= 0) cursor.getString(titleIdx) else null
                if (!id.isNullOrBlank() && !title.isNullOrBlank()) {
                    groups.add(
                        DeviceContactGroup(
                            groupId = id,
                            title = title,
                            accountName = if (acctNameIdx >= 0) cursor.getString(acctNameIdx) else null,
                            accountType = if (acctTypeIdx >= 0) cursor.getString(acctTypeIdx) else null,
                            memberCount = if (countIdx >= 0) cursor.getInt(countIdx) else 0,
                            isAppLocalFallback = false
                        )
                    )
                }
            }
        }
        return groups
    }

    private fun queryAllPhoneContacts(resolver: ContentResolver): List<DeviceContact> {
        val result = mutableListOf<DeviceContact>()
        val seen = mutableSetOf<String>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        runCatching {
            resolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} COLLATE NOCASE ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext()) {
                    val contactId = if (idIdx >= 0) cursor.getString(idIdx) ?: "" else ""
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx) ?: "Unnamed" else "Unnamed"
                    val number = if (numIdx >= 0) cursor.getString(numIdx) ?: "" else ""
                    val normalized = PhoneNumberNormalizer.normalize(number)
                    if (normalized.isNotEmpty() && seen.add("$contactId:$normalized")) {
                        result.add(
                            DeviceContact(
                                contactId = contactId,
                                displayName = name,
                                phoneNumber = number,
                                normalizedNumber = normalized
                            )
                        )
                    }
                }
            }
        }
        return result
    }
}
