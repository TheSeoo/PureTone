package com.puretone.music

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.puretone.music.data.prefs.FrameRateMode
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.puretone.music.ui.MainViewModel
import com.puretone.music.ui.library.LibraryScaffold
import com.puretone.music.ui.player.NowPlayingScreen
import com.puretone.music.ui.settings.ExcludedFoldersScreen
import com.puretone.music.ui.settings.SettingsScreen
import com.puretone.music.ui.theme.PureToneTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

        setContent {
            val vm: MainViewModel = viewModel()
            val settings by vm.settings.collectAsState()
            PureToneTheme(
                appFontMode = settings.appFontMode,
                enableHaptics = settings.enableHapticFeedback,
            ) {
                val navController = rememberNavController()
                val snackbarHostState = remember { SnackbarHostState() }
                val banner by vm.statusBanner.collectAsState()
                val pendingWriteConsent by vm.pendingWriteConsent.collectAsState()

                val writeConsentLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.StartIntentSenderForResult()
                ) { result ->
                    vm.onWritePermissionResult(result.resultCode == RESULT_OK)
                }

                LaunchedEffect(pendingWriteConsent) {
                    pendingWriteConsent?.let { sender ->
                        writeConsentLauncher.launch(IntentSenderRequest.Builder(sender).build())
                    }
                }

                // Dynamic Display Refresh Rate / LTPO control
                LaunchedEffect(settings.frameRateMode) {
                    applyPreferredRefreshRate(settings.frameRateMode)
                }

                var hasAudioPermission by remember {
                    mutableStateOf(
                        ContextCompat.checkSelfPermission(this, audioPermission) == PackageManager.PERMISSION_GRANTED
                    )
                }

                val permLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { granted ->
                    hasAudioPermission = granted
                    if (granted) vm.loadLibraryOnStartup()
                }

                LaunchedEffect(hasAudioPermission) {
                    if (hasAudioPermission) vm.loadLibraryOnStartup()
                }

                LaunchedEffect(banner) {
                    val msg = banner
                    if (msg != null) {
                        snackbarHostState.showSnackbar(msg)
                        vm.clearBanner()
                    }
                }

                var isPlayerOpen by rememberSaveable { mutableStateOf(false) }

                Box(Modifier.fillMaxSize()) {
                    NavHost(navController = navController, startDestination = "library") {
                        composable("library") {
                            LibraryScaffold(
                                viewModel = vm,
                                hasPermission = hasAudioPermission,
                                onRequestPermission = { permLauncher.launch(audioPermission) },
                                onOpenNowPlaying = { isPlayerOpen = true },
                                onOpenSettings = { navController.navigate("settings") },
                            )
                        }
                        composable("settings") {
                            SettingsScreen(
                                viewModel = vm,
                                onBack = { navController.popBackStack() },
                                onOpenExcludedFolders = { navController.navigate("excluded_folders") },
                            )
                        }
                        composable("excluded_folders") {
                            ExcludedFoldersScreen(
                                viewModel = vm,
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }

                    if (isPlayerOpen) {
                        NowPlayingScreen(
                            viewModel = vm,
                            onDismiss = { isPlayerOpen = false },
                            onOpenSettings = {
                                isPlayerOpen = false
                                navController.navigate("settings")
                            },
                        )
                    }

                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 16.dp),
                    )
                }
            }
        }
    }

    private fun applyPreferredRefreshRate(mode: FrameRateMode) {
        runCatching {
            val lp = window.attributes
            val currentDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display else null
            val supportedModes = currentDisplay?.supportedModes?.toList().orEmpty()
            val activeMode = currentDisplay?.mode
            val sameRes = supportedModes.filter {
                activeMode == null || (it.physicalWidth == activeMode.physicalWidth && it.physicalHeight == activeMode.physicalHeight)
            }
            when (mode) {
                FrameRateMode.AUTO_DYNAMIC, FrameRateMode.HIGH_SMOOTH -> {
                    // Explicitly request peak display mode so custom ROM / OEM per-package 60Hz whitelists
                    // (e.g. Infinity X / OxygenOS / ColorOS) never throttle PureTone or cause 60<->120Hz judder;
                    // hardware LTPO panels still scale down automatically when no frames are submitted.
                    val best = sameRes.maxByOrNull { it.refreshRate }
                    if (best != null) {
                        lp.preferredDisplayModeId = best.modeId
                        lp.preferredRefreshRate = best.refreshRate
                    } else {
                        lp.preferredDisplayModeId = 0
                        lp.preferredRefreshRate = 0f
                    }
                }
                FrameRateMode.BATTERY_60 -> {
                    val target60 = sameRes.minByOrNull { kotlin.math.abs(it.refreshRate - 60f) }
                    if (target60 != null) {
                        lp.preferredDisplayModeId = target60.modeId
                        lp.preferredRefreshRate = target60.refreshRate
                    }
                }
            }
            window.attributes = lp
        }
    }
}
