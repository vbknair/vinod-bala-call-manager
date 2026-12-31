package com.vinodbala.callmanager.engine

import com.vinodbala.callmanager.data.contacts.PhoneNumberNormalizer
import com.vinodbala.callmanager.model.PendingScreenedCallInfo
import java.util.concurrent.ConcurrentHashMap

/**
 * Coordinates handoff between CallScreeningService and InCallService when the app holds ROLE_DIALER
 * and needs to answer an incoming call to play a Voice Note and/or record up to 2 minutes of voicemail.
 */
object PendingCallRegistry {
    private const val ENTRY_TTL_MS = 45_000L
    private val pendingByKey = ConcurrentHashMap<String, PendingScreenedCallInfo>()

    fun put(info: PendingScreenedCallInfo) {
        purgeExpired()
        val key = PhoneNumberNormalizer.matchKey(info.normalizedNumber)
            .ifEmpty { info.normalizedNumber }
        if (key.isNotEmpty()) {
            pendingByKey[key] = info
        }
    }

    fun consumeForNumber(rawOrNormalizedNumber: String?): PendingScreenedCallInfo? {
        purgeExpired()
        val key = PhoneNumberNormalizer.matchKey(rawOrNormalizedNumber)
        if (key.isEmpty()) return null
        return pendingByKey.remove(key)
    }

    private fun purgeExpired() {
        val now = System.currentTimeMillis()
        val iterator = pendingByKey.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (now - entry.value.createdAtMs > ENTRY_TTL_MS) {
                iterator.remove()
            }
        }
    }
}
