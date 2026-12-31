package com.vinodbala.callmanager.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileConfigDao {
    @Query("SELECT * FROM profile_configs ORDER BY priority ASC")
    fun observeAll(): Flow<List<ProfileConfigEntity>>

    @Query("SELECT * FROM profile_configs ORDER BY priority ASC")
    suspend fun getAll(): List<ProfileConfigEntity>

    @Query("SELECT * FROM profile_configs WHERE profileType = :profileType LIMIT 1")
    suspend fun getByType(profileType: String): ProfileConfigEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(configs: List<ProfileConfigEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(config: ProfileConfigEntity)

    @Query("SELECT COUNT(*) FROM profile_configs")
    suspend fun count(): Int
}

@Dao
interface VoiceNoteDao {
    @Query("SELECT * FROM voice_notes ORDER BY slotNumber ASC, id ASC")
    fun observeAll(): Flow<List<VoiceNoteEntity>>

    @Query("SELECT * FROM voice_notes ORDER BY slotNumber ASC, id ASC")
    suspend fun getAll(): List<VoiceNoteEntity>

    @Query("SELECT * FROM voice_notes WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): VoiceNoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(note: VoiceNoteEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(notes: List<VoiceNoteEntity>)

    @Update
    suspend fun update(note: VoiceNoteEntity)

    @Query("DELETE FROM voice_notes WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM voice_notes")
    suspend fun count(): Int

    @Query("SELECT COALESCE(MAX(slotNumber), 0) FROM voice_notes")
    suspend fun maxSlotNumber(): Int
}

@Dao
interface BlacklistRuleDao {
    @Query("SELECT * FROM blacklist_rules ORDER BY profileType ASC, createdAt DESC")
    fun observeAllRules(): Flow<List<BlacklistRuleEntity>>

    @Query("SELECT * FROM blacklist_rules WHERE profileType = :profileType ORDER BY createdAt DESC")
    fun observeRulesForProfile(profileType: String): Flow<List<BlacklistRuleEntity>>

    @Query("SELECT * FROM blacklist_rules WHERE profileType = :profileType AND isEnabled = 1")
    suspend fun getEnabledRulesForProfile(profileType: String): List<BlacklistRuleEntity>

    @Query("SELECT * FROM blacklist_rules WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): BlacklistRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: BlacklistRuleEntity): Long

    @Update
    suspend fun update(rule: BlacklistRuleEntity)

    @Query("DELETE FROM blacklist_rules WHERE id = :ruleId")
    suspend fun deleteById(ruleId: Long)

    @Query("SELECT * FROM group_members")
    fun observeAllMembers(): Flow<List<GroupMemberEntity>>

    @Query("SELECT * FROM group_members WHERE ruleId = :ruleId ORDER BY displayName ASC")
    fun observeMembersForRule(ruleId: Long): Flow<List<GroupMemberEntity>>

    @Query("SELECT * FROM group_members WHERE ruleId = :ruleId")
    suspend fun getMembersForRule(ruleId: Long): List<GroupMemberEntity>

    @Query("SELECT * FROM group_members WHERE ruleId IN (:ruleIds)")
    suspend fun getMembersForRules(ruleIds: List<Long>): List<GroupMemberEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMembers(members: List<GroupMemberEntity>)

    @Query("DELETE FROM group_members WHERE ruleId = :ruleId")
    suspend fun deleteMembersForRule(ruleId: Long)

    @Transaction
    suspend fun replaceMembersForRule(ruleId: Long, members: List<GroupMemberEntity>) {
        deleteMembersForRule(ruleId)
        if (members.isNotEmpty()) {
            insertMembers(members)
        }
    }
}

@Dao
interface VoicemailDao {
    @Query("SELECT * FROM voicemails ORDER BY createdAt DESC, id DESC")
    fun observeAllNewestFirst(): Flow<List<VoicemailEntity>>

    @Query("SELECT COUNT(*) FROM voicemails")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM voicemails ORDER BY createdAt ASC, id ASC")
    suspend fun getAllOldestFirst(): List<VoicemailEntity>

    @Query("SELECT * FROM voicemails WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): VoicemailEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(voicemail: VoicemailEntity): Long

    @Query("UPDATE voicemails SET isRead = 1 WHERE id = :id")
    suspend fun markAsRead(id: Long)

    @Query("DELETE FROM voicemails WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM voicemails WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)
}

@Dao
interface ScreeningLogDao {
    @Query("SELECT * FROM screening_logs ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<ScreeningLogEntity>>

    @Insert
    suspend fun insert(log: ScreeningLogEntity): Long

    @Query("DELETE FROM screening_logs")
    suspend fun clearAll()
}
