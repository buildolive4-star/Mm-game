package com.example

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
import com.example.engine.GlTextureView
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
    val cacheSummary by viewModel.cacheSummary.collectAsStateWithLifecycle()
    val isPreDownloading by viewModel.isPreDownloading.collectAsStateWithLifecycle()
    val hud by viewModel.hudSnapshot.collectAsStateWithLifecycle()
    val activeModal by viewModel.activeModal.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val isMissionExpanded by viewModel.isMissionTrackerExpanded.collectAsStateWithLifecycle()

    when (screen) {
        AppScreen.MAIN_MENU -> {
            MainMenuScreen(
                selectedQuality = quality,
                progress = progress,
                cacheSummary = cacheSummary,
                isPreDownloading = isPreDownloading,
                downloadProgress = loadingState,
                onSelectQuality = viewModel::setGraphicsQuality,
                onPreDownloadAssets = viewModel::preDownloadAllAssets,
                onClearCache = viewModel::clearAssetCache,
                onPlayClick = { viewModel.startLoadingWorld(safeModeOnly = false) },
                onQuickSafeModeClick = { viewModel.startLoadingWorld(safeModeOnly = true) },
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
                val initialAssets = viewModel.consumePendingAssets() ?: emptyMap()
                MindVerseRenderer(
                    soundEffects = viewModel.soundEffects,
                    onHudUpdate = viewModel::updateHudFromRenderer
                ).apply {
                    this.quality = quality
                    setLoadedAssets(initialAssets, progress)
                    viewModel.registerBellCallback { triggerBellRing() }
                }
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

            val glTextureView = remember {
                GlTextureView(context, renderer)
            }

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_PAUSE -> {
                            renderer.isSimulationPaused = true
                            viewModel.soundEffects.onPause()
                            glTextureView.onPause()
                        }
                        Lifecycle.Event.ON_RESUME -> {
                            renderer.resetTimingOnResume()
                            renderer.isSimulationPaused = activeModal != ActiveModal.None
                            viewModel.soundEffects.onResume()
                            glTextureView.onResume()
                        }
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                    glTextureView.onPause()
                    glTextureView.queueEvent { renderer.release() }
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    factory = { glTextureView },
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
