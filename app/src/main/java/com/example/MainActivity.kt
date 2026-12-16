package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.DoNotDisturbOn
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.KhushooViewModel
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.IqamahSettingsScreen
import com.example.ui.screens.LocationTimesScreen
import com.example.ui.screens.OnboardingWizardScreen
import com.example.ui.screens.SilentSettingsScreen
import com.example.ui.screens.StatusScreen
import com.example.ui.theme.KhushooTheme

enum class AppDestination(
    val route: String,
    val labelArabic: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    HOME("home", "الرئيسية", Icons.Filled.Home, Icons.Outlined.Home),
    IQAMAH("iqamah", "الإقامة", Icons.Filled.Schedule, Icons.Outlined.Schedule),
    SILENT("silent", "الصامت", Icons.Filled.DoNotDisturbOn, Icons.Outlined.DoNotDisturbOn),
    LOCATION("location", "الموقع", Icons.Filled.LocationOn, Icons.Outlined.LocationOn),
    STATUS("status", "الحالة", Icons.Filled.HealthAndSafety, Icons.Outlined.HealthAndSafety),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KhushooTheme {
                KhushooAppRoot()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KhushooAppRoot(
    viewModel: KhushooViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var currentDestination by rememberSaveable { mutableStateOf(AppDestination.HOME) }

    // Automatically re-check permissions, timezone, city changes, and alarms on every resume
    LifecycleResumeEffect(Unit) {
        viewModel.onAppResumed()
        onPauseOrDispose {}
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    // Show progressive first-launch permission wizard until completed (or when reopened from Status)
    if (!uiState.settings.onboardingCompleted || uiState.forceShowWizard) {
        OnboardingWizardScreen(
            uiState = uiState,
            viewModel = viewModel,
        )
        return
    }

    // Back button returns cleanly to Home from any secondary tab
    if (currentDestination != AppDestination.HOME) {
        BackHandler {
            currentDestination = AppDestination.HOME
        }
    }

    val missingCount = uiState.permissions.missingCriticalItems.size

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = when (currentDestination) {
                                AppDestination.HOME -> "خشوع"
                                AppDestination.IQAMAH -> "إعدادات الإقامة"
                                AppDestination.SILENT -> "إعدادات الصامت"
                                AppDestination.LOCATION -> "الموقع والمواقيت"
                                AppDestination.STATUS -> "حالة التطبيق"
                            },
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar {
                        AppDestination.entries.forEach { dest ->
                            val selected = currentDestination == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentDestination = dest },
                                icon = {
                                    DestinationIcon(
                                        destination = dest,
                                        selected = selected,
                                        statusWarningCount = missingCount,
                                    )
                                },
                                label = { Text(dest.labelArabic) },
                                modifier = Modifier.testTag("nav_${dest.route}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        AppDestination.entries.forEach { dest ->
                            val selected = currentDestination == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentDestination = dest },
                                icon = {
                                    DestinationIcon(
                                        destination = dest,
                                        selected = selected,
                                        statusWarningCount = missingCount,
                                    )
                                },
                                label = { Text(dest.labelArabic) },
                                modifier = Modifier.testTag("nav_rail_${dest.route}"),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                ) {
                    when (currentDestination) {
                        AppDestination.HOME -> HomeScreen(
                            uiState = uiState,
                            onToggleMasterSilent = viewModel::setMasterSilentEnabled,
                            onRestoreAudioManually = viewModel::restoreAudioManually,
                            onNavigateToLocation = { currentDestination = AppDestination.LOCATION },
                            onNavigateToStatus = { currentDestination = AppDestination.STATUS },
                            onNavigateToSilentSettings = { currentDestination = AppDestination.SILENT },
                        )

                        AppDestination.IQAMAH -> IqamahSettingsScreen(
                            uiState = uiState,
                            onUpdateIqamah = viewModel::updateIqamahMinutes,
                            onApplyToAll = viewModel::applyIqamahToAll,
                        )

                        AppDestination.SILENT -> SilentSettingsScreen(
                            uiState = uiState,
                            onUpdateSilentRule = viewModel::updateSilentRule,
                            onResetDefaults = viewModel::resetSilentRulesToDefault,
                        )

                        AppDestination.LOCATION -> LocationTimesScreen(
                            uiState = uiState,
                            onDetectLocation = viewModel::detectLocationAutomatically,
                            onPermissionsUpdated = viewModel::onAppResumed,
                            onSearchCity = viewModel::searchCity,
                            onSelectCity = viewModel::selectSearchedCity,
                            onSetManualCoordinates = viewModel::setManualCoordinates,
                            onSelectCalculationMethod = viewModel::updateCalculationMethod,
                            onSelectAsrMethod = viewModel::updateAsrMethod,
                            onSelectHighLatitudeRule = viewModel::updateHighLatitudeRule,
                            onUpdateManualOffset = viewModel::updateManualAdjustment,
                        )

                        AppDestination.STATUS -> StatusScreen(
                            uiState = uiState,
                            viewModel = viewModel,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DestinationIcon(
    destination: AppDestination,
    selected: Boolean,
    statusWarningCount: Int,
) {
    val icon = if (selected) destination.selectedIcon else destination.unselectedIcon
    if (destination == AppDestination.STATUS && statusWarningCount > 0) {
        BadgedBox(
            badge = {
                Badge { Text(statusWarningCount.toString()) }
            },
        ) {
            Icon(imageVector = icon, contentDescription = destination.labelArabic)
        }
    } else {
        Icon(imageVector = icon, contentDescription = destination.labelArabic)
    }
}
