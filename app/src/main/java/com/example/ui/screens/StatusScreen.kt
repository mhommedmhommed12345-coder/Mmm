package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.KhushooUiState
import com.example.ui.KhushooViewModel
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.ui.util.ArabicDateTimeFormatter

@Composable
fun StatusScreen(
    uiState: KhushooUiState,
    viewModel: KhushooViewModel,
) {
    val context = LocalContext.current
    val perms = uiState.permissions
    val tzId = uiState.settings.location.timeZoneId

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.onAppResumed()
    }

    val backgroundLocationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.onAppResumed()
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.onAppResumed()
    }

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
            // Power Save Mode warning if active
            if (perms.isPowerSaveModeActive) {
                item(key = "power_save_warning") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.BatteryAlert,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Text(
                                text = "وضع توفير الطاقة مفعّل حالياً على جهازك؛ قد يؤخر النظام عمل بعض المهام الخلفية ما لم يُستثنَ التطبيق من تحسين البطارية.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }

            // 1. Permissions Checklist Card
            item(key = "permissions_card") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Security,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = "الصلاحيات واستمرارية الخلفية",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            TextButton(
                                onClick = { viewModel.openSetupWizard() },
                                modifier = Modifier.testTag("status_reopen_wizard_button"),
                            ) {
                                Text("معالج الإعداد")
                            }
                        }

                        PermissionStatusRow(
                            title = "صلاحية عدم الإزعاج (الصامت)",
                            subtitle = "ضرورية لكتم الهاتف واستعادة وضع الصوت السابق",
                            granted = perms.hasDndPolicyAccess,
                            actionLabel = "تفعيل",
                            actionTag = "status_fix_dnd_button",
                            onAction = { context.startActivity(viewModel.getDndSettingsIntent()) },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        PermissionStatusRow(
                            title = "صلاحية المنبهات الدقيقة",
                            subtitle = "تضمن بدء وانتهاء الصامت في الدقيقة المحددة تماماً",
                            granted = perms.canScheduleExactAlarms,
                            actionLabel = "تفعيل",
                            actionTag = "status_fix_alarm_button",
                            onAction = { context.startActivity(viewModel.getExactAlarmSettingsIntent()) },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        PermissionStatusRow(
                            title = "صلاحية الموقع الجغرافي",
                            subtitle = "لتحديد المدينة وحساب المواقيت تلقائياً عند السفر",
                            granted = perms.hasAnyLocation,
                            actionLabel = "منح",
                            actionTag = "status_fix_location_button",
                            onAction = {
                                locationLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_COARSE_LOCATION,
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                    )
                                )
                            },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        PermissionStatusRow(
                            title = "الموقع في الخلفية (اختياري)",
                            subtitle = "لاكتشاف تغير المدينة تلقائياً دون فتح التطبيق",
                            granted = perms.hasBackgroundLocation,
                            isOptional = true,
                            actionLabel = "تفعيل",
                            actionTag = "status_fix_bg_location_button",
                            onAction = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && perms.hasAnyLocation) {
                                    backgroundLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                                } else {
                                    context.startActivity(viewModel.getAppDetailsIntent())
                                }
                            },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        PermissionStatusRow(
                            title = "صلاحية الإشعارات",
                            subtitle = "لعرض حالة الصامت وتنبيهات نقص الصلاحيات",
                            granted = perms.hasNotificationPermission,
                            isOptional = true,
                            actionLabel = "تفعيل",
                            actionTag = "status_fix_notifications_button",
                            onAction = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    context.startActivity(viewModel.getAppDetailsIntent())
                                }
                            },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        PermissionStatusRow(
                            title = "استثناء تحسين البطارية",
                            subtitle = "يمنع الشركة المصنعة من إيقاف الجدولة عند إطفاء الشاشة",
                            granted = perms.isIgnoringBatteryOptimizations,
                            isOptional = true,
                            actionLabel = "إرشادات",
                            actionTag = "status_fix_battery_button",
                            onAction = { context.startActivity(viewModel.getBatteryOptimizationGuideIntent()) },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        PermissionStatusRow(
                            title = "إعادة الجدولة بعد إعادة التشغيل",
                            subtitle = "مفعّل تلقائياً عبر مستقبل النظام (Boot Receiver)",
                            granted = true,
                            actionLabel = "",
                            actionTag = "status_boot_row",
                            onAction = {},
                        )
                    }
                }
            }

            // 2. Scheduling & Offline Storage Status Card
            item(key = "schedule_status_card") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "حالة الجدولة والعمل دون إنترنت",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        StatusInfoLine(
                            label = "الأيام المخزنة محلياً (Room):",
                            value = "${uiState.cachedDaysCount} يوماً متاحاً دون إنترنت",
                        )
                        StatusInfoLine(
                            label = "آخر إعادة بناء للجدولة:",
                            value = ArabicDateTimeFormatter.formatDateTimeShort(
                                uiState.settings.lastScheduleRebuildMillis,
                                tzId,
                            ),
                        )
                        StatusInfoLine(
                            label = "أقرب فترة صامت مجدولة:",
                            value = uiState.nextSilentWindow?.let { win ->
                                "${win.labelArabic} (${
                                    ArabicDateTimeFormatter.formatTime12h(win.startMillis, tzId)
                                } ← ${ArabicDateTimeFormatter.formatTime12h(win.endMillis, tzId)})"
                            } ?: "لا توجد فترة مجدولة حالياً",
                        )

                        if (uiState.settings.lastErrorNotice.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                            ) {
                                Text(
                                    text = uiState.settings.lastErrorNotice,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }

                        Button(
                            onClick = { viewModel.rebuildScheduleNow() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("status_rebuild_schedule_button"),
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("إعادة حساب وجدولة المواعيد الآن")
                        }
                    }
                }
            }

            // 3. Connectivity & Online Sync Status Card
            item(key = "connectivity_sync_card") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = if (perms.isNetworkConnected) {
                                    Icons.Filled.CloudDone
                                } else {
                                    Icons.Filled.CloudOff
                                },
                                contentDescription = null,
                                tint = if (perms.isNetworkConnected) StatusSuccess else StatusWarning,
                            )
                            Text(
                                text = "حالة الاتصال والتحديث التلقائي",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        StatusInfoLine(
                            label = "اتصال الإنترنت:",
                            value = if (perms.isNetworkConnected) "متصل بالإنترنت" else "غير متصل (العمل المحلي نشط)",
                        )
                        StatusInfoLine(
                            label = "مصدر المواقيت الحالي:",
                            value = uiState.settings.lastSyncSource,
                        )
                        StatusInfoLine(
                            label = "آخر مزامنة عبر الإنترنت:",
                            value = ArabicDateTimeFormatter.formatDateTimeShort(
                                uiState.settings.lastOnlineSyncMillis,
                                tzId,
                            ),
                        )

                        Text(
                            text = "عند عودة الإنترنت يقوم WorkManager بتحديث المواقيت تلقائياً في الخلفية مع إعادة المحاولة عند الفشل، دون التأثير على عمل الصامت المحفوظ محلياً.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        FilledTonalButton(
                            onClick = { viewModel.syncOnlineNow() },
                            enabled = !uiState.isSyncing,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("status_sync_now_button"),
                        ) {
                            if (uiState.isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("جارٍ التحديث...")
                            } else {
                                Icon(Icons.Filled.Sync, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("مزامنة المواقيت الآن")
                            }
                        }
                    }
                }
            }

            // 4. Recent Background Activity Logs
            item(key = "logs_header") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 4.dp, start = 4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "سجل أحداث النظام الأخيرة",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            if (uiState.recentLogs.isEmpty()) {
                item(key = "logs_empty") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                    ) {
                        Text(
                            text = "لا توجد أحداث مسجلة بعد. ستظهر هنا عمليات تفعيل الصامت واستعادة الصوت وإعادة الجدولة.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            } else {
                items(uiState.recentLogs.take(15), key = { it.id }) { log ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (log.isWarning) {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(if (log.isWarning) StatusWarning else StatusSuccess),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = log.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = ArabicDateTimeFormatter.formatDateTimeShort(log.timestampMillis, tzId),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionStatusRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    isOptional: Boolean = false,
    actionLabel: String,
    actionTag: String,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = if (granted) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = when {
                    granted -> StatusSuccess
                    isOptional -> StatusWarning
                    else -> MaterialTheme.colorScheme.error
                },
                modifier = Modifier.size(22.dp),
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (!granted && actionLabel.isNotBlank()) {
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag(actionTag),
            ) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun StatusInfoLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
        )
    }
}
