package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.configureAppCheck
import com.example.ui.components.tacticalGridBackground
import com.example.ui.screens.AiChatScreen
import com.example.ui.screens.OptimizerScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.screens.TelemetryScreen
import com.example.ui.theme.DeltaFpsTheme
import com.example.viewmodel.DeltaFpsViewModel

enum class AppTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTagName: String
) {
    TELEMETRY("Tổng Quan", Icons.Filled.Speed, Icons.Outlined.Speed, "nav_tab_telemetry"),
    OPTIMIZER("Mở 60 FPS", Icons.Filled.AutoFixHigh, Icons.Outlined.AutoFixHigh, "nav_tab_optimizer"),
    CHAT("Hỏi AI", Icons.Filled.Forum, Icons.Outlined.Forum, "nav_tab_chat"),
    STUDIO("Studio 4K", Icons.Filled.Palette, Icons.Outlined.Palette, "nav_tab_studio")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )

        setContent {
            DeltaFpsTheme {
                DeltaFpsApp()
            }
        }
    }
}

@Composable
private fun DeltaFpsApp(
    viewModel: DeltaFpsViewModel = viewModel()
) {
    var selectedTab by rememberSaveable { mutableStateOf(AppTab.TELEMETRY) }

    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val diagnosisState by viewModel.diagnosisState.collectAsStateWithLifecycle()
    val screenshotState by viewModel.screenshotState.collectAsStateWithLifecycle()
    val selectedScreenshot by viewModel.selectedScreenshot.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val chatError by viewModel.chatError.collectAsStateWithLifecycle()
    val isChatBusy by viewModel.isChatBusy.collectAsStateWithLifecycle()
    val studioMode by viewModel.studioMode.collectAsStateWithLifecycle()
    val studioResolution by viewModel.studioResolution.collectAsStateWithLifecycle()
    val studioAspect by viewModel.studioAspect.collectAsStateWithLifecycle()
    val studioState by viewModel.studioState.collectAsStateWithLifecycle()

    BackHandler(enabled = selectedTab != AppTab.TELEMETRY) {
        selectedTab = AppTab.TELEMETRY
    }

    val bgModifier = Modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .tacticalGridBackground(
            accentColor = MaterialTheme.colorScheme.primary,
            gridColor = MaterialTheme.colorScheme.outline
        )

    BoxWithConstraints(modifier = bgModifier) {
        val useNavigationRail = maxWidth >= 600.dp

        if (useNavigationRail) {
            Scaffold(
                containerColor = androidx.compose.ui.graphics.Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        AppTab.entries.forEach { tab ->
                            val isSelected = selectedTab == tab
                            NavigationRailItem(
                                selected = isSelected,
                                onClick = { selectedTab = tab },
                                modifier = Modifier.testTag(tab.testTagName),
                                icon = {
                                    Icon(
                                        imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        ActiveTabContent(
                            selectedTab = selectedTab,
                            telemetry = telemetry,
                            prefs = prefs,
                            diagnosisState = diagnosisState,
                            screenshotState = screenshotState,
                            selectedScreenshot = selectedScreenshot,
                            chatMessages = chatMessages,
                            chatError = chatError,
                            isChatBusy = isChatBusy,
                            studioMode = studioMode,
                            studioResolution = studioResolution,
                            studioAspect = studioAspect,
                            studioState = studioState,
                            viewModel = viewModel,
                            onNavigateToOptimizer = { selectedTab = AppTab.OPTIMIZER }
                        )
                    }
                }
            }
        } else {
            Scaffold(
                containerColor = androidx.compose.ui.graphics.Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 4.dp
                    ) {
                        AppTab.entries.forEach { tab ->
                            val isSelected = selectedTab == tab
                            NavigationBarItem(
                                selected = isSelected,
                                onClick = { selectedTab = tab },
                                modifier = Modifier.testTag(tab.testTagName),
                                icon = {
                                    Icon(
                                        imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    ActiveTabContent(
                        selectedTab = selectedTab,
                        telemetry = telemetry,
                        prefs = prefs,
                        diagnosisState = diagnosisState,
                        screenshotState = screenshotState,
                        selectedScreenshot = selectedScreenshot,
                        chatMessages = chatMessages,
                        chatError = chatError,
                        isChatBusy = isChatBusy,
                        studioMode = studioMode,
                        studioResolution = studioResolution,
                        studioAspect = studioAspect,
                        studioState = studioState,
                        viewModel = viewModel,
                        onNavigateToOptimizer = { selectedTab = AppTab.OPTIMIZER }
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveTabContent(
    selectedTab: AppTab,
    telemetry: com.example.data.DeviceTelemetry,
    prefs: com.example.data.UserOptimizerPrefs,
    diagnosisState: com.example.viewmodel.DiagnosisUiState,
    screenshotState: com.example.viewmodel.ScreenshotUiState,
    selectedScreenshot: android.graphics.Bitmap?,
    chatMessages: List<com.example.viewmodel.ChatMessage>,
    chatError: String?,
    isChatBusy: Boolean,
    studioMode: com.example.viewmodel.StudioMode,
    studioResolution: com.example.data.StudioResolution,
    studioAspect: com.example.data.StudioAspect,
    studioState: com.example.viewmodel.StudioImageUiState,
    viewModel: DeltaFpsViewModel,
    onNavigateToOptimizer: () -> Unit
) {
    when (selectedTab) {
        AppTab.TELEMETRY -> TelemetryScreen(
            telemetry = telemetry,
            onRefresh = viewModel::refreshTelemetry,
            onNavigateToOptimizer = onNavigateToOptimizer,
            onLaunchDeltaForce = viewModel::getDeltaForceLaunchIntent
        )
        AppTab.OPTIMIZER -> OptimizerScreen(
            telemetry = telemetry,
            prefs = prefs,
            checklistItems = viewModel.checklistItems,
            diagnosisState = diagnosisState,
            screenshotState = screenshotState,
            selectedScreenshot = selectedScreenshot,
            onUpdateCustomDevice = viewModel::updateCustomDeviceProfile,
            onToggleGoogleSearch = viewModel::setUseGoogleSearch,
            onToggleHighThinking = viewModel::setUseHighThinking,
            onRunDiagnosis = viewModel::runUnlockDiagnosis,
            onScreenshotPicked = viewModel::analyzeSettingsScreenshot,
            onToggleChecklist = viewModel::toggleChecklistItem,
            onResetChecklist = viewModel::resetChecklist
        )
        AppTab.CHAT -> AiChatScreen(
            telemetry = telemetry,
            prefs = prefs,
            messages = chatMessages,
            chatError = chatError,
            isBusy = isChatBusy,
            onToggleGoogleSearch = viewModel::setUseGoogleSearch,
            onToggleHighThinking = viewModel::setUseHighThinking,
            onSendMessage = viewModel::sendChatMessage,
            onClearChat = viewModel::clearChat
        )
        AppTab.STUDIO -> StudioScreen(
            telemetry = telemetry,
            mode = studioMode,
            resolution = studioResolution,
            aspect = studioAspect,
            studioState = studioState,
            onModeChange = viewModel::setStudioMode,
            onResolutionChange = viewModel::setStudioResolution,
            onAspectChange = viewModel::setStudioAspect,
            onGenerate = viewModel::generateStudioArtwork,
            onSaveToGallery = viewModel::saveCurrentStudioImage,
            onShareImage = viewModel::prepareShareUri
        )
    }
}
