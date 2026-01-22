package com.nulltrack.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nulltrack.ui.components.MoodSlider
import com.nulltrack.ui.components.RecordingIndicator
import com.nulltrack.ui.components.MedReminderCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    currentMoodValue: Int?,
    onMoodValueChange: (Int) -> Unit,
    onSaveMood: () -> Unit,
    isRecording: Boolean,
    talkEventCount: Int,
    onToggleRecording: () -> Unit,
    pendingMedications: List<PendingMedication>,
    onMedTaken: (Long) -> Unit,
    onMedSkipped: (Long) -> Unit,
    onNavigateToHistory: () -> Unit,
    onNavigateToMedications: () -> Unit,
    modifier: Modifier = Modifier
) {
    var moodValue by remember { mutableIntStateOf(currentMoodValue ?: 0) }
    var hasUnsavedChanges by remember { mutableStateOf(currentMoodValue == null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { 
                    Text(
                        "NullTrack",
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    IconButton(onClick = onNavigateToHistory) {
                        Icon(Icons.Default.History, contentDescription = "History")
                    }
                    IconButton(onClick = onNavigateToMedications) {
                        Icon(Icons.Default.Medication, contentDescription = "Medications")
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // Mood Entry Section
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "How are you feeling?",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (currentMoodValue != null) {
                            AssistChip(
                                onClick = { },
                                label = { Text("Logged today") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        }
                    }

                    MoodSlider(
                        value = moodValue,
                        onValueChange = { 
                            moodValue = it
                            hasUnsavedChanges = true
                            onMoodValueChange(it)
                        }
                    )

                    Button(
                        onClick = {
                            onSaveMood()
                            hasUnsavedChanges = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = hasUnsavedChanges
                    ) {
                        Icon(
                            if (currentMoodValue != null) Icons.Default.Edit else Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (currentMoodValue != null) "Update Today's Mood" else "Log Today's Mood")
                    }
                }
            }

            // Sleep Recording Section
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "Sleep Recording",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )

                    RecordingIndicator(
                        isRecording = isRecording,
                        talkEventCount = talkEventCount,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = onToggleRecording,
                        modifier = Modifier.fillMaxWidth(),
                        colors = if (isRecording) {
                            ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error
                            )
                        } else {
                            ButtonDefaults.buttonColors()
                        }
                    ) {
                        Icon(
                            if (isRecording) Icons.Default.Stop else Icons.Default.Nightlight,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isRecording) "Stop Recording" else "Start Sleep Recording")
                    }
                }
            }

            // Medication Reminders Section
            if (pendingMedications.isNotEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Medications",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            TextButton(onClick = onNavigateToMedications) {
                                Text("Manage")
                            }
                        }

                        pendingMedications.forEach { med ->
                            MedReminderCard(
                                medicationName = med.name,
                                dosage = med.dosage,
                                scheduledTime = med.scheduledTime,
                                isPending = true,
                                onTaken = { onMedTaken(med.id) },
                                onSkipped = { onMedSkipped(med.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Data class for pending medication display
 */
data class PendingMedication(
    val id: Long,
    val name: String,
    val dosage: String?,
    val scheduledTime: String
)
