package com.nulltrack.data.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Mood entry with scale from -5 (Depressed) to 0 (Neutral) to +5 (Manic)
 */
@Entity(tableName = "mood_entries")
data class MoodEntry(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val value: Int, // -5 to +5
    val notes: String? = null
)

/**
 * A sleep recording session (manual start/stop)
 */
@Entity(tableName = "sleep_sessions")
data class SleepSession(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val startTime: Long,
    val endTime: Long? = null,
    val talkEventCount: Int = 0,
    val isActive: Boolean = true
)

/**
 * Individual audio clip captured during a sleep session
 */
@Entity(
    tableName = "sleep_recordings",
    foreignKeys = [
        ForeignKey(
            entity = SleepSession::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class SleepRecording(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val sessionId: Long,
    val timestamp: Long,
    val durationMs: Long,
    val filePath: String,
    val amplitudePeak: Float? = null // optional metadata
)

/**
 * A medication with configurable reminder times
 */
@Entity(tableName = "medications")
data class Medication(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val dosage: String? = null,
    val reminderTimes: String, // Stored as comma-separated "HH:mm" values, e.g., "08:00,20:00"
    val isActive: Boolean = true
)

/**
 * Log entry for when a medication reminder fired and whether it was taken
 */
@Entity(
    tableName = "med_logs",
    foreignKeys = [
        ForeignKey(
            entity = Medication::class,
            parentColumns = ["id"],
            childColumns = ["medicationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("medicationId")]
)
data class MedLog(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val medicationId: Long,
    val scheduledTime: Long,
    val takenTime: Long? = null,
    val skipped: Boolean = false
)
