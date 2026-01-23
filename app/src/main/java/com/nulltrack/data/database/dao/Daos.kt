package com.nulltrack.data.database.dao

import androidx.room.*
import com.nulltrack.data.database.entity.*
import kotlinx.coroutines.flow.Flow

@Dao
interface MoodDao {
    @Insert
    suspend fun insert(entry: MoodEntry): Long

    @Update
    suspend fun update(entry: MoodEntry)

    @Delete
    suspend fun delete(entry: MoodEntry)

    @Query("SELECT * FROM mood_entries ORDER BY timestamp DESC")
    fun getAllEntries(): Flow<List<MoodEntry>>

    @Query("SELECT * FROM mood_entries WHERE timestamp >= :startTime AND timestamp <= :endTime ORDER BY timestamp DESC")
    fun getEntriesInRange(startTime: Long, endTime: Long): Flow<List<MoodEntry>>

    @Query("SELECT * FROM mood_entries WHERE id = :id")
    suspend fun getById(id: Long): MoodEntry?

    @Query("SELECT * FROM mood_entries ORDER BY timestamp DESC LIMIT 1")
    suspend fun getMostRecent(): MoodEntry?

    @Query("SELECT * FROM mood_entries WHERE date(timestamp/1000, 'unixepoch', 'localtime') = date(:timestamp/1000, 'unixepoch', 'localtime')")
    suspend fun getEntryForDay(timestamp: Long): MoodEntry?
}

@Dao
interface SleepDao {
    @Insert
    suspend fun insertSession(session: SleepSession): Long

    @Update
    suspend fun updateSession(session: SleepSession)

    @Delete
    suspend fun deleteSession(session: SleepSession)

    @Insert
    suspend fun insertRecording(recording: SleepRecording): Long

    @Query("SELECT * FROM sleep_sessions ORDER BY startTime DESC")
    fun getAllSessions(): Flow<List<SleepSession>>

    @Query("SELECT * FROM sleep_sessions WHERE isActive = 1 LIMIT 1")
    suspend fun getActiveSession(): SleepSession?

    @Query("SELECT * FROM sleep_sessions WHERE id = :id")
    suspend fun getSessionById(id: Long): SleepSession?

    @Query("SELECT * FROM sleep_recordings WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    fun getRecordingsForSession(sessionId: Long): Flow<List<SleepRecording>>

    @Query("SELECT * FROM sleep_sessions WHERE startTime >= :startTime AND startTime <= :endTime ORDER BY startTime DESC")
    fun getSessionsInRange(startTime: Long, endTime: Long): Flow<List<SleepSession>>

    @Query("UPDATE sleep_sessions SET talkEventCount = talkEventCount + 1 WHERE id = :sessionId")
    suspend fun incrementTalkCount(sessionId: Long)

    @Query("UPDATE sleep_sessions SET endTime = :endTime, isActive = 0 WHERE id = :sessionId")
    suspend fun endSession(sessionId: Long, endTime: Long)
}

@Dao
interface MedicationDao {
    @Insert
    suspend fun insert(medication: Medication): Long

    @Update
    suspend fun update(medication: Medication)

    @Delete
    suspend fun delete(medication: Medication)

    @Query("SELECT * FROM medications WHERE isActive = 1 ORDER BY name ASC")
    fun getActiveMedications(): Flow<List<Medication>>

    @Query("SELECT * FROM medications ORDER BY name ASC")
    fun getAllMedications(): Flow<List<Medication>>

    @Query("SELECT * FROM medications WHERE id = :id")
    suspend fun getById(id: Long): Medication?

    // Med logging
    @Insert
    suspend fun insertLog(log: MedLog): Long

    @Update
    suspend fun updateLog(log: MedLog)

    @Query("SELECT * FROM med_logs WHERE medicationId = :medicationId ORDER BY scheduledTime DESC")
    fun getLogsForMedication(medicationId: Long): Flow<List<MedLog>>

    @Query("SELECT * FROM med_logs WHERE scheduledTime >= :startTime AND scheduledTime <= :endTime ORDER BY scheduledTime DESC")
    fun getLogsInRange(startTime: Long, endTime: Long): Flow<List<MedLog>>

    @Query("SELECT * FROM med_logs WHERE id = :id")
    suspend fun getLogById(id: Long): MedLog?

    @Query("""
        SELECT * FROM med_logs 
        WHERE medicationId = :medicationId 
        AND date(scheduledTime/1000, 'unixepoch', 'localtime') = date(:timestamp/1000, 'unixepoch', 'localtime')
        AND takenTime IS NULL AND skipped = 0
        LIMIT 1
    """)
    suspend fun getPendingLogForToday(medicationId: Long, timestamp: Long): MedLog?
}
