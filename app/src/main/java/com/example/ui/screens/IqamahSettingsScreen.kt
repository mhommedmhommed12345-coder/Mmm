package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.PrayerRuleConfig
import com.example.domain.model.PrayerType
import com.example.ui.KhushooUiState
import com.example.ui.components.MinuteStepperControl
import com.example.ui.components.prayerIcon
import com.example.ui.util.ArabicDateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IqamahSettingsScreen(
    uiState: KhushooUiState,
    onUpdateIqamah: (PrayerType, Int) -> Unit,
    onApplyToAll: (Int) -> Unit,
) {
    val tzId = uiState.settings.location.timeZoneId
    val entryMap = uiState.todayEntries.associateBy { it.prayerType }
    val quickPresets = listOf(10, 15, 20, 25, 30)

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "iqamah_header") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "إعدادات الإقامة لكل صلاة",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text(
                            text = "تُحسب فترة الصامت تلقائياً بناءً على وقت الإقامة. الإعداد الافتراضي هو 30 دقيقة بعد الأذان، ويمكنك تخصيص كل صلاة على حدة.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            onClick = { onApplyToAll(PrayerRuleConfig.DEFAULT_IQAMAH_MINUTES) },
                            modifier = Modifier.testTag("iqamah_reset_default_all_button"),
                        ) {
                            Text("تعيين 30 دقيقة للجميع (الافتراضي)")
                        }
                    }
                }
            }

            items(PrayerType.entries, key = { it.key }) { prayer ->
                val rule = uiState.settings.ruleFor(prayer)
                val todayEntry = entryMap[prayer]

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = prayerIcon(prayer),
                                    contentDescription = prayer.arabicName,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Column {
                                    Text(
                                        text = "صلاة ${prayer.arabicName}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    if (todayEntry != null) {
                                        Text(
                                            text = "الأذان ${ArabicDateTimeFormatter.formatTime12h(todayEntry.adhanMillis, tzId)} ← الإقامة ${
                                                ArabicDateTimeFormatter.formatTime12h(todayEntry.iqamahMillis, tzId)
                                            }",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }

                            MinuteStepperControl(
                                valueText = "${rule.iqamahMinutesAfterAdhan} د",
                                onDecrement = { onUpdateIqamah(prayer, rule.iqamahMinutesAfterAdhan - 1) },
                                onIncrement = { onUpdateIqamah(prayer, rule.iqamahMinutesAfterAdhan + 1) },
                                decrementEnabled = rule.iqamahMinutesAfterAdhan > 0,
                                incrementEnabled = rule.iqamahMinutesAfterAdhan < 120,
                                decrementTag = "iqamah_dec_${prayer.key}",
                                incrementTag = "iqamah_inc_${prayer.key}",
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            quickPresets.forEach { preset ->
                                FilterChip(
                                    selected = rule.iqamahMinutesAfterAdhan == preset,
                                    onClick = { onUpdateIqamah(prayer, preset) },
                                    label = { Text("$preset د") },
                                    modifier = Modifier.testTag("iqamah_preset_${prayer.key}_$preset"),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
