package com.example

import android.opengl.GLSurfaceView
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.MindVerseRenderer
import com.example.ui.ActiveModal
import com.example.ui.AppScreen
import com.example.ui.GameHudOverlay
import com.example.ui.GameModalHost
import com.example.ui.GameViewModel
import com.example.ui.LoadingScreen
import com.example.ui.MainMenuScreen
import com.example.ui.theme.MindVerseTheme

class MainActivity : ComponentActivity() {
    private val viewModel: GameViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MindVerseTheme {
                MindVerseRoot(viewModel = viewModel)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        viewModel.soundEffects.onPause()
        viewModel.savePlayerPosition()
    }

    override fun onResume() {
        super.onResume()
        viewModel.soundEffects.onResume()
    }
}

@Composable
fun MindVerseRoot(viewModel: GameViewModel) {
    val screen by viewModel.screen.collectAsStateWithLifecycle()
    val quality by viewModel.graphicsQuality.collectAsStateWithLifecycle()
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val loadingState by viewModel.loadingState.collectAsStateWithLifecycle()
    val hud by viewModel.hudSnapshot.collectAsStateWithLifecycle()
    val activeModal by viewModel.activeModal.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val isMissionExpanded by viewModel.isMissionTrackerExpanded.collectAsStateWithLifecycle()

    when (screen) {
        AppScreen.MAIN_MENU -> {
            MainMenuScreen(
                selectedQuality = quality,
                progress = progress,
                onSelectQuality = viewModel::setGraphicsQuality,
                onPlayClick = { viewModel.startLoadingWorld(safeModeOnly = false) },
                onResetProgress = viewModel::resetSaveProgress
            )
        }

        AppScreen.LOADING -> {
            BackHandler {
                viewModel.returnToMainMenu()
            }
            LoadingScreen(
                state = loadingState,
                onSafeModeSkip = viewModel::skipToSafeMode
            )
        }

        AppScreen.IN_GAME -> {
            BackHandler {
                if (activeModal != ActiveModal.None) {
                    viewModel.closeModal()
                } else {
                    viewModel.openModal(ActiveModal.Pause)
                }
            }

            val context = LocalContext.current
            val lifecycleOwner = LocalLifecycleOwner.current
            val renderer = remember {
                MindVerseRenderer(
                    soundEffects = viewModel.soundEffects,
                    onHudUpdate = viewModel::updateHudFromRenderer
                )
            }

            LaunchedEffect(Unit) {
                val assets = viewModel.consumePendingAssets() ?: emptyMap()
                renderer.setLoadedAssets(assets, progress)
                viewModel.registerBellCallback { renderer.triggerBellRing() }
            }

            LaunchedEffect(quality) {
                renderer.quality = quality
            }

            LaunchedEffect(progress) {
                renderer.progressState = progress
            }

            LaunchedEffect(activeModal) {
                renderer.isSimulationPaused = activeModal != ActiveModal.None
            }

            val glSurfaceView = remember {
                GLSurfaceView(context).apply {
                    setEGLContextClientVersion(3)
                    setEGLConfigChooser(8, 8, 8, 8, 16, 0)
                    preserveEGLContextOnPause = true
                    setRenderer(renderer)
                    renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                }
            }

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_PAUSE -> {
                            renderer.isSimulationPaused = true
                            viewModel.soundEffects.onPause()
                            glSurfaceView.onPause()
                        }
                        Lifecycle.Event.ON_RESUME -> {
                            renderer.resetTimingOnResume()
                            renderer.isSimulationPaused = activeModal != ActiveModal.None
                            viewModel.soundEffects.onResume()
                            glSurfaceView.onResume()
                        }
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                    glSurfaceView.onPause()
                    glSurfaceView.queueEvent { renderer.release() }
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    factory = { glSurfaceView },
                    modifier = Modifier.fillMaxSize()
                )

                val tasks = remember(progress) { viewModel.buildMissionTasks(progress) }

                GameHudOverlay(
                    hud = hud,
                    progress = progress,
                    tasks = tasks,
                    isMissionExpanded = isMissionExpanded,
                    toastMessage = toastMessage,
                    onJoystickMove = renderer::setJoystickInput,
                    onCameraDrag = renderer::onCameraDrag,
                    onJumpClick = renderer::triggerJump,
                    onInteractClick = viewModel::onInteractPressed,
                    onOpenKnowledgeBook = { viewModel.openModal(ActiveModal.KnowledgeBook) },
                    onOpenInventory = { viewModel.openModal(ActiveModal.Inventory) },
                    onOpenMap = { viewModel.openModal(ActiveModal.VillageMap) },
                    onOpenPause = { viewModel.openModal(ActiveModal.Pause) },
                    onToggleMissionTracker = viewModel::toggleMissionTracker
                )

                val knowledgeEntries = remember(progress) { viewModel.getKnowledgeEntries(progress) }
                val inventoryItems = remember(progress) { viewModel.getInventoryItems(progress) }

                GameModalHost(
                    modal = activeModal,
                    hud = hud,
                    progress = progress,
                    quality = quality,
                    knowledgeEntries = knowledgeEntries,
                    inventoryItems = inventoryItems,
                    onAdvanceDialogue = viewModel::advanceDialogue,
                    onCloseModal = viewModel::closeModal,
                    onSelectQuality = viewModel::setGraphicsQuality,
                    onResetProgress = viewModel::resetSaveProgress,
                    onReturnToMenu = viewModel::returnToMainMenu
                )
            }
        }
    }
}
