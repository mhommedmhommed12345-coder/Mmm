package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.NotificationsPaused
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.ComputedPrayerEntry
import com.example.ui.KhushooUiState
import com.example.ui.components.prayerIcon
import com.example.ui.theme.StatusSilentGold
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.ui.util.ArabicDateTimeFormatter

@Composable
fun HomeScreen(
    uiState: KhushooUiState,
    onToggleMasterSilent: (Boolean) -> Unit,
    onRestoreAudioManually: () -> Unit,
    onNavigateToLocation: () -> Unit,
    onNavigateToStatus: () -> Unit,
    onNavigateToSilentSettings: () -> Unit,
) {
    val tzId = uiState.settings.location.timeZoneId
    val isSilentActiveNow = uiState.audioSession.isSilentActiveByApp
    val nextPrayerPair = uiState.nextPrayer
    val remainingMillis = nextPrayerPair?.let { (it.second - uiState.nowMillis).coerceAtLeast(0L) } ?: 0L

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
            // 1. Hero Banner Card: City, Date, Next Prayer & Live Countdown, System Status
            item(key = "hero_card") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(228.dp),
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_mosque_banner_1797368508053),
                            contentDescription = "خلفية مواقيت الصلاة",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            Color(0xEB082A20),
                                            Color(0xC80B3B2E),
                                            Color(0x660B3B2E),
                                        )
                                    )
                                ),
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            // Top Row: City & Date + Status Pill
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onNavigateToLocation() }
                                        .testTag("home_city_header"),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.LocationOn,
                                            contentDescription = "المدينة الحالية",
                                            tint = Color(0xFFE5C16B),
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = uiState.settings.location.displayLocation,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = ArabicDateTimeFormatter.formatFullArabicDate(uiState.nowMillis, tzId),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.85f),
                                    )
                                }

                                SilentStatusBadge(
                                    isSilentActiveNow = isSilentActiveNow,
                                    masterEnabled = uiState.settings.masterSilentEnabled,
                                    hasDndPermission = uiState.permissions.hasDndPolicyAccess,
                                    onClick = onNavigateToStatus,
                                )
                            }

                            // Center / Bottom: Next Prayer Countdown
                            Column {
                                if (nextPrayerPair != null) {
                                    Text(
                                        text = "الصلاة القادمة: ${nextPrayerPair.first.arabicName} • ${
                                            ArabicDateTimeFormatter.formatTime12h(nextPrayerPair.second, tzId)
                                        }",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color(0xFFFFE4A8),
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = ArabicDateTimeFormatter.formatCountdown(remainingMillis),
                                        style = MaterialTheme.typography.displayMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.testTag("home_next_prayer_countdown"),
                                    )
                                } else {
                                    Text(
                                        text = "حدد مدينتك لعرض مواقيت الصلاة",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color(0xFFFFE4A8),
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    FilledTonalButton(
                                        onClick = onNavigateToLocation,
                                        modifier = Modifier.testTag("home_select_location_cta"),
                                    ) {
                                        Text("تحديد الموقع الآن")
                                    }
                                }

                                uiState.nextSilentWindow?.let { nextWin ->
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "الصامت القادم (${nextWin.labelArabic}): ${
                                            ArabicDateTimeFormatter.formatTime12h(nextWin.startMillis, tzId)
                                        } ← ${ArabicDateTimeFormatter.formatTime12h(nextWin.endMillis, tzId)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.88f),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Active Silent Mode Banner (with instant manual restore button if user wants)
            if (isSilentActiveNow) {
                item(key = "active_silent_card") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.VolumeOff,
                                    contentDescription = "الصامت مفعل",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                Column {
                                    Text(
                                        text = "وضع الصامت مفعّل لصلاة ${uiState.audioSession.activePrayerLabel ?: ""}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                    Text(
                                        text = "تعود نغمة الهاتف تلقائياً الساعة ${
                                            ArabicDateTimeFormatter.formatTime12h(uiState.audioSession.activeEndMillis, tzId)
                                        }",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                                    )
                                }
                            }

                            Button(
                                onClick = onRestoreAudioManually,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                ),
                                modifier = Modifier.testTag("home_restore_audio_button"),
                            ) {
                                Text("استعادة")
                            }
                        }
                    }
                }
            }

            // 3. Master Auto-Silent Switch Card
            item(key = "master_switch_card") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (uiState.settings.masterSilentEnabled) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        }
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (uiState.settings.masterSilentEnabled) {
                                        Icons.Filled.NotificationsOff
                                    } else {
                                        Icons.Filled.VolumeUp
                                    },
                                    contentDescription = null,
                                    tint = if (uiState.settings.masterSilentEnabled) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                            Column {
                                Text(
                                    text = "نظام الصامت التلقائي",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = if (uiState.settings.masterSilentEnabled) {
                                        "يعمل تلقائياً في الخلفية • الصوت الحالي: ${uiState.currentAudioLabel}"
                                    } else {
                                        "متوقف مؤقتاً — لن يتم كتم الهاتف أثناء الصلاة"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = uiState.settings.masterSilentEnabled,
                            onCheckedChange = onToggleMasterSilent,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier.testTag("home_master_silent_switch"),
                        )
                    }
                }
            }

            // 4. Critical Permission Alert Banner (if any missing)
            val missingCritical = uiState.permissions.missingCriticalItems
            if (missingCritical.isNotEmpty()) {
                item(key = "permission_warning_banner") {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onNavigateToStatus() }
                            .testTag("home_permission_warning_card"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.WarningAmber,
                                contentDescription = "تنبيه صلاحيات",
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "توجد صلاحيات ضرورية غير مكتملة (${missingCritical.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                                Text(
                                    text = "${missingCritical.first()} — اضغط للمراجعة والتفعيل",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.9f),
                                )
                            }
                        }
                    }
                }
            }

            // 5. Section Title for 5 Daily Prayers
            item(key = "prayers_section_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, start = 4.dp, end = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "مواقيت الصلوات الخمس اليوم",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = uiState.settings.calculationMethod.arabicName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            if (uiState.todayEntries.isEmpty()) {
                item(key = "empty_prayers_state") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LocationOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp),
                            )
                            Text(
                                text = "لم يتم تحديد مدينتك بعد",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "حدد موقعك الجغرافي أو ابحث عن مدينتك لحساب مواقيت الصلوات وجدولة الصامت التلقائي للعمل دون إنترنت.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(
                                onClick = onNavigateToLocation,
                                modifier = Modifier.testTag("empty_state_set_location_button"),
                            ) {
                                Text("الانتقال لإعداد الموقع")
                            }
                        }
                    }
                }
            } else {
                items(uiState.todayEntries, key = { it.prayerType.key }) { entry ->
                    val isNext = nextPrayerPair?.first == entry.prayerType &&
                        nextPrayerPair.second == entry.adhanMillis
                    PrayerTimelineCard(
                        entry = entry,
                        timeZoneId = tzId,
                        isNextPrayer = isNext,
                        isSilentNow = uiState.nowMillis in entry.silentStartMillis until entry.silentEndMillis &&
                            entry.silentEnabled,
                        onClick = onNavigateToSilentSettings,
                    )
                }
            }
        }
    }
}

@Composable
private fun SilentStatusBadge(
    isSilentActiveNow: Boolean,
    masterEnabled: Boolean,
    hasDndPermission: Boolean,
    onClick: () -> Unit,
) {
    val (label, bgColor) = when {
        isSilentActiveNow -> "صامت الآن" to StatusSilentGold
        !masterEnabled -> "متوقف" to Color(0xFF5D6B65)
        !hasDndPermission -> "يتطلب صلاحية" to StatusWarning
        else -> "النظام نشط" to StatusSuccess
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = bgColor,
        modifier = Modifier.testTag("home_status_badge"),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun PrayerTimelineCard(
    entry: ComputedPrayerEntry,
    timeZoneId: String,
    isNextPrayer: Boolean,
    isSilentNow: Boolean,
    onClick: () -> Unit,
) {
    val borderColor = when {
        isSilentNow -> StatusSilentGold
        isNextPrayer -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("prayer_card_${entry.prayerType.key}"),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(if (isNextPrayer || isSilentNow) 1.5.dp else 1.dp, borderColor),
        colors = CardDefaults.cardColors(
            containerColor = if (isNextPrayer) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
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
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                if (isNextPrayer) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                }
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = prayerIcon(entry.prayerType),
                            contentDescription = entry.prayerType.arabicName,
                            tint = if (isNextPrayer) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = entry.prayerType.arabicName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            if (isNextPrayer) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                ) {
                                    Text(
                                        text = "القادمة",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                        Text(
                            text = "الإقامة: ${ArabicDateTimeFormatter.formatTime12h(entry.iqamahMillis, timeZoneId)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = ArabicDateTimeFormatter.formatTime12h(entry.adhanMillis, timeZoneId),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "الأذان",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Silent schedule bar for this prayer
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (entry.silentEnabled) {
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = if (entry.silentEnabled) {
                                Icons.Filled.NotificationsOff
                            } else {
                                Icons.Filled.NotificationsPaused
                            },
                            contentDescription = null,
                            tint = if (entry.silentEnabled) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (entry.silentEnabled) {
                                "فترة الصامت"
                            } else {
                                "الصامت معطّل لهذه الصلاة"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (entry.silentEnabled) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }

                    if (entry.silentEnabled) {
                        Text(
                            text = "${ArabicDateTimeFormatter.formatTime12h(entry.silentStartMillis, timeZoneId)} ← ${
                                ArabicDateTimeFormatter.formatTime12h(entry.silentEndMillis, timeZoneId)
                            }",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
        }
    }
}
