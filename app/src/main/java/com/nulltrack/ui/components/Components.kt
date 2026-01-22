package com.nulltrack.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nulltrack.ui.theme.getMoodColor
import com.nulltrack.ui.theme.getMoodLabel
import kotlin.math.roundToInt

/**
 * Custom mood slider from -5 (Depressed) to 0 (Neutral) to +5 (Manic)
 */
@Composable
fun MoodSlider(
    value: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val moodColor by animateColorAsState(
        targetValue = getMoodColor(value),
        animationSpec = tween(300),
        label = "moodColor"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Current value display
        Text(
            text = value.let { if (it > 0) "+$it" else "$it" },
            style = MaterialTheme.typography.displayLarge,
            fontWeight = FontWeight.Bold,
            color = moodColor
        )
        
        Text(
            text = getMoodLabel(value),
            style = MaterialTheme.typography.titleMedium,
            color = moodColor
        )
        
        Spacer(modifier = Modifier.height(24.dp))

        // Slider
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.roundToInt()) },
            valueRange = -5f..5f,
            steps = 9, // 11 values, 9 steps between them
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = moodColor,
                activeTrackColor = moodColor,
                inactiveTrackColor = moodColor.copy(alpha = 0.3f)
            ),
            modifier = Modifier.fillMaxWidth()
        )

        // Scale labels
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "-5\nDepressed",
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "0\nNeutral",
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "+5\nManic",
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Pulsing recording indicator for when sleep recording is active
 */
@Composable
fun RecordingIndicator(
    isRecording: Boolean,
    talkEventCount: Int,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "recording")
    
    val alpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = EaseInOut),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )
    
    val scale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = EaseInOut),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (isRecording) Color.Red.copy(alpha = 0.1f)
                else MaterialTheme.colorScheme.surfaceVariant
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Pulsing red dot
        Box(
            modifier = Modifier
                .size(12.dp * if (isRecording) scale else 1f)
                .clip(CircleShape)
                .background(
                    if (isRecording) Color.Red.copy(alpha = alpha)
                    else MaterialTheme.colorScheme.outline
                )
        )
        
        Column {
            Text(
                text = if (isRecording) "Recording Sleep" else "Sleep Recording Off",
                style = MaterialTheme.typography.titleSmall,
                color = if (isRecording) Color.Red else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (isRecording) {
                Text(
                    text = "Talk events detected: $talkEventCount",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Medication reminder card
 */
@Composable
fun MedReminderCard(
    medicationName: String,
    dosage: String?,
    scheduledTime: String,
    isPending: Boolean,
    onTaken: () -> Unit,
    onSkipped: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isPending) 
                MaterialTheme.colorScheme.primaryContainer 
            else 
                MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = medicationName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (dosage != null) {
                    Text(
                        text = dosage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = scheduledTime,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            
            if (isPending) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onSkipped) {
                        Text("Skip")
                    }
                    Button(onClick = onTaken) {
                        Text("Taken")
                    }
                }
            }
        }
    }
}
