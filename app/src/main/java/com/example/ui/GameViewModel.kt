package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.SoundEffectsManager
import com.example.data.GameRepository
import com.example.data.GraphicsQuality
import com.example.data.HudSnapshot
import com.example.data.InteractableType
import com.example.data.InventoryItem
import com.example.data.KnowledgeEntry
import com.example.data.MateriaMedicaCatalog
import com.example.data.MissionTask
import com.example.data.MissionTaskId
import com.example.data.NpcDialogue
import com.example.data.PlayerProgressState
import com.example.engine.glb.CacheSummary
import com.example.engine.glb.GlbAssetId
import com.example.engine.glb.GlbDownloader
import com.example.engine.glb.LoadedGlbData
import com.example.engine.glb.LoadingProgressState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppScreen {
    MAIN_MENU,
    LOADING,
    IN_GAME
}

sealed interface ActiveModal {
    data object None : ActiveModal
    data object KnowledgeBook : ActiveModal
    data object Inventory : ActiveModal
    data object VillageMap : ActiveModal
    data object Pause : ActiveModal
    data object MissionComplete : ActiveModal
    data object Zone02Entered : ActiveModal
    data class Dialogue(val dialogue: NpcDialogue, val pageIndex: Int = 0) : ActiveModal
}

class GameViewModel @JvmOverloads constructor(
    application: Application
) : AndroidViewModel(application) {

    private val repository = GameRepository(application)
    private val downloader = GlbDownloader(application)
    val soundEffects = SoundEffectsManager()

    private val _screen = MutableStateFlow(AppScreen.MAIN_MENU)
    val screen: StateFlow<AppScreen> = _screen.asStateFlow()

    private val _loadingState = MutableStateFlow(LoadingProgressState())
    val loadingState: StateFlow<LoadingProgressState> = _loadingState.asStateFlow()

    private val _cacheSummary = MutableStateFlow(CacheSummary(0, GlbAssetId.entries.size, 0f))
    val cacheSummary: StateFlow<CacheSummary> = _cacheSummary.asStateFlow()

    private val _isPreDownloading = MutableStateFlow(false)
    val isPreDownloading: StateFlow<Boolean> = _isPreDownloading.asStateFlow()

    private val _hudSnapshot = MutableStateFlow(HudSnapshot())
    val hudSnapshot: StateFlow<HudSnapshot> = _hudSnapshot.asStateFlow()

    private val _activeModal = MutableStateFlow<ActiveModal>(ActiveModal.None)
    val activeModal: StateFlow<ActiveModal> = _activeModal.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _isMissionTrackerExpanded = MutableStateFlow(true)
    val isMissionTrackerExpanded: StateFlow<Boolean> = _isMissionTrackerExpanded.asStateFlow()

    val graphicsQuality: StateFlow<GraphicsQuality> = repository.graphicsQualityFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), GraphicsQuality.MEDIUM)

    val progress: StateFlow<PlayerProgressState> = repository.progressFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), PlayerProgressState())

    private var loadingJob: Job? = null
    private var preDownloadJob: Job? = null
    private var toastJob: Job? = null
    private var pendingBellCallback: (() -> Unit)? = null

    @Volatile
    var pendingGlbAssets: Map<GlbAssetId, LoadedGlbData>? = null
        private set

    init {
        refreshCacheSummary()
    }

    fun refreshCacheSummary() {
        viewModelScope.launch {
            _cacheSummary.value = withContext(Dispatchers.IO) {
                downloader.getCacheSummary()
            }
        }
    }

    fun preDownloadAllAssets() {
        if (_isPreDownloading.value) return
        soundEffects.playUiClick()
        _isPreDownloading.value = true
        _loadingState.value = LoadingProgressState(
            statusLines = listOf("Starting background 3D asset download...")
        )
        preDownloadJob?.cancel()
        preDownloadJob = viewModelScope.launch {
            try {
                val summary = downloader.downloadOnlyAllAssets { state ->
                    _loadingState.value = state
                }
                _cacheSummary.value = summary
            } finally {
                _isPreDownloading.value = false
            }
        }
    }

    fun clearAssetCache() {
        if (_isPreDownloading.value) return
        soundEffects.playUiClick()
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                downloader.clearCorruptOrAllCache()
            }
            refreshCacheSummary()
        }
    }

    fun setGraphicsQuality(quality: GraphicsQuality) {
        soundEffects.playUiClick()
        viewModelScope.launch {
            repository.setGraphicsQuality(quality)
        }
    }

    fun startLoadingWorld(safeModeOnly: Boolean = false) {
        soundEffects.playUiClick()
        preDownloadJob?.cancel()
        _isPreDownloading.value = false
        loadingJob?.cancel()
        _screen.value = AppScreen.LOADING
        _loadingState.value = LoadingProgressState()
        loadingJob = viewModelScope.launch {
            val loaded = downloader.loadAllAssets(safeModeOnly) { state ->
                _loadingState.value = state
            }
            pendingGlbAssets = loaded
            _cacheSummary.value = withContext(Dispatchers.IO) { downloader.getCacheSummary() }
            delay(250L)
            _screen.value = AppScreen.IN_GAME
        }
    }

    fun skipToSafeMode() {
        soundEffects.playUiClick()
        loadingJob?.cancel()
        // Clear any partially loaded bitmaps/arrays before entering Safe Mode
        pendingGlbAssets?.values?.forEach { it.freeCpuCaches() }
        pendingGlbAssets = emptyMap()
        _loadingState.value = LoadingProgressState(
            progressPercent = 100,
            statusLines = listOf("Safe Mode active: launching Ancient Village..."),
            isFinished = true,
            usedSafeMode = true
        )
        _screen.value = AppScreen.IN_GAME
    }

    fun consumePendingAssets(): Map<GlbAssetId, LoadedGlbData>? {
        val ref = pendingGlbAssets
        pendingGlbAssets = null
        return ref
    }

    fun updateHudFromRenderer(snapshot: HudSnapshot) {
        _hudSnapshot.value = snapshot
        val current = progress.value
        if (snapshot.enteredSquare && !current.exploredSquare) {
            completeTask(MissionTaskId.EXPLORE_SQUARE, snapshot.playerX, snapshot.playerZ)
        }
        if (snapshot.reachedAshram && !current.locatedAshram) {
            completeTask(MissionTaskId.LOCATE_ASHRAM, snapshot.playerX, snapshot.playerZ)
        }
    }

    fun registerBellCallback(cb: () -> Unit) {
        pendingBellCallback = cb
    }

    fun onInteractPressed() {
        val prompt = _hudSnapshot.value.nearbyInteractable ?: return
        soundEffects.playUiClick()
        val snap = _hudSnapshot.value
        when (prompt.type) {
            InteractableType.NPC_RISHI_VEDANT -> {
                val dlg = MateriaMedicaCatalog.getDialogue(prompt.type, progress.value)
                _activeModal.value = ActiveModal.Dialogue(dlg, 0)
                if (!progress.value.spokeRishiVedant) {
                    completeTask(MissionTaskId.SPEAK_RISHI_VEDANT, snap.playerX, snap.playerZ)
                }
            }
            InteractableType.NPC_MAHARAJ_RUDRASEN,
            InteractableType.NPC_CHANDRAPAL,
            InteractableType.NPC_VILLAGE_GUARD -> {
                val dlg = MateriaMedicaCatalog.getDialogue(prompt.type, progress.value)
                _activeModal.value = ActiveModal.Dialogue(dlg, 0)
            }
            InteractableType.KNOWLEDGE_SCROLL_01 -> {
                soundEffects.playScrollCollect()
                completeTask(MissionTaskId.COLLECT_SCROLL_01, snap.playerX, snap.playerZ)
                _activeModal.value = ActiveModal.KnowledgeBook
            }
            InteractableType.TEMPLE_BELL -> {
                soundEffects.playTempleBell()
                pendingBellCallback?.invoke()
                completeTask(MissionTaskId.RING_TEMPLE_BELL, snap.playerX, snap.playerZ)
            }
            InteractableType.NORTH_EXIT_GATE -> {
                if (progress.value.isMission01Complete) {
                    _activeModal.value = ActiveModal.Zone02Entered
                } else {
                    showToast("North Gate sealed! Complete all 5 Mission 01 tasks (${progress.value.completedCount}/5).")
                }
            }
        }
    }

    fun advanceDialogue() {
        val current = _activeModal.value as? ActiveModal.Dialogue ?: return
        soundEffects.playUiClick()
        if (current.pageIndex + 1 < current.dialogue.lines.size) {
            _activeModal.value = current.copy(pageIndex = current.pageIndex + 1)
        } else {
            _activeModal.value = ActiveModal.None
        }
    }

    fun openModal(modal: ActiveModal) {
        soundEffects.playUiClick()
        _activeModal.value = modal
    }

    fun closeModal() {
        soundEffects.playUiClick()
        _activeModal.value = ActiveModal.None
    }

    fun toggleMissionTracker() {
        soundEffects.playUiClick()
        _isMissionTrackerExpanded.value = !_isMissionTrackerExpanded.value
    }

    fun savePlayerPosition() {
        val snap = _hudSnapshot.value
        val cur = progress.value
        viewModelScope.launch {
            repository.saveProgress(cur.copy(savedX = snap.playerX, savedZ = snap.playerZ))
        }
    }

    fun returnToMainMenu() {
        soundEffects.playUiClick()
        savePlayerPosition()
        _activeModal.value = ActiveModal.None
        _screen.value = AppScreen.MAIN_MENU
    }

    fun resetSaveProgress() {
        soundEffects.playUiClick()
        viewModelScope.launch {
            repository.resetProgress()
            _activeModal.value = ActiveModal.None
            showToast("Progress reset. Aryaveer starts fresh at South Gate!")
        }
    }

    fun buildMissionTasks(state: PlayerProgressState): List<MissionTask> {
        return MateriaMedicaCatalog.defaultTasks.map { t ->
            val done = when (t.id) {
                MissionTaskId.EXPLORE_SQUARE -> state.exploredSquare
                MissionTaskId.LOCATE_ASHRAM -> state.locatedAshram
                MissionTaskId.SPEAK_RISHI_VEDANT -> state.spokeRishiVedant
                MissionTaskId.COLLECT_SCROLL_01 -> state.collectedScroll01
                MissionTaskId.RING_TEMPLE_BELL -> state.rangTempleBell
            }
            t.copy(completed = done)
        }
    }

    fun getKnowledgeEntries(state: PlayerProgressState): List<KnowledgeEntry> {
        return listOf(MateriaMedicaCatalog.aconitumEntry.copy(unlocked = state.collectedScroll01))
    }

    fun getInventoryItems(state: PlayerProgressState): List<InventoryItem> {
        val list = mutableListOf(
            InventoryItem(
                id = "ashram_satchel",
                name = "Scholar's Herbal Satchel",
                subtitle = "Quest Gear",
                description = "A woven midnight-indigo satchel bestowed for gathering botanical scrolls across the Realm.",
                quantity = 1
            )
        )
        if (state.collectedScroll01) {
            list.add(
                InventoryItem(
                    id = "scroll_aconitum",
                    name = "Knowledge Scroll #01: Aconitum Napellus",
                    subtitle = "Materia Medica Relic",
                    description = "Ancient botanical parchment sealed in optical crystal, detailing Ranunculaceae morphology and classical monographs.",
                    quantity = 1
                )
            )
        }
        return list
    }

    private fun completeTask(taskId: MissionTaskId, px: Float, pz: Float) {
        viewModelScope.launch {
            val cur = progress.value
            val task = MateriaMedicaCatalog.defaultTasks.first { it.id == taskId }
            val updated = when (taskId) {
                MissionTaskId.EXPLORE_SQUARE -> if (cur.exploredSquare) return@launch else cur.copy(exploredSquare = true, xp = cur.xp + task.xpReward)
                MissionTaskId.LOCATE_ASHRAM -> if (cur.locatedAshram) return@launch else cur.copy(locatedAshram = true, xp = cur.xp + task.xpReward)
                MissionTaskId.SPEAK_RISHI_VEDANT -> if (cur.spokeRishiVedant) return@launch else cur.copy(spokeRishiVedant = true, xp = cur.xp + task.xpReward)
                MissionTaskId.COLLECT_SCROLL_01 -> if (cur.collectedScroll01) return@launch else cur.copy(collectedScroll01 = true, xp = cur.xp + task.xpReward)
                MissionTaskId.RING_TEMPLE_BELL -> if (cur.rangTempleBell) return@launch else cur.copy(rangTempleBell = true, xp = cur.xp + task.xpReward)
            }.copy(savedX = px, savedZ = pz)

            val finalState = if (updated.isMission01Complete && !updated.missionBonusAwarded) {
                updated.copy(xp = updated.xp + 100, missionBonusAwarded = true)
            } else {
                updated
            }

            repository.saveProgress(finalState)
            showToast("+${task.xpReward} XP • ${task.title}")

            if (finalState.isMission01Complete && !cur.missionBonusAwarded) {
                soundEffects.playScrollCollect()
                if (_activeModal.value == ActiveModal.None) {
                    _activeModal.value = ActiveModal.MissionComplete
                }
            }
        }
    }

    private fun showToast(message: String) {
        toastJob?.cancel()
        toastJob = viewModelScope.launch {
            _toastMessage.value = message
            delay(3200L)
            _toastMessage.value = null
        }
    }

    override fun onCleared() {
        super.onCleared()
        soundEffects.release()
    }
}
