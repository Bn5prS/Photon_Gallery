package com.inferno.gallery.ui

import android.app.Application
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.inferno.gallery.data.DockPosition
import com.inferno.gallery.data.DockStyle
import com.inferno.gallery.data.ExcludedPathRule
import com.inferno.gallery.data.IndexingProgressManager
import com.inferno.gallery.data.MemoriesCarouselStyle
import com.inferno.gallery.data.PillLabelMode
import com.inferno.gallery.data.PinnedAlbumsStyle
import com.inferno.gallery.data.SettingsRepository
import com.inferno.gallery.data.TimelineLayoutMode
import com.inferno.gallery.data.ai.AiIndexCleanupManager
import com.inferno.gallery.data.ai.AiIndexingFeature
import com.inferno.gallery.data.ai.AiIndexingFolderConfig
import com.inferno.gallery.data.ai.AiIndexingSupport
import com.inferno.gallery.data.ai.ExcludedAiDataSummary
import com.inferno.gallery.data.ai.FaceClusteringManager
import com.inferno.gallery.data.ai.FaceRecognitionEngine
import com.inferno.gallery.data.ai.OcrEngine
import com.inferno.gallery.data.ai.SmartSearchEngine
import com.inferno.gallery.data.autoCheckUpdatesFlow
import com.inferno.gallery.data.db.DatabaseProvider
import com.inferno.gallery.data.hdrDisplayEnabledFlow
import com.inferno.gallery.data.model.ExifStripAction
import com.inferno.gallery.data.motionStyleFlow
import com.inferno.gallery.data.showAlbumSizeFlow
import com.inferno.gallery.data.updateAutoCheckUpdates
import com.inferno.gallery.data.updateHdrDisplayEnabled
import com.inferno.gallery.data.updateMotionStyle
import com.inferno.gallery.data.updateShowAlbumSize
import com.inferno.gallery.data.updateViewerBlurEffect
import com.inferno.gallery.data.updateViewerFilmstripEnabled
import com.inferno.gallery.data.updateViewerTextSelectionEnabled
import com.inferno.gallery.data.updateViewerZoomMinimapEnabled
import com.inferno.gallery.data.viewerBlurEffectFlow
import com.inferno.gallery.data.viewerFilmstripEnabledFlow
import com.inferno.gallery.data.viewerTextSelectionEnabledFlow
import com.inferno.gallery.data.viewerZoomMinimapEnabledFlow
import com.inferno.gallery.ui.model.SelectionDockAction
import com.inferno.gallery.ui.model.ViewerToolbarAction
import com.inferno.gallery.update.UpdateManager
import com.inferno.gallery.update.UpdateState
import com.inferno.gallery.workers.AutoCleanTrashWorker
import com.inferno.gallery.workers.FaceIndexWorker
import com.inferno.gallery.workers.FaceModelDownloadWorker
import com.inferno.gallery.workers.ModelDownloadWorker
import com.inferno.gallery.workers.OcrIndexWorker
import com.inferno.gallery.workers.OcrModelDownloadWorker
import com.inferno.gallery.workers.SmartSearchIndexWorker
import com.inferno.gallery.workers.UpdateCheckWorker
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = SettingsRepository.getInstance(application)
    private val db = DatabaseProvider.getDatabase(application)

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _useAmoledBlack = MutableStateFlow(true)
    val useAmoledBlack: StateFlow<Boolean> = _useAmoledBlack.asStateFlow()

    private val _appLockEnabled = MutableStateFlow(false)
    val appLockEnabled: StateFlow<Boolean> = _appLockEnabled.asStateFlow()

    private val _appLockBiometricEnabled = MutableStateFlow(true)
    val appLockBiometricEnabled: StateFlow<Boolean> = _appLockBiometricEnabled.asStateFlow()

    private val _appLockTimeoutSeconds = MutableStateFlow(0)
    val appLockTimeoutSeconds: StateFlow<Int> = _appLockTimeoutSeconds.asStateFlow()

    private val _defaultStartupTab = MutableStateFlow("photos")
    val defaultStartupTab: StateFlow<String> = _defaultStartupTab.asStateFlow()

    init {
        viewModelScope.launch {
            repository.migrateThemeDefaultsIfNeeded()
            repository.onboardingV210CompletedFlow.first()
            repository.onboardingCompletedFlow.first()
            val autoClean = repository.autoCleanTrashEnabledFlow.first()
            val days = repository.autoCleanTrashDaysFlow.first()
            setupAutoCleanTrashWorker(autoClean, days)
            // Pre-warm theme and lock preferences so UI doesn't experience cold-start flips or flashes
            _useAmoledBlack.value = repository.useAmoledBlackFlow.first()
            _appLockEnabled.value = repository.appLockEnabledFlow.first()
            _appLockBiometricEnabled.value = repository.appLockBiometricEnabledFlow.first()
            _appLockTimeoutSeconds.value = repository.appLockTimeoutSecondsFlow.first()
            _defaultStartupTab.value = repository.defaultStartupTabFlow.first()
            repository.themeModeFlow.first()
            repository.useMaterialYouFlow.first()
            repository.colorPresetNameFlow.first()
            repository.appSeedColorFlow.first()
            repository.motionStyleFlow.first()
            _isLoading.value = false
        }

        viewModelScope.launch {
            repository.defaultStartupTabFlow.collect {
                _defaultStartupTab.value = it
            }
        }

        viewModelScope.launch {
            repository.useAmoledBlackFlow.collect {
                _useAmoledBlack.value = it
            }
        }

        viewModelScope.launch {
            repository.appLockEnabledFlow.collect {
                _appLockEnabled.value = it
            }
        }

        viewModelScope.launch {
            repository.appLockBiometricEnabledFlow.collect {
                _appLockBiometricEnabled.value = it
            }
        }

        viewModelScope.launch {
            repository.appLockTimeoutSecondsFlow.collect {
                _appLockTimeoutSeconds.value = it
            }
        }

        viewModelScope.launch {
            WorkManager.getInstance(application)
                .getWorkInfosForUniqueWorkFlow("ModelDownloadWorker")
                .collect { workInfos ->
                    val workInfo = workInfos.firstOrNull()
                    if (workInfo?.state == WorkInfo.State.SUCCEEDED) {
                        repository.updateSmartSearchAutoIndex(true)
                    }
                }
        }
    }

    val themeMode: StateFlow<ThemeMode> = repository.themeModeFlow.map { modeString ->
        try {
            ThemeMode.valueOf(modeString)
        } catch (e: IllegalArgumentException) {
            ThemeMode.DARK
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ThemeMode.DARK
    )

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            repository.updateThemeMode(mode.name)
        }
    }

    val timelineLayoutMode: StateFlow<TimelineLayoutMode> = repository.timelineLayoutModeFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = TimelineLayoutMode.STANDARD_GRID
    )

    fun setTimelineLayoutMode(mode: TimelineLayoutMode) {
        viewModelScope.launch {
            repository.updateTimelineLayoutMode(mode)
        }
    }

    val photoStacksEnabled: StateFlow<Boolean> = repository.photoStacksEnabledFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = true
    )

    fun setPhotoStacksEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updatePhotoStacksEnabled(enabled)
        }
    }

    val typographyStyle: StateFlow<String> = repository.typographyStyleFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = "expressive"
    )

    fun setTypographyStyle(style: String) {
        viewModelScope.launch {
            repository.updateTypographyStyle(style)
        }
    }

    val useSystemFont: StateFlow<Boolean> = repository.useSystemFontFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    fun setUseSystemFont(use: Boolean) {
        viewModelScope.launch {
            repository.updateUseSystemFont(use)
        }
    }

    val fontScale: StateFlow<Float> = repository.fontScaleFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 1.0f
    )

    fun setFontScale(scale: Float) {
        viewModelScope.launch {
            repository.updateFontScale(scale)
        }
    }

    val secureRecentsEnabled: StateFlow<Boolean> = repository.secureRecentsEnabledFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    fun setSecureRecentsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSecureRecentsEnabled(enabled)
        }
    }

    val hapticsEnabled: StateFlow<Boolean> = repository.hapticsEnabledFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = true
    )

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateHapticsEnabled(enabled)
        }
    }

    val hapticsStrength: StateFlow<Float> = repository.hapticsStrengthFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0.5f
    )

    fun setHapticsStrength(strength: Float) {
        viewModelScope.launch {
            repository.updateHapticsStrength(strength)
        }
    }

    val viewerToolbarActions: StateFlow<List<String>> = repository.viewerToolbarActionsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ViewerToolbarAction.DEFAULTS
    )

    val selectionDockActions: StateFlow<List<String>> = repository.selectionDockActionsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SelectionDockAction.DEFAULTS
    )

    fun updateViewerToolbarActions(actions: List<String>) {
        viewModelScope.launch {
            repository.updateViewerToolbarActions(actions)
        }
    }

    fun updateSelectionDockActions(actions: List<String>) {
        viewModelScope.launch {
            repository.updateSelectionDockActions(actions)
        }
    }

    fun resetViewerToolbarActions() {
        viewModelScope.launch {
            repository.resetViewerToolbarActions()
        }
    }

    fun resetSelectionDockActions() {
        viewModelScope.launch {
            repository.resetSelectionDockActions()
        }
    }

    val useMaterialYou: StateFlow<Boolean> = repository.useMaterialYouFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    )

    fun setUseMaterialYou(use: Boolean) {
        viewModelScope.launch {
            repository.updateUseMaterialYou(use)
        }
    }

    val colorPresetName: StateFlow<String> = repository.colorPresetNameFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "dynamic" else "default_blue"
    )

    fun setColorPresetName(name: String) {
        viewModelScope.launch {
            repository.updateColorPresetName(name)
        }
    }

    fun setUseAmoledBlack(use: Boolean) {
        _useAmoledBlack.value = use
        viewModelScope.launch {
            repository.updateUseAmoledBlack(use)
        }
    }

    val motionStyle: StateFlow<String> = repository.motionStyleFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = "expressive"
    )

    fun setMotionStyle(style: String) {
        viewModelScope.launch {
            repository.updateMotionStyle(style)
        }
    }

    val appSeedColor: StateFlow<Int> = repository.appSeedColorFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0xFF0A6EFF.toInt() // Default Photon Blue
    )

    fun setAppSeedColor(color: Int) {
        viewModelScope.launch {
            repository.updateAppSeedColor(color)
        }
    }

    val themePaletteStyle: StateFlow<String> = repository.themePaletteStyleFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = "TonalSpot"
    )

    fun setThemePaletteStyle(style: String) {
        viewModelScope.launch {
            repository.updateThemePaletteStyle(style)
        }
    }

    val themeContrastLevel: StateFlow<Float> = repository.themeContrastLevelFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0f
    )

    fun setThemeContrastLevel(level: Float) {
        viewModelScope.launch {
            repository.updateThemeContrastLevel(level)
        }
    }

    val invertThemeColors: StateFlow<Boolean> = repository.invertThemeColorsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    fun setInvertThemeColors(invert: Boolean) {
        viewModelScope.launch {
            repository.updateInvertThemeColors(invert)
        }
    }

    val animateThemeTransitions: StateFlow<Boolean> = repository.animateThemeTransitionsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = true
    )

    fun setAnimateThemeTransitions(animate: Boolean) {
        viewModelScope.launch { repository.updateAnimateThemeTransitions(animate) }
    }

    val useFullScreen: StateFlow<Boolean> = repository.useFullScreenFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    fun setUseFullScreen(use: Boolean) {
        viewModelScope.launch {
            repository.updateUseFullScreen(use)
        }
    }

    val showHiddenAlbums: StateFlow<Boolean> = repository.showHiddenAlbumsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    fun setShowHiddenAlbums(show: Boolean) {
        viewModelScope.launch {
            repository.updateShowHiddenAlbums(show)
        }
    }

    val showEmptyAlbums: StateFlow<Boolean> = repository.showEmptyAlbumsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    fun setShowEmptyAlbums(show: Boolean) {
        viewModelScope.launch {
            repository.updateShowEmptyAlbums(show)
        }
    }

    val showMemories: StateFlow<Boolean> = repository.showMemoriesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    fun setShowMemories(show: Boolean) {
        viewModelScope.launch {
            repository.updateShowMemories(show)
        }
    }

    val memoriesDismissed: StateFlow<Boolean> = repository.memoriesDismissedFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    fun restoreMemoriesBanner() {
        viewModelScope.launch {
            repository.updateMemoriesDismissed(false)
        }
    }

    val memoriesCarouselStyle: StateFlow<MemoriesCarouselStyle> = repository.memoriesCarouselStyleFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MemoriesCarouselStyle.SPOTLIGHT
    )

    fun setMemoriesCarouselStyle(style: MemoriesCarouselStyle) {
        viewModelScope.launch {
            repository.updateMemoriesCarouselStyle(style)
        }
    }

    val pinnedAlbumsStyle: StateFlow<PinnedAlbumsStyle> = repository.pinnedAlbumsStyleFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PinnedAlbumsStyle.DEFAULT
    )

    fun setPinnedAlbumsStyle(style: PinnedAlbumsStyle) {
        viewModelScope.launch {
            repository.updatePinnedAlbumsStyle(style)
        }
    }

    val dockStyle: StateFlow<DockStyle> = repository.dockStyleFlow.map { modeString ->
        try {
            DockStyle.valueOf(modeString)
        } catch (e: IllegalArgumentException) {
            DockStyle.PILL
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DockStyle.PILL
    )

    fun setDockStyle(style: DockStyle) {
        viewModelScope.launch {
            repository.updateDockStyle(style)
        }
    }

    val dockPosition: StateFlow<DockPosition> = repository.dockPositionFlow.map { posString ->
        try {
            DockPosition.valueOf(posString)
        } catch (e: IllegalArgumentException) {
            DockPosition.BOTTOM_CENTER
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DockPosition.BOTTOM_CENTER
    )

    fun setDockPosition(position: DockPosition) {
        viewModelScope.launch {
            repository.updateDockPosition(position)
        }
    }

    val showVideosInDock: StateFlow<Boolean> = repository.showVideosInDockFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    fun setShowVideosInDock(show: Boolean) {
        viewModelScope.launch {
            repository.updateShowVideosInDock(show)
            if (!show && _defaultStartupTab.value == "videos") {
                _defaultStartupTab.value = "photos"
                repository.updateDefaultStartupTab("photos")
            }
        }
    }

    val showPillLabels: StateFlow<Boolean> = repository.showPillLabelsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    val pillLabelMode: StateFlow<PillLabelMode> = repository.pillLabelModeFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PillLabelMode.ICONS_ONLY
    )

    fun setShowPillLabels(show: Boolean) {
        viewModelScope.launch {
            repository.updateShowPillLabels(show)
        }
    }

    fun setPillLabelMode(mode: PillLabelMode) {
        viewModelScope.launch {
            repository.updatePillLabelMode(mode)
        }
    }

    val thumbnailCornerRadius: StateFlow<Float> = repository.thumbnailCornerRadiusFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0f
    )

    fun setThumbnailCornerRadius(radius: Float) {
        viewModelScope.launch {
            repository.updateThumbnailCornerRadius(radius.coerceIn(0f, 16f))
        }
    }

    val aiIndexingConfig: StateFlow<AiIndexingFolderConfig> = repository.aiIndexingFolderConfigFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AiIndexingFolderConfig()
    )

    val galleryExcludedFolders: StateFlow<Set<String>> = repository.excludedFoldersFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptySet()
    )

    val galleryExcludedPathRules: StateFlow<List<ExcludedPathRule>> = repository.excludedPathRulesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val imageBucketCounts: StateFlow<Map<String, Int>> = db.mediaDao().observeImageBucketCounts()
        .map { list -> list.associate { it.bucketName to it.photoCount } }
        .flowOn(Dispatchers.IO)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyMap()
        )

    private val _cleanupRefreshTick = MutableStateFlow(0)

    val excludedAiDataSummary: StateFlow<ExcludedAiDataSummary> = combine(
        aiIndexingConfig,
        galleryExcludedFolders,
        _cleanupRefreshTick
    ) { config, excluded, _ ->
        config to excluded
    }.map { (config, excluded) ->
        AiIndexCleanupManager.getExcludedIndexedSummary(db, config, excluded)
    }.flowOn(Dispatchers.IO).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ExcludedAiDataSummary()
    )

    fun setAiRespectGalleryExcluded(respect: Boolean) {
        viewModelScope.launch {
            repository.updateAiRespectGalleryExcluded(respect)
        }
    }

    fun setAiFolderIncluded(feature: AiIndexingFeature?, folderName: String, included: Boolean) {
        viewModelScope.launch {
            repository.setAiFolderIncluded(feature, folderName, included)
        }
    }

    fun setAiAutoScanNewFolders(enabled: Boolean, knownBuckets: Collection<String>) {
        viewModelScope.launch {
            repository.updateAiAutoScanNewFolders(enabled, knownBuckets)
        }
    }

    fun setAllAiFoldersSelection(scanAll: Boolean) {
        viewModelScope.launch {
            repository.setAllAiFoldersSelection(scanAll)
        }
    }

    fun purgeExcludedAiData(feature: AiIndexingFeature? = null, onComplete: (Int) -> Unit = {}) {
        viewModelScope.launch {
            val wm = WorkManager.getInstance(getApplication())
            if (feature == null || feature == AiIndexingFeature.SMART_SEARCH) {
                wm.cancelUniqueWork("SmartSearchIndexWorker")
            }
            if (feature == null || feature == AiIndexingFeature.FACE_RECOGNITION) {
                wm.cancelUniqueWork("FaceIndexWorker")
            }
            if (feature == null || feature == AiIndexingFeature.OCR_TEXT) {
                wm.cancelUniqueWork("OcrIndexWorker")
            }
            val config = repository.aiIndexingFolderConfigFlow.first()
            val excluded = repository.excludedFoldersFlow.first()
            val removed = AiIndexCleanupManager.purgeExcludedAiData(
                context = getApplication(),
                db = db,
                config = config,
                galleryExcluded = excluded,
                feature = feature
            )
            _cleanupRefreshTick.value++
            onComplete(removed)
        }
    }

    val totalImagesCount: StateFlow<Int> = db.mediaDao().observeTotalImageCount().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0
    )

    val totalOcrImagesCount: StateFlow<Int> = AiIndexingSupport.observeEligibleTotalCount(
        db = db,
        feature = AiIndexingFeature.OCR_TEXT,
        configFlow = repository.aiIndexingFolderConfigFlow,
        galleryExcludedFlow = repository.excludedFoldersFlow
    ).flowOn(Dispatchers.IO).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0
    )

    val unindexedOcrImagesCount: StateFlow<Int> = AiIndexingSupport.observeEligibleUnindexedCount(
        db = db,
        feature = AiIndexingFeature.OCR_TEXT,
        configFlow = repository.aiIndexingFolderConfigFlow,
        galleryExcludedFlow = repository.excludedFoldersFlow
    ).flowOn(Dispatchers.IO).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0
    )

    val ocrProgress = IndexingProgressManager.ocrProgress

    val ocrIndexingEnabled: StateFlow<Boolean> = repository.ocrIndexingEnabledFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = true
    )

    val ocrModelDownloaded: StateFlow<Boolean> = flow {
        val engine = OcrEngine.getInstance(getApplication())
        while (true) {
            emit(engine.isModelDownloaded())
            delay(5000)
        }
    }.flowOn(Dispatchers.IO).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    val ocrModelDownloadWorkInfo: Flow<WorkInfo?> = WorkManager.getInstance(application)
        .getWorkInfosForUniqueWorkFlow(OcrModelDownloadWorker.UNIQUE_WORK_NAME)
        .map { it.firstOrNull() }

    val ocrMigrationPromptShown: StateFlow<Boolean> = repository.ocrMigrationPromptShownFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = true
    )

    fun dismissOcrMigrationPrompt() {
        viewModelScope.launch {
            repository.markOcrMigrationPromptShown()
        }
    }

    fun acceptOcrMigrationDownload() {
        viewModelScope.launch {
            repository.markOcrMigrationPromptShown()
            startOcrModelDownload()
        }
    }

    fun startOcrModelDownload() {
        val request = OneTimeWorkRequestBuilder<OcrModelDownloadWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()
        WorkManager.getInstance(getApplication()).enqueueUniqueWork(
            OcrModelDownloadWorker.UNIQUE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun cancelOcrModelDownload() {
        WorkManager.getInstance(getApplication()).cancelUniqueWork(
            OcrModelDownloadWorker.UNIQUE_WORK_NAME
        )
    }

    fun deleteOcrModel() {
        viewModelScope.launch(Dispatchers.IO) {
            stopOcrIndexing()
            cancelOcrModelDownload()
            OcrEngine.getInstance(getApplication()).deleteModels()
        }
    }

    fun setOcrIndexingEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateOcrIndexingEnabled(enabled)
            if (enabled) {
                val ocrEngine = OcrEngine.getInstance(getApplication())
                if (!ocrEngine.isModelDownloaded()) {
                    startOcrModelDownload()
                    return@launch
                }
                val hasUnindexed = withContext(Dispatchers.IO) {
                    val (cfg, exc) = AiIndexingSupport.loadScope(getApplication())
                    AiIndexingSupport.getEligibleUnindexedOcrCount(db, cfg, exc) > 0
                }
                if (hasUnindexed) {
                    startOcrIndexing()
                }
            } else {
                stopOcrIndexing()
            }
        }
    }

    val ocrIndexWorkInfo: Flow<WorkInfo?> = WorkManager.getInstance(application)
        .getWorkInfosForUniqueWorkFlow("OcrIndexWorker")
        .map { it.firstOrNull() }

    fun startOcrIndexing() {
        viewModelScope.launch(Dispatchers.IO) {
            val ocrEngine = OcrEngine.getInstance(getApplication())
            if (!ocrEngine.isModelDownloaded()) {
                startOcrModelDownload()
                return@launch
            }
            val request = OneTimeWorkRequestBuilder<OcrIndexWorker>()
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
            WorkManager.getInstance(getApplication()).enqueueUniqueWork("OcrIndexWorker", ExistingWorkPolicy.REPLACE, request)
        }
    }

    fun stopOcrIndexing() {
        viewModelScope.launch {
            WorkManager.getInstance(getApplication()).cancelUniqueWork("OcrIndexWorker")
        }
    }

    fun rebuildOcrIndex() {
        viewModelScope.launch {
            val ocrEngine = OcrEngine.getInstance(getApplication())
            db.mediaDao().resetOcrIndexStatus()
            withContext(Dispatchers.IO) {
                db.openHelper.writableDatabase.execSQL("DELETE FROM image_fts")
                db.mediaDao().clearDocumentClassifications()
                db.ocrLayoutDao().clearAll()
            }
            if (!ocrEngine.isModelDownloaded()) {
                startOcrModelDownload()
                return@launch
            }
            val request = OneTimeWorkRequestBuilder<OcrIndexWorker>()
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
            WorkManager.getInstance(getApplication()).enqueueUniqueWork("OcrIndexWorker", ExistingWorkPolicy.REPLACE, request)
        }
    }

    val stripMetadataOnShare: StateFlow<Boolean> = repository.stripMetadataOnShareFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    fun setStripMetadataOnShare(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateStripMetadataOnShare(enabled)
        }
    }

    val exifStripAction: StateFlow<ExifStripAction> = repository.exifStripActionFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ExifStripAction.ASK_EVERY_TIME
    )

    fun setExifStripAction(action: ExifStripAction) {
        viewModelScope.launch {
            repository.setExifStripAction(action)
        }
    }

    // ── Smart Search Integration ──

    val smartSearchAutoIndex: StateFlow<Boolean> = repository.smartSearchAutoIndexFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    fun setSmartSearchAutoIndex(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSmartSearchAutoIndex(enabled)
            if (enabled) {
                val shouldIndex = withContext(Dispatchers.IO) {
                    val searchEngine = SmartSearchEngine.getInstance(getApplication())
                    val (cfg, exc) = AiIndexingSupport.loadScope(getApplication())
                    searchEngine.isModelDownloaded() &&
                        AiIndexingSupport.getEligibleUnindexedSmartCount(db, cfg, exc) > 0
                }
                if (shouldIndex) {
                    startSmartSearchIndexing()
                }
            }
        }
    }

    val totalSmartSearchImagesCount: StateFlow<Int> = AiIndexingSupport.observeEligibleTotalCount(
        db = db,
        feature = AiIndexingFeature.SMART_SEARCH,
        configFlow = repository.aiIndexingFolderConfigFlow,
        galleryExcludedFlow = repository.excludedFoldersFlow
    ).flowOn(Dispatchers.IO).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0
    )

    val unindexedSmartSearchCount: StateFlow<Int> = AiIndexingSupport.observeEligibleUnindexedCount(
        db = db,
        feature = AiIndexingFeature.SMART_SEARCH,
        configFlow = repository.aiIndexingFolderConfigFlow,
        galleryExcludedFlow = repository.excludedFoldersFlow
    ).flowOn(Dispatchers.IO).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0
    )

    val smartSearchModelDownloaded: StateFlow<Boolean> = flow {
        val searchEngine = SmartSearchEngine.getInstance(getApplication())
        while (true) {
            emit(searchEngine.isModelDownloaded())
            delay(10000)
        }
    }.flowOn(Dispatchers.IO).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    val clipProgress = IndexingProgressManager.clipProgress

    val smartSearchIndexWorkInfo: Flow<WorkInfo?> = WorkManager.getInstance(application)
        .getWorkInfosForUniqueWorkFlow("SmartSearchIndexWorker")
        .map { it.firstOrNull() }

    val modelDownloadWorkInfo: Flow<WorkInfo?> = WorkManager.getInstance(application)
        .getWorkInfosForUniqueWorkFlow("ModelDownloadWorker")
        .map { it.firstOrNull() }

    fun startModelDownload() {
        val request = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
            .build()
        WorkManager.getInstance(getApplication()).enqueueUniqueWork(
            "ModelDownloadWorker",
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    fun cancelModelDownload() {
        WorkManager.getInstance(getApplication()).cancelUniqueWork("ModelDownloadWorker")
    }

    fun startSmartSearchIndexing() {
        viewModelScope.launch(Dispatchers.IO) {
            db.embeddingStatusDao().clearAllStatuses()
            val request = OneTimeWorkRequestBuilder<SmartSearchIndexWorker>()
                .build()
            WorkManager.getInstance(getApplication()).enqueueUniqueWork(
                "SmartSearchIndexWorker",
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }

    fun stopSmartSearchIndexing() {
        WorkManager.getInstance(getApplication()).cancelUniqueWork("SmartSearchIndexWorker")
    }

    fun clearSmartSearchEmbeddings() {
        viewModelScope.launch(Dispatchers.IO) {
            WorkManager.getInstance(getApplication()).cancelUniqueWork("SmartSearchIndexWorker")
            db.embeddingDao().clearAllEmbeddings()
            db.embeddingStatusDao().clearAllStatuses()
        }
    }

    fun deleteSmartSearchModel() {
        viewModelScope.launch(Dispatchers.IO) {
            WorkManager.getInstance(getApplication()).cancelUniqueWork("SmartSearchIndexWorker")
            val searchEngine = SmartSearchEngine.getInstance(getApplication())
            searchEngine.close()
            val dir = searchEngine.getModelDir()
            if (dir.exists()) {
                dir.deleteRecursively()
            }
        }
    }

    // ── Face Recognition Integration ──

    val faceRecognitionEnabled: StateFlow<Boolean> = repository.faceRecognitionEnabledFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = true
    )

    fun setFaceRecognitionEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateFaceRecognitionEnabled(enabled)
            if (enabled) {
                val engine = FaceRecognitionEngine.getInstance(getApplication())
                if (engine.isModelDownloaded()) {
                    startFaceIndexing()
                } else {
                    startFaceModelDownload()
                }
            } else {
                stopFaceIndexing()
            }
        }
    }

    val totalFaceImagesCount: StateFlow<Int> = AiIndexingSupport.observeEligibleTotalCount(
        db = db,
        feature = AiIndexingFeature.FACE_RECOGNITION,
        configFlow = repository.aiIndexingFolderConfigFlow,
        galleryExcludedFlow = repository.excludedFoldersFlow
    ).flowOn(Dispatchers.IO).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0
    )

    val unindexedFacesCount: StateFlow<Int> = AiIndexingSupport.observeEligibleUnindexedCount(
        db = db,
        feature = AiIndexingFeature.FACE_RECOGNITION,
        configFlow = repository.aiIndexingFolderConfigFlow,
        galleryExcludedFlow = repository.excludedFoldersFlow
    ).flowOn(Dispatchers.IO).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0
    )

    val faceModelDownloaded: StateFlow<Boolean> = flow {
        val engine = FaceRecognitionEngine.getInstance(getApplication())
        while (true) {
            emit(engine.isModelDownloaded())
            delay(5000)
        }
    }.flowOn(Dispatchers.IO).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    val faceProgress = IndexingProgressManager.faceProgress

    val faceAutoIndex: StateFlow<Boolean> = repository.faceAutoIndexFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = true
    )

    val faceScanVideosEnabled: StateFlow<Boolean> = repository.faceScanVideosEnabledFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    fun setFaceScanVideosEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateFaceScanVideosEnabled(enabled)
            if (!enabled) {
                stopFaceIndexing()
            }
            val shouldIndex = withContext(Dispatchers.IO) {
                val faceEnabled = repository.faceRecognitionEnabledFlow.first()
                val autoIndex = repository.faceAutoIndexFlow.first()
                val faceEngine = FaceRecognitionEngine.getInstance(getApplication())
                val (cfg, exc) = AiIndexingSupport.loadScope(getApplication())
                faceEnabled && autoIndex && faceEngine.isModelDownloaded() &&
                    AiIndexingSupport.getEligibleUnindexedFaceCount(db, cfg.copy(scanFaceVideos = enabled), exc) > 0
            }
            if (shouldIndex) {
                startFaceIndexing()
            }
        }
    }

    fun setFaceAutoIndex(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateFaceAutoIndex(enabled)
            if (enabled) {
                val shouldIndex = withContext(Dispatchers.IO) {
                    val faceEngine = FaceRecognitionEngine.getInstance(getApplication())
                    val (cfg, exc) = AiIndexingSupport.loadScope(getApplication())
                    faceEngine.isModelDownloaded() &&
                        AiIndexingSupport.getEligibleUnindexedFaceCount(db, cfg, exc) > 0
                }
                if (shouldIndex) {
                    startFaceIndexing()
                }
            }
        }
    }

    val faceIndexWorkInfo: Flow<WorkInfo?> = WorkManager.getInstance(application)
        .getWorkInfosForUniqueWorkFlow("FaceIndexWorker")
        .map { it.firstOrNull() }

    val faceModelDownloadWorkInfo: Flow<WorkInfo?> = WorkManager.getInstance(application)
        .getWorkInfosForUniqueWorkFlow("FaceModelDownloadWorker")
        .map { it.firstOrNull() }

    fun startFaceModelDownload() {
        val request = OneTimeWorkRequestBuilder<FaceModelDownloadWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()
        WorkManager.getInstance(getApplication()).enqueueUniqueWork(
            "FaceModelDownloadWorker",
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun cancelFaceModelDownload() {
        WorkManager.getInstance(getApplication()).cancelUniqueWork("FaceModelDownloadWorker")
    }

    fun startFaceIndexing(forceRescan: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            val engine = FaceRecognitionEngine.getInstance(getApplication())
            if (!engine.isModelDownloaded()) {
                startFaceModelDownload()
                return@launch
            }
            if (forceRescan) {
                db.faceDao().clearAllFaceStatuses()
            }
            val request = OneTimeWorkRequestBuilder<FaceIndexWorker>()
                .build()
            WorkManager.getInstance(getApplication()).enqueueUniqueWork(
                "FaceIndexWorker",
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }

    fun consolidateFaceClusters() {
        viewModelScope.launch(Dispatchers.IO) {
            FaceClusteringManager.getInstance(getApplication()).consolidateClusters()
        }
    }

    fun stopFaceIndexing() {
        WorkManager.getInstance(getApplication()).cancelUniqueWork("FaceIndexWorker")
        IndexingProgressManager.updateFaceProgress(
            isIndexing = false,
            progress = 0,
            total = 0
        )
    }

    fun clearFaceIndex() {
        viewModelScope.launch(Dispatchers.IO) {
            stopFaceIndexing()
            db.faceDao().clearAllFaceStatuses()
            db.faceDao().clearAllFaces()
            db.faceDao().clearAllPersons()
            db.faceDao().clearIgnoredFaceExemplars()
            getApplication<Application>()
                .getSharedPreferences("face_scan_meta", android.content.Context.MODE_PRIVATE)
                .edit()
                .putInt("scan_version", 3)
                .apply()
            FaceClusteringManager.getInstance(getApplication()).invalidateCache()
            val cropDir = File(getApplication<Application>().filesDir, "face_crops")
            if (cropDir.exists()) {
                cropDir.deleteRecursively()
            }
        }
    }

    fun deleteFaceModel() {
        viewModelScope.launch(Dispatchers.IO) {
            stopFaceIndexing()
            val engine = FaceRecognitionEngine.getInstance(getApplication())
            engine.close()
            val modelFile = engine.getModelFile()
            if (modelFile.exists()) {
                modelFile.delete()
            }
        }
    }

    val confirmDeleteEnabled: StateFlow<Boolean> = repository.confirmDeleteEnabledFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = true
    )

    fun setConfirmDeleteEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateConfirmDeleteEnabled(enabled)
        }
    }

    val autoplayWithSoundEnabled: StateFlow<Boolean> = repository.autoplayWithSoundEnabledFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    fun setAutoplayWithSoundEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateAutoplayWithSoundEnabled(enabled)
        }
    }

    val autoCleanTrashEnabled: StateFlow<Boolean> = repository.autoCleanTrashEnabledFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    fun setAutoCleanTrashEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateAutoCleanTrashEnabled(enabled)
            setupAutoCleanTrashWorker(enabled, autoCleanTrashDays.value)
        }
    }

    val autoCleanTrashDays: StateFlow<Int> = repository.autoCleanTrashDaysFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 30
    )

    fun setAutoCleanTrashDays(days: Int) {
        viewModelScope.launch {
            repository.updateAutoCleanTrashDays(days)
            if (autoCleanTrashEnabled.value) {
                setupAutoCleanTrashWorker(true, days)
            }
        }
    }

    private fun setupAutoCleanTrashWorker(enabled: Boolean, days: Int) {
        val workManager = WorkManager.getInstance(getApplication())
        if (enabled) {
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(false)
                .build()

            val workRequest = PeriodicWorkRequestBuilder<AutoCleanTrashWorker>(
                24, TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .build()

            workManager.enqueueUniquePeriodicWork(
                "AutoCleanTrashWorker",
                ExistingPeriodicWorkPolicy.UPDATE,
                workRequest
            )
        } else {
            workManager.cancelUniqueWork("AutoCleanTrashWorker")
        }
    }

    val maxBrightnessEnabled: StateFlow<Boolean> = repository.maxBrightnessEnabledFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    fun setMaxBrightnessEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateMaxBrightnessEnabled(enabled)
        }
    }

    val viewerBlurEffect: StateFlow<Boolean> = repository.viewerBlurEffectFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    fun setViewerBlurEffect(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateViewerBlurEffect(enabled)
        }
    }

    val viewerFilmstripEnabled: StateFlow<Boolean> = repository.viewerFilmstripEnabledFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    fun setViewerFilmstripEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateViewerFilmstripEnabled(enabled)
        }
    }

    val viewerZoomMinimapEnabled: StateFlow<Boolean> = repository.viewerZoomMinimapEnabledFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = true
    )

    fun setViewerZoomMinimapEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateViewerZoomMinimapEnabled(enabled)
        }
    }

    val viewerTextSelectionEnabled: StateFlow<Boolean> = repository.viewerTextSelectionEnabledFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = true
    )

    fun setViewerTextSelectionEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateViewerTextSelectionEnabled(enabled)
        }
    }

    val hdrDisplayEnabled: StateFlow<Boolean> = repository.hdrDisplayEnabledFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = true
    )

    fun setHdrDisplayEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateHdrDisplayEnabled(enabled)
        }
    }

    val showAlbumSize: StateFlow<Boolean> = repository.showAlbumSizeFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    fun setShowAlbumSize(show: Boolean) {
        viewModelScope.launch {
            repository.updateShowAlbumSize(show)
        }
    }

    val onboardingV210Completed: StateFlow<Boolean> = repository.onboardingV210CompletedFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = false
        )

    fun setOnboardingV210Completed(completed: Boolean) {
        viewModelScope.launch {
            repository.updateOnboardingV210Completed(completed)
        }
    }

    val onboardingCompleted: StateFlow<Boolean> = repository.onboardingCompletedFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly, // Eagerly so NavigationGraph gets the true state quickly
            initialValue = false
        )

    fun setOnboardingCompleted(completed: Boolean) {
        viewModelScope.launch {
            repository.updateOnboardingCompleted(completed)
        }
    }

    val autoCheckUpdates: StateFlow<Boolean> = repository.autoCheckUpdatesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = true
    )

    fun setAutoCheckUpdates(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateAutoCheckUpdates(enabled)
            if (enabled) {
                UpdateCheckWorker.schedulePeriodic(getApplication())
            } else {
                UpdateCheckWorker.cancel(getApplication())
            }
        }
    }

    val updateState: StateFlow<UpdateState> = UpdateManager.state

    fun checkForUpdates() {
        UpdateManager.checkForUpdates(viewModelScope, manual = true, context = getApplication())
    }

    fun setAppLockEnabled(enabled: Boolean) {
        _appLockEnabled.value = enabled
        viewModelScope.launch {
            repository.updateAppLockEnabled(enabled)
        }
    }

    fun setAppLockBiometricEnabled(enabled: Boolean) {
        _appLockBiometricEnabled.value = enabled
        viewModelScope.launch {
            repository.updateAppLockBiometricEnabled(enabled)
        }
    }

    fun setAppLockTimeoutSeconds(seconds: Int) {
        val safeSeconds = seconds.coerceAtLeast(0)
        _appLockTimeoutSeconds.value = safeSeconds
        viewModelScope.launch {
            repository.updateAppLockTimeoutSeconds(safeSeconds)
        }
    }

    fun setDefaultStartupTab(tab: String) {
        val clean = SettingsRepository.sanitizeStartupTab(tab, showVideosInDock.value)
        _defaultStartupTab.value = clean
        viewModelScope.launch {
            repository.updateDefaultStartupTab(clean)
        }
    }

    suspend fun exportSettingsJson(): String = withContext(Dispatchers.IO) {
        repository.exportSettingsToJson()
    }

    suspend fun importSettingsJson(jsonString: String): Int = withContext(Dispatchers.IO) {
        repository.importSettingsFromJson(jsonString)
    }
}
