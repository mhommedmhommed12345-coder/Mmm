package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.PrayerType

fun prayerIcon(prayer: PrayerType): ImageVector = when (prayer) {
    PrayerType.FAJR -> Icons.Filled.WbTwilight
    PrayerType.DHUHR -> Icons.Filled.WbSunny
    PrayerType.ASR -> Icons.Filled.WbSunny
    PrayerType.MAGHRIB -> Icons.Filled.NightsStay
    PrayerType.ISHA -> Icons.Filled.Bedtime
}

@Composable
fun MinuteStepperControl(
    valueText: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    decrementEnabled: Boolean = true,
    incrementEnabled: Boolean = true,
    decrementTag: String,
    incrementTag: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilledTonalIconButton(
            onClick = onDecrement,
            enabled = decrementEnabled,
            modifier = Modifier
                .size(48.dp)
                .testTag(decrementTag),
        ) {
            Icon(
                imageVector = Icons.Filled.Remove,
                contentDescription = "إنقاص",
            )
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        ) {
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }

        FilledTonalIconButton(
            onClick = onIncrement,
            enabled = incrementEnabled,
            modifier = Modifier
                .size(48.dp)
                .testTag(incrementTag),
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = "زيادة",
            )
        }
    }
}
