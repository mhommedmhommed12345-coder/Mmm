package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.KhushooUiState
import com.example.ui.KhushooViewModel
import com.example.ui.theme.StatusSuccess

@Composable
fun OnboardingWizardScreen(
    uiState: KhushooUiState,
    viewModel: KhushooViewModel,
) {
    val context = LocalContext.current
    var step by rememberSaveable { mutableIntStateOf(0) }
    val totalSteps = 4

    val foregroundLocationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        viewModel.onAppResumed()
        if (results.values.any { it }) {
            viewModel.detectLocationAutomatically()
        }
    }

    val backgroundLocationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.onAppResumed()
    }

    val notificationsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.onAppResumed()
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                // Header banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(172.dp),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_mosque_banner_1797368508053),
                        contentDescription = "شعار تطبيق خشوع",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0xD9092C22),
                                        Color(0x990B3B2E),
                                        Color(0x400B3B2E),
                                    )
                                )
                            ),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "إعداد خشوع",
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White,
                            )
                            TextButton(
                                onClick = { viewModel.completeOnboarding() },
                                modifier = Modifier.testTag("wizard_skip_button"),
                            ) {
                                Text("تخطي الآن", color = Color(0xFFFFE4A8))
                            }
                        }

                        Column {
                            Text(
                                text = "الخطوة ${step + 1} من $totalSteps",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(0xFFFFE4A8),
                            )
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { (step + 1) / totalSteps.toFloat() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape),
                                color = Color(0xFFE5C16B),
                                trackColor = Color.White.copy(alpha = 0.25f),
                            )
                        }
                    }
                }

                // Step content
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    AnimatedContent(targetState = step, label = "wizard_step") { currentStep ->
                        when (currentStep) {
                            0 -> WizardStepCard(
                                icon = Icons.Filled.LocationOn,
                                title = "تحديد الموقع ومواقيت الصلاة",
                                description = "يحتاج التطبيق لصلاحية الموقع لتحديد مدينتك والمنطقة الزمنية تلقائياً وحساب مواقيت الصلوات الخمس بدقة دون تثبيت مدينة واحدة، وتحديثها تلقائياً عند سفرك.",
                                statusGranted = uiState.permissions.hasAnyLocation,
                                grantedLabel = if (uiState.settings.location.hasValidLocation) {
                                    "تم تحديد الموقع: ${uiState.settings.location.displayLocation}"
                                } else {
                                    "تم منح صلاحية الموقع"
                                },
                                missingLabel = "صلاحية الموقع غير ممنوحة بعد",
                            ) {
                                Button(
                                    onClick = {
                                        if (uiState.permissions.hasAnyLocation) {
                                            viewModel.detectLocationAutomatically()
                                        } else {
                                            foregroundLocationLauncher.launch(
                                                arrayOf(
                                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                                )
                                            )
                                        }
                                    },
                                    enabled = !uiState.isDetectingLocation,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("wizard_grant_location_button"),
                                ) {
                                    if (uiState.isDetectingLocation) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text("جارٍ تحديد مدينتك...")
                                    } else {
                                        Icon(Icons.Filled.MyLocation, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            if (uiState.permissions.hasAnyLocation) {
                                                "تحديث موقعي الآن"
                                            } else {
                                                "منح صلاحية الموقع وتحديد مدينتي"
                                            }
                                        )
                                    }
                                }
                            }

                            1 -> WizardStepCard(
                                icon = Icons.Filled.DoNotDisturbOn,
                                title = "صلاحية عدم الإزعاج (التحكم بالصامت)",
                                description = "هذه الصلاحية أساسية ليتمكن التطبيق من تحويل الهاتف إلى الوضع الصامت قبل الإقامة تلقائياً، ثم استعادة وضع الصوت السابق بدقة (رنين أو اهتزاز أو صامت) بعد انتهاء الصلاة.",
                                statusGranted = uiState.permissions.hasDndPolicyAccess,
                                grantedLabel = "صلاحية عدم الإزعاج مفعّلة بنجاح",
                                missingLabel = "يرجى تفعيل خيار «خشوع» في صفحة عدم الإزعاج",
                            ) {
                                Button(
                                    onClick = { context.startActivity(viewModel.getDndSettingsIntent()) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("wizard_grant_dnd_button"),
                                ) {
                                    Text("فتح إعدادات عدم الإزعاج")
                                }
                            }

                            2 -> Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                WizardStepCard(
                                    icon = Icons.Filled.Alarm,
                                    title = "صلاحية المنبهات الدقيقة",
                                    description = "تضمن تنفيذ تفعيل الصامت واستعادة الصوت في الدقيقة المحددة تماماً حتى مع إطفاء الشاشة أو إغلاق التطبيق.",
                                    statusGranted = uiState.permissions.canScheduleExactAlarms,
                                    grantedLabel = "المنبهات الدقيقة مفعّلة",
                                    missingLabel = "يرجى السماح بالمنبهات والتذكيرات الدقيقة",
                                ) {
                                    if (!uiState.permissions.canScheduleExactAlarms) {
                                        Button(
                                            onClick = {
                                                context.startActivity(viewModel.getExactAlarmSettingsIntent())
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(50.dp)
                                                .testTag("wizard_grant_alarm_button"),
                                        ) {
                                            Text("تفعيل المنبهات الدقيقة")
                                        }
                                    }
                                }

                                WizardStepCard(
                                    icon = Icons.Filled.NotificationsActive,
                                    title = "صلاحية الإشعارات",
                                    description = "لعرض تنبيه هادئ عند دخول وضع الصامت واستعادة الصوت، وتنبيهك فوراً إذا تم سحب إحدى الصلاحيات الضرورية.",
                                    statusGranted = uiState.permissions.hasNotificationPermission,
                                    grantedLabel = "الإشعارات مفعّلة",
                                    missingLabel = "الإشعارات غير مفعّلة بعد",
                                ) {
                                    if (!uiState.permissions.hasNotificationPermission &&
                                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                                    ) {
                                        FilledTonalButton(
                                            onClick = {
                                                notificationsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("wizard_grant_notifications_button"),
                                        ) {
                                            Text("السماح بالإشعارات")
                                        }
                                    }
                                }
                            }

                            else -> Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                WizardStepCard(
                                    icon = Icons.Filled.BatteryChargingFull,
                                    title = "الاستمرارية في الخلفية والبطارية",
                                    description = "لضمان عمل «خشوع» لشهور طويلة دون الحاجة لفتحه وبعد إعادة تشغيل الهاتف، يُنصح باستثناء التطبيق من قيود تحسين البطارية الصارمة.",
                                    statusGranted = uiState.permissions.isIgnoringBatteryOptimizations,
                                    grantedLabel = "التطبيق مستثنى من قيود البطارية",
                                    missingLabel = "مقيد بتحسين البطارية (اختياري لكن يُنصح باستثنائه)",
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            context.startActivity(viewModel.getBatteryOptimizationGuideIntent())
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("wizard_battery_guide_button"),
                                    ) {
                                        Text("فتح إرشادات تحسين البطارية")
                                    }
                                }

                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uiState.permissions.hasAnyLocation) {
                                    WizardStepCard(
                                        icon = Icons.Filled.LocationOn,
                                        title = "تحديث المدينة في الخلفية (اختياري)",
                                        description = "إذا كنت تسافر بين المدن وتريد تحديث مواقيت الصلاة تلقائياً دون فتح التطبيق، يمكنك اختيار «السماح طوال الوقت» لصلاحية الموقع.",
                                        statusGranted = uiState.permissions.hasBackgroundLocation,
                                        grantedLabel = "الموقع في الخلفية مفعّل",
                                        missingLabel = "يعمل عند استخدام التطبيق فقط (يمكن تفعيله لاحقاً)",
                                    ) {
                                        if (!uiState.permissions.hasBackgroundLocation) {
                                            FilledTonalButton(
                                                onClick = {
                                                    backgroundLocationLauncher.launch(
                                                        Manifest.permission.ACCESS_BACKGROUND_LOCATION,
                                                    )
                                                },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(48.dp)
                                                    .testTag("wizard_bg_location_button"),
                                            ) {
                                                Text("تفعيل تحديث الموقع في الخلفية")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom navigation controls
                Surface(
                    tonalElevation = 3.dp,
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (step > 0) {
                            OutlinedButton(
                                onClick = { step -= 1 },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("wizard_prev_button"),
                            ) {
                                Text("السابق")
                            }
                        }
                        Button(
                            onClick = {
                                if (step < totalSteps - 1) {
                                    step += 1
                                } else {
                                    viewModel.completeOnboarding()
                                }
                            },
                            modifier = Modifier
                                .weight(1.4f)
                                .height(50.dp)
                                .testTag("wizard_next_button"),
                        ) {
                            Text(if (step < totalSteps - 1) "التالي" else "البدء في استخدام خشوع")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WizardStepCard(
    icon: ImageVector,
    title: String,
    description: String,
    statusGranted: Boolean,
    grantedLabel: String,
    missingLabel: String,
    actionContent: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (statusGranted) {
                            StatusSuccess.copy(alpha = 0.12f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        }
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = if (statusGranted) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (statusGranted) StatusSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = if (statusGranted) grantedLabel else missingLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (statusGranted) StatusSuccess else MaterialTheme.colorScheme.onSurface,
                )
            }

            actionContent()
        }
    }
}
