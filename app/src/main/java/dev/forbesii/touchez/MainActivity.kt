package dev.forbesii.touchez

import android.os.Bundle
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.forbesii.touchez.engine.ThemeMode
import dev.forbesii.touchez.engine.TouchContact
import dev.forbesii.touchez.ui.ForceViewModel
import dev.forbesii.touchez.ui.HandlePredictiveBack
import dev.forbesii.touchez.ui.predictiveBackContainer
import dev.forbesii.touchez.ui.rememberPredictiveBackState
import dev.forbesii.touchez.ui.screens.CalibrationScreen
import dev.forbesii.touchez.ui.screens.DemoScreen
import dev.forbesii.touchez.ui.screens.MeterScreen
import dev.forbesii.touchez.ui.screens.SettingsScreen
import dev.forbesii.touchez.ui.screens.demo.DemoSubpage
import dev.forbesii.touchez.ui.theme.ToucheZTheme

private enum class AppTab(val label: String, val icon: ImageVector) {
    METER("Meter", Icons.Rounded.Speed),
    DEMO("Demo", Icons.Rounded.TouchApp),
    CALIBRATE("Calibrate", Icons.Rounded.Tune),
    SETTINGS("Settings", Icons.Rounded.Settings)
}

class MainActivity : ComponentActivity() {
    private val viewModel: ForceViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val config by viewModel.config.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (config.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    }
                )
                onDispose {}
            }
            ToucheZTheme(
                darkTheme = darkTheme,
                dynamicColor = config.dynamicColorEnabled
            ) {
                ToucheZApp(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.startSensors()
    }

    override fun onPause() {
        super.onPause()
        viewModel.stopSensors()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val decor = window.decorView
        val width = decor.width.coerceAtLeast(1).toFloat()
        val height = decor.height.coerceAtLeast(1).toFloat()

        val contact = when (ev.actionMasked) {
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                TouchContact(activePointers = 0, u = 0.5f, v = 0.5f)
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val remaining = (ev.pointerCount - 1).coerceAtLeast(0)
                if (remaining == 0) {
                    TouchContact(activePointers = 0, u = 0.5f, v = 0.5f)
                } else {
                    val upIdx = ev.actionIndex
                    val keepIdx = if (upIdx == 0) 1 else 0
                    val u = (ev.getX(keepIdx) / width).coerceIn(0f, 1f)
                    val v = (ev.getY(keepIdx) / height).coerceIn(0f, 1f)
                    TouchContact(activePointers = remaining, u = u, v = v)
                }
            }
            else -> {
                val u = (ev.rawX / width).coerceIn(0f, 1f)
                val v = (ev.rawY / height).coerceIn(0f, 1f)
                TouchContact(activePointers = ev.pointerCount.coerceAtLeast(1), u = u, v = v)
            }
        }
        viewModel.onTouchEvent(contact)
        return super.dispatchTouchEvent(ev)
    }
}

@Composable
private fun ToucheZApp(viewModel: ForceViewModel) {
    var selectedTab by rememberSaveable { mutableStateOf(AppTab.METER) }
    var activeDemoSubpage by rememberSaveable { mutableStateOf<DemoSubpage?>(null) }
    val config by viewModel.config.collectAsStateWithLifecycle()
    val calState by viewModel.calibrationState.collectAsStateWithLifecycle()

    val isCalibratingOverlay = selectedTab == AppTab.CALIBRATE &&
        calState.phase != dev.forbesii.touchez.engine.CalibrationPhase.INTRO &&
        calState.phase != dev.forbesii.touchez.engine.CalibrationPhase.COMPLETED
    val isInDemoSubpage = selectedTab == AppTab.DEMO && activeDemoSubpage != null
    val hideBottomBar = isCalibratingOverlay || isInDemoSubpage

    val tabBackState = rememberPredictiveBackState()
    HandlePredictiveBack(
        enabled = selectedTab != AppTab.METER && !hideBottomBar,
        state = tabBackState
    ) {
        selectedTab = AppTab.METER
    }
    LaunchedEffect(selectedTab) {
        tabBackState.progress.snapTo(0f)
    }

    Scaffold(
        bottomBar = {
            if (!hideBottomBar) {
                NavigationBar {
                    AppTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = selectedTab == tab,
                            onClick = {
                                if (tab != AppTab.DEMO) {
                                    activeDemoSubpage = null
                                }
                                selectedTab = tab
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        val contentModifier = Modifier.padding(innerPadding)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .predictiveBackContainer(
                        progress = tabBackState.progress.value,
                        swipeEdge = tabBackState.swipeEdge,
                        maxScaleReduction = 0.08f,
                        maxShiftDp = 20.dp
                    )
            ) {
                when (selectedTab) {
                    AppTab.METER -> MeterScreen(
                        snapshotFlow = viewModel.snapshot,
                        waveformFlow = viewModel.waveform,
                        config = config,
                        hasBarometer = viewModel.hasBarometer,
                        onRezeroBaseline = viewModel::rezeroBaseline,
                        onOpenCalibrate = { selectedTab = AppTab.CALIBRATE },
                        modifier = contentModifier
                    )

                    AppTab.DEMO -> DemoScreen(
                        snapshotFlow = viewModel.snapshot,
                        config = config,
                        haptics = viewModel.haptics,
                        activeSubpage = activeDemoSubpage,
                        onSelectSubpage = { activeDemoSubpage = it },
                        bottomBarPadding = if (hideBottomBar) 0.dp else innerPadding.calculateBottomPadding(),
                        modifier = Modifier.fillMaxSize()
                    )

                    AppTab.CALIBRATE -> CalibrationScreen(
                        calState = calState,
                        config = config,
                        hasBarometer = viewModel.hasBarometer,
                        onStart = viewModel::startCalibration,
                        onCancel = viewModel::cancelCalibration,
                        onApplyResult = viewModel::applyCalibrationResult,
                        onResetProfile = {
                            viewModel.updateConfig {
                                val defaults = dev.forbesii.touchez.engine.EngineConfig()
                                it.copy(
                                    tauSec = defaults.tauSec,
                                    spatialMap = defaults.spatialMap,
                                    transientAlphaMap = defaults.transientAlphaMap,
                                    isCalibrated = false
                                )
                            }
                        },
                        modifier = contentModifier
                    )

                    AppTab.SETTINGS -> SettingsScreen(
                        config = config,
                        snapshotFlow = viewModel.snapshot,
                        onUpdateConfig = viewModel::updateConfig,
                        onRezeroBaseline = viewModel::rezeroBaseline,
                        onResetDefaults = viewModel::resetSettingsToDefaults,
                        modifier = contentModifier
                    )
                }
            }
        }
    }
}
