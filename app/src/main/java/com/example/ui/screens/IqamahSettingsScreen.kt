package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.PrayerRuleConfig
import com.example.domain.model.PrayerType
import com.example.ui.KhushooUiState
import com.example.ui.components.MinuteStepperControl
import com.example.ui.components.prayerIcon
import com.example.ui.util.ArabicDateTimeFormatter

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
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("iqamah_card_${prayer.key}"),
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
                        // Row 1: Prayer name on start + compact 2-line Adhan & live-updating Iqamah badge opposite it
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = prayerIcon(prayer),
                                        contentDescription = prayer.arabicName,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                Text(
                                    text = "صلاة ${prayer.arabicName}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            if (todayEntry != null) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                    modifier = Modifier.testTag("iqamah_times_badge_${prayer.key}"),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        horizontalAlignment = Alignment.End,
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = "الأذان ${ArabicDateTimeFormatter.formatTime12h(todayEntry.adhanMillis, tzId)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.testTag("iqamah_adhan_time_${prayer.key}"),
                                        )
                                        Text(
                                            text = "الإقامة ${ArabicDateTimeFormatter.formatTime12h(todayEntry.iqamahMillis, tzId)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.testTag("iqamah_live_time_${prayer.key}"),
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                        )

                        // Row 2: Dedicated full-width minute stepper so +/- buttons never clip
                        MinuteStepperControl(
                            valueText = "${rule.iqamahMinutesAfterAdhan} دقيقة",
                            onDecrement = { onUpdateIqamah(prayer, rule.iqamahMinutesAfterAdhan - 1) },
                            onIncrement = { onUpdateIqamah(prayer, rule.iqamahMinutesAfterAdhan + 1) },
                            decrementEnabled = rule.iqamahMinutesAfterAdhan > 0,
                            incrementEnabled = rule.iqamahMinutesAfterAdhan < 120,
                            decrementTag = "iqamah_dec_${prayer.key}",
                            incrementTag = "iqamah_inc_${prayer.key}",
                            fillWidth = true,
                        )

                        // Row 3: Single balanced row of quick presets (smooth scroll on extra-narrow screens)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            quickPresets.forEach { preset ->
                                FilterChip(
                                    selected = rule.iqamahMinutesAfterAdhan == preset,
                                    onClick = { onUpdateIqamah(prayer, preset) },
                                    label = {
                                        Text(
                                            text = "$preset د",
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    },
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
