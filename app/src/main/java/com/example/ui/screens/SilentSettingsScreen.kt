package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.PrayerType
import com.example.ui.KhushooUiState
import com.example.ui.components.MinuteStepperControl
import com.example.ui.components.prayerIcon
import com.example.ui.util.ArabicDateTimeFormatter

@Composable
fun SilentSettingsScreen(
    uiState: KhushooUiState,
    onUpdateSilentRule: (PrayerType, Boolean?, Int?, Int?) -> Unit,
    onResetDefaults: () -> Unit,
) {
    val tzId = uiState.settings.location.timeZoneId
    val entryMap = uiState.todayEntries.associateBy { it.prayerType }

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
            item(key = "silent_header") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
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
                                imageVector = Icons.Filled.DoNotDisturbOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Text(
                                text = "إعدادات الصامت لكل صلاة",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                        Text(
                            text = "يحفظ التطبيق حالة الصوت السابقة (عادي أو اهتزاز أو صامت) ويعيدها بدقة بعد انتهاء المدة، ويعالج تداخل المواعيد تلقائياً لمنع إلغاء صامت أحدث.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.9f),
                        )
                        OutlinedButton(
                            onClick = onResetDefaults,
                            modifier = Modifier.testTag("silent_reset_defaults_button"),
                        ) {
                            Text("استعادة الافتراضي (قبل الإقامة 5 د • لمدة 20 د)")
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
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = prayerIcon(prayer),
                                    contentDescription = prayer.arabicName,
                                    tint = if (rule.silentEnabled) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "صامت صلاة ${prayer.arabicName}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = if (rule.silentEnabled) "مفعّل لهذه الصلاة" else "معطّل (لا يؤثر على بقية الصلوات)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            Switch(
                                checked = rule.silentEnabled,
                                onCheckedChange = { enabled ->
                                    onUpdateSilentRule(prayer, enabled, null, null)
                                },
                                modifier = Modifier.testTag("silent_toggle_${prayer.key}"),
                            )
                        }

                        if (rule.silentEnabled) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "بدء الصامت قبل الإقامة",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "الافتراضي: 5 دقائق قبل الإقامة",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                MinuteStepperControl(
                                    valueText = "${rule.silentBeforeIqamahMinutes} دقيقة",
                                    onDecrement = {
                                        onUpdateSilentRule(prayer, null, rule.silentBeforeIqamahMinutes - 1, null)
                                    },
                                    onIncrement = {
                                        onUpdateSilentRule(prayer, null, rule.silentBeforeIqamahMinutes + 1, null)
                                    },
                                    decrementEnabled = rule.silentBeforeIqamahMinutes > 0,
                                    incrementEnabled = rule.silentBeforeIqamahMinutes < 60,
                                    decrementTag = "silent_before_dec_${prayer.key}",
                                    incrementTag = "silent_before_inc_${prayer.key}",
                                    fillWidth = true,
                                )
                            }

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "مدة استمرار الصامت",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "الافتراضي: 20 دقيقة ثم يعود الصوت",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                MinuteStepperControl(
                                    valueText = "${rule.silentDurationMinutes} دقيقة",
                                    onDecrement = {
                                        onUpdateSilentRule(prayer, null, null, rule.silentDurationMinutes - 1)
                                    },
                                    onIncrement = {
                                        onUpdateSilentRule(prayer, null, null, rule.silentDurationMinutes + 1)
                                    },
                                    decrementEnabled = rule.silentDurationMinutes > 1,
                                    incrementEnabled = rule.silentDurationMinutes < 120,
                                    decrementTag = "silent_dur_dec_${prayer.key}",
                                    incrementTag = "silent_dur_inc_${prayer.key}",
                                    fillWidth = true,
                                )
                            }

                            if (todayEntry != null) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = "موعد صامت اليوم:",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                        Text(
                                            text = "${ArabicDateTimeFormatter.formatTime12h(todayEntry.silentStartMillis, tzId)} ← ${
                                                ArabicDateTimeFormatter.formatTime12h(todayEntry.silentEndMillis, tzId)
                                            }",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
