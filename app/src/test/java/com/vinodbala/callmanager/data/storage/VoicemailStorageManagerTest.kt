package com.vinodbala.callmanager.data.storage

import com.vinodbala.callmanager.data.db.VoicemailDao
import com.vinodbala.callmanager.data.db.VoicemailEntity
import com.vinodbala.callmanager.model.ProfileType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class VoicemailStorageManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class FakeVoicemailDao : VoicemailDao {
        private val items = mutableListOf<VoicemailEntity>()
        private val flow = MutableStateFlow<List<VoicemailEntity>>(emptyList())
        private var nextId = 1L

        override fun observeAllNewestFirst(): Flow<List<VoicemailEntity>> =
            flow.map { list -> list.sortedWith(compareByDescending<VoicemailEntity> { it.createdAt }.thenByDescending { it.id }) }

        override fun observeCount(): Flow<Int> = flow.map { it.size }

        override suspend fun getAllOldestFirst(): List<VoicemailEntity> =
            items.sortedWith(compareBy<VoicemailEntity> { it.createdAt }.thenBy { it.id })

        override suspend fun getById(id: Long): VoicemailEntity? = items.firstOrNull { it.id == id }

        override suspend fun insert(voicemail: VoicemailEntity): Long {
            val id = nextId++
            items.add(voicemail.copy(id = id))
            flow.value = items.toList()
            return id
        }

        override suspend fun markAsRead(id: Long) {
            val idx = items.indexOfFirst { it.id == id }
            if (idx >= 0) {
                items[idx] = items[idx].copy(isRead = true)
                flow.value = items.toList()
            }
        }

        override suspend fun deleteById(id: Long) {
            items.removeAll { it.id == id }
            flow.value = items.toList()
        }

        override suspend fun deleteByIds(ids: List<Long>) {
            val idSet = ids.toSet()
            items.removeAll { it.id in idSet }
            flow.value = items.toList()
        }
    }

    @Test
    fun `saving 11th voicemail evicts oldest message from both DB and disk`() = runTest {
        val dir = tempFolder.newFolder("voicemails")
        val dao = FakeVoicemailDao()
        val manager = VoicemailStorageManager(dao, dir)

        val files = mutableListOf<File>()
        for (i in 1..11) {
            val f = File(dir, "vm_$i.m4a").apply { writeText("audio_$i") }
            files.add(f)
            val result = manager.saveVoicemailWithFifoLimit(
                callerNumber = "+9100000000$i",
                callerName = "Caller $i",
                profileType = ProfileType.HOME,
                ruleName = "Group",
                file = f,
                durationMs = 150_000L, // > 2 min should clamp to 120_000L
                createdAt = 1000L * i,
                endedByMaxDurationCap = true
            )
            if (i <= 10) {
                assertEquals(i, result.totalRetained)
                assertEquals(0, result.evictedOldestCount)
            } else {
                assertEquals(10, result.totalRetained)
                assertEquals(1, result.evictedOldestCount)
            }
        }

        val remaining = dao.getAllOldestFirst()
        assertEquals(10, remaining.size)
        assertEquals("Caller 2", remaining.first().callerName)
        assertEquals("Caller 11", remaining.last().callerName)
        assertEquals(VoicemailStorageManager.MAX_VOICEMAIL_DURATION_MS, remaining.last().durationMs)

        // Oldest file (vm_1.m4a) must be deleted from disk, while vm_2..vm_11 exist
        assertFalse(files[0].exists())
        for (idx in 1..10) {
            assertTrue(files[idx].exists())
        }
    }
}
