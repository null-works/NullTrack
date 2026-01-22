package com.nulltrack.data.repository

import com.nulltrack.data.database.dao.MedicationDao
import com.nulltrack.data.database.dao.MoodDao
import com.nulltrack.data.database.dao.SleepDao
import com.nulltrack.data.database.entity.*
import kotlinx.coroutines.flow.Flow

class NullTrackRepository(
    private val moodDao: MoodDao,
    private val sleepDao: SleepDao,
    private val medicationDao: MedicationDao
) {
    // ==================== MOOD ====================
    
    val allMoodEntries: Flow<List<MoodEntry>> = moodDao.getAllEntries()

    suspend fun insertMood(entry: MoodEntry): Long = moodDao.insert(entry)
    
    suspend fun updateMood(entry: MoodEntry) = moodDao.update(entry)
    
    suspend fun deleteMood(entry: MoodEntry) = moodDao.delete(entry)
    
    suspend fun getMostRecentMood(): MoodEntry? = moodDao.getMostRecent()
    
    suspend fun getMoodForToday(): MoodEntry? = moodDao.getEntryForDay(System.currentTimeMillis())
    
    fun getMoodEntriesInRange(startTime: Long, endTime: Long): Flow<List<MoodEntry>> =
        moodDao.getEntriesInRange(startTime, endTime)

    // ==================== SLEEP ====================
    
    val allSleepSessions: Flow<List<SleepSession>> = sleepDao.getAllSessions()

    suspend fun startSleepSession(): Long {
        val session = SleepSession(
            startTime = System.currentTimeMillis(),
            isActive = true
        )
        return sleepDao.insertSession(session)
    }

    suspend fun stopSleepSession(sessionId: Long) {
        sleepDao.endSession(sessionId, System.currentTimeMillis())
    }

    suspend fun getActiveSession(): SleepSession? = sleepDao.getActiveSession()

    suspend fun addSleepRecording(
        sessionId: Long,
        durationMs: Long,
        filePath: String,
        amplitudePeak: Float? = null
    ): Long {
        sleepDao.incrementTalkCount(sessionId)
        return sleepDao.insertRecording(
            SleepRecording(
                sessionId = sessionId,
                timestamp = System.currentTimeMillis(),
                durationMs = durationMs,
                filePath = filePath,
                amplitudePeak = amplitudePeak
            )
        )
    }

    fun getRecordingsForSession(sessionId: Long): Flow<List<SleepRecording>> =
        sleepDao.getRecordingsForSession(sessionId)

    fun getSleepSessionsInRange(startTime: Long, endTime: Long): Flow<List<SleepSession>> =
        sleepDao.getSessionsInRange(startTime, endTime)

    // ==================== MEDICATIONS ====================
    
    val activeMedications: Flow<List<Medication>> = medicationDao.getActiveMedications()
    
    val allMedications: Flow<List<Medication>> = medicationDao.getAllMedications()

    suspend fun addMedication(name: String, dosage: String?, reminderTimes: List<String>): Long {
        return medicationDao.insert(
            Medication(
                name = name,
                dosage = dosage,
                reminderTimes = reminderTimes.joinToString(",")
            )
        )
    }

    suspend fun updateMedication(medication: Medication) = medicationDao.update(medication)
    
    suspend fun deleteMedication(medication: Medication) = medicationDao.delete(medication)
    
    suspend fun getMedicationById(id: Long): Medication? = medicationDao.getById(id)

    // Med logging
    suspend fun logMedTaken(medicationId: Long, scheduledTime: Long): Long {
        return medicationDao.insertLog(
            MedLog(
                medicationId = medicationId,
                scheduledTime = scheduledTime,
                takenTime = System.currentTimeMillis()
            )
        )
    }

    suspend fun logMedSkipped(medicationId: Long, scheduledTime: Long): Long {
        return medicationDao.insertLog(
            MedLog(
                medicationId = medicationId,
                scheduledTime = scheduledTime,
                skipped = true
            )
        )
    }

    suspend fun markMedAsTaken(logId: Long) {
        medicationDao.getLogById(logId)?.let { log ->
            medicationDao.updateLog(log.copy(takenTime = System.currentTimeMillis(), skipped = false))
        }
    }

    fun getMedLogsInRange(startTime: Long, endTime: Long): Flow<List<MedLog>> =
        medicationDao.getLogsInRange(startTime, endTime)
}
