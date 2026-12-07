package com.blendforge

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.blendforge.ui.EditorViewModel
import com.blendforge.ui.screens.EditorScreen
import com.blendforge.ui.screens.HomeScreen
import com.blendforge.ui.screens.MagicCutoutScreen
import com.blendforge.ui.screens.NewSessionScreen
import com.blendforge.ui.screens.SettingsScreen
import com.blendforge.ui.theme.BlendForgeTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BlendForgeTheme {
                BlendForgeApp()
            }
        }
    }
}

@Composable
private fun BlendForgeApp(viewModel: EditorViewModel = viewModel()) {
    val navController = rememberNavController()
    val ui by viewModel.ui.collectAsState()
    val settings by viewModel.settings.collectAsState()

    NavHost(navController = navController, startDestination = "home") {
        composable("home") {
            HomeScreen(
                projects = ui.projects,
                onStartNewSession = {
                    viewModel.clearStagedSession()
                    navController.navigate("new_session")
                },
                onOpenProject = { id ->
                    viewModel.openProject(id) {
                        navController.navigate("editor")
                    }
                },
                onDeleteProject = { viewModel.deleteProject(it) },
                onOpenSettings = { navController.navigate("settings") }
            )
        }

        composable("new_session") {
            val activity = androidx.compose.ui.platform.LocalContext.current as? ComponentActivity
            NewSessionScreen(
                stagedTopBitmap = ui.stagedTopBitmap,
                stagedBgBitmap = ui.stagedBgBitmap,
                stamps = ui.stamps,
                onPickTopUri = { viewModel.stageTopFromUri(it) },
                onPickBgUri = { viewModel.stageBackgroundFromUri(it) },
                onPickStampAsTop = { stamp ->
                    activity?.lifecycleScope?.launch {
                        val bmp = viewModel.stampRepo.loadStampBitmap(stamp)
                        if (bmp != null) viewModel.stageTopBitmap(bmp)
                    }
                },
                onDone = {
                    viewModel.startSessionFromStaged(
                        onNeedsCutout = {
                            navController.navigate("cutout") {
                                popUpTo("home") { inclusive = false }
                            }
                        },
                        onReadyForEditor = {
                            navController.navigate("editor") {
                                popUpTo("home") { inclusive = false }
                            }
                        }
                    )
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable("cutout") {
            MagicCutoutScreen(
                sourceBitmap = ui.cutoutSourceBitmap,
                maskBytes = ui.cutoutMaskBytes,
                isBusy = ui.isBusy,
                onRunCutout = { viewModel.runMagicCutout(null) },
                onSkip = {
                    viewModel.skipCutout {
                        navController.navigate("editor") {
                            popUpTo("home") { inclusive = false }
                        }
                    }
                },
                onDone = {
                    viewModel.applyCutoutMaskAndFinish {
                        navController.navigate("editor") {
                            popUpTo("home") { inclusive = false }
                        }
                    }
                }
            )
        }

        composable("editor") {
            EditorScreen(
                viewModel = viewModel,
                onNavigateHome = {
                    navController.navigate("home") {
                        popUpTo("home") { inclusive = true }
                    }
                },
                onNavigateNewSession = {
                    viewModel.clearStagedSession()
                    navController.navigate("new_session")
                },
                onNavigateCutout = { navController.navigate("cutout") },
                onNavigateSettings = { navController.navigate("settings") }
            )
        }

        composable("settings") {
            SettingsScreen(
                settings = settings,
                onUpdate = { viewModel.updateSettings(it) },
                onDone = { navController.popBackStack() }
            )
        }
    }
}
