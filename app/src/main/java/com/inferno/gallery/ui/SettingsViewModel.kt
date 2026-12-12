package com.inferno.gallery.ui

import android.app.Application
import android.content.Context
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

        collectInto(repository.defaultStartupTabFlow, _defaultStartupTab)
        collectInto(repository.useAmoledBlackFlow, _useAmoledBlack)
        collectInto(repository.appLockEnabledFlow, _appLockEnabled)
        collectInto(repository.appLockBiometricEnabledFlow, _appLockBiometricEnabled)
        collectInto(repository.appLockTimeoutSecondsFlow, _appLockTimeoutSeconds)

        viewModelScope.launch {
            WorkManager.getInstance(application)
                .getWorkInfosForUniqueWorkFlow("ModelDownloadWorker")
                .collect { workInfos ->
                    if (workInfos.firstOrNull()?.state == WorkInfo.State.SUCCEEDED) {
                        repository.updateSmartSearchAutoIndex(true)
                    }
                }
        }
    }

    private fun <T> Flow<T>.toSettingState(
        initial: T,
        started: SharingStarted = SharingStarted.WhileSubscribed(5000)
    ): StateFlow<T> = stateIn(viewModelScope, started, initial)

    private fun launchSetting(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    private fun <T> collectInto(source: Flow<T>, target: MutableStateFlow<T>) {
        viewModelScope.launch { source.collect { target.value = it } }
    }

    private fun observeAiCount(feature: AiIndexingFeature, total: Boolean): StateFlow<Int> {
        val source = if (total) {
            AiIndexingSupport.observeEligibleTotalCount(
                db = db,
                feature = feature,
                configFlow = repository.aiIndexingFolderConfigFlow,
                galleryExcludedFlow = repository.excludedFoldersFlow
            )
        } else {
            AiIndexingSupport.observeEligibleUnindexedCount(
                db = db,
                feature = feature,
                configFlow = repository.aiIndexingFolderConfigFlow,
                galleryExcludedFlow = repository.excludedFoldersFlow
            )
        }
        return source.flowOn(Dispatchers.IO).toSettingState(0)
    }

    private fun pollModelDownloaded(intervalMs: Long, isDownloaded: () -> Boolean): StateFlow<Boolean> =
        flow {
            while (true) {
                emit(isDownloaded())
                delay(intervalMs)
            }
        }.flowOn(Dispatchers.IO).toSettingState(false)

    private fun workInfoFlow(uniqueWorkName: String): Flow<WorkInfo?> =
        WorkManager.getInstance(getApplication())
            .getWorkInfosForUniqueWorkFlow(uniqueWorkName)
            .map { it.firstOrNull() }

    val themeMode: StateFlow<ThemeMode> = repository.themeModeFlow
        .map { runCatching { ThemeMode.valueOf(it) }.getOrDefault(ThemeMode.DARK) }
        .toSettingState(ThemeMode.DARK)

    fun setThemeMode(mode: ThemeMode) = launchSetting { repository.updateThemeMode(mode.name) }

    val timelineLayoutMode: StateFlow<TimelineLayoutMode> =
        repository.timelineLayoutModeFlow.toSettingState(TimelineLayoutMode.STANDARD_GRID)

    fun setTimelineLayoutMode(mode: TimelineLayoutMode) = launchSetting { repository.updateTimelineLayoutMode(mode) }

    val photoStacksEnabled: StateFlow<Boolean> = repository.photoStacksEnabledFlow.toSettingState(true)
    fun setPhotoStacksEnabled(enabled: Boolean) = launchSetting { repository.updatePhotoStacksEnabled(enabled) }

    val typographyStyle: StateFlow<String> = repository.typographyStyleFlow.toSettingState("expressive")
    fun setTypographyStyle(style: String) = launchSetting { repository.updateTypographyStyle(style) }

    val useSystemFont: StateFlow<Boolean> = repository.useSystemFontFlow.toSettingState(false)
    fun setUseSystemFont(use: Boolean) = launchSetting { repository.updateUseSystemFont(use) }

    val fontScale: StateFlow<Float> = repository.fontScaleFlow.toSettingState(1.0f)
    fun setFontScale(scale: Float) = launchSetting { repository.updateFontScale(scale) }

    val secureRecentsEnabled: StateFlow<Boolean> = repository.secureRecentsEnabledFlow.toSettingState(false)
    fun setSecureRecentsEnabled(enabled: Boolean) = launchSetting { repository.updateSecureRecentsEnabled(enabled) }

    val hapticsEnabled: StateFlow<Boolean> = repository.hapticsEnabledFlow.toSettingState(true)
    fun setHapticsEnabled(enabled: Boolean) = launchSetting { repository.updateHapticsEnabled(enabled) }

    val hapticsStrength: StateFlow<Float> = repository.hapticsStrengthFlow.toSettingState(0.5f)
    fun setHapticsStrength(strength: Float) = launchSetting { repository.updateHapticsStrength(strength) }

    val viewerToolbarActions: StateFlow<List<String>> =
        repository.viewerToolbarActionsFlow.toSettingState(ViewerToolbarAction.DEFAULTS)

    val selectionDockActions: StateFlow<List<String>> =
        repository.selectionDockActionsFlow.toSettingState(SelectionDockAction.DEFAULTS)

    fun updateViewerToolbarActions(actions: List<String>) =
        launchSetting { repository.updateViewerToolbarActions(actions) }

    fun updateSelectionDockActions(actions: List<String>) =
        launchSetting { repository.updateSelectionDockActions(actions) }

    fun resetViewerToolbarActions() = launchSetting { repository.resetViewerToolbarActions() }
    fun resetSelectionDockActions() = launchSetting { repository.resetSelectionDockActions() }

    val useMaterialYou: StateFlow<Boolean> = repository.useMaterialYouFlow.toSettingState(true)
    fun setUseMaterialYou(use: Boolean) = launchSetting { repository.updateUseMaterialYou(use) }

    val colorPresetName: StateFlow<String> = repository.colorPresetNameFlow.toSettingState("dynamic")
    fun setColorPresetName(name: String) = launchSetting { repository.updateColorPresetName(name) }

    fun setUseAmoledBlack(use: Boolean) {
        _useAmoledBlack.value = use
        launchSetting { repository.updateUseAmoledBlack(use) }
    }

    val motionStyle: StateFlow<String> = repository.motionStyleFlow.toSettingState("expressive", SharingStarted.Eagerly)
    fun setMotionStyle(style: String) = launchSetting { repository.updateMotionStyle(style) }

    val appSeedColor: StateFlow<Int> = repository.appSeedColorFlow.toSettingState(0xFF0A6EFF.toInt())
    fun setAppSeedColor(color: Int) = launchSetting { repository.updateAppSeedColor(color) }

    val themePaletteStyle: StateFlow<String> = repository.themePaletteStyleFlow.toSettingState("TonalSpot")
    fun setThemePaletteStyle(style: String) = launchSetting { repository.updateThemePaletteStyle(style) }

    val themeContrastLevel: StateFlow<Float> = repository.themeContrastLevelFlow.toSettingState(0f)
    fun setThemeContrastLevel(level: Float) = launchSetting { repository.updateThemeContrastLevel(level) }

    val invertThemeColors: StateFlow<Boolean> = repository.invertThemeColorsFlow.toSettingState(false)
    fun setInvertThemeColors(invert: Boolean) = launchSetting { repository.updateInvertThemeColors(invert) }

    val animateThemeTransitions: StateFlow<Boolean> = repository.animateThemeTransitionsFlow.toSettingState(true)
    fun setAnimateThemeTransitions(animate: Boolean) = launchSetting { repository.updateAnimateThemeTransitions(animate) }

    val useFullScreen: StateFlow<Boolean> = repository.useFullScreenFlow.toSettingState(false)
    fun setUseFullScreen(use: Boolean) = launchSetting { repository.updateUseFullScreen(use) }

    val showHiddenAlbums: StateFlow<Boolean> = repository.showHiddenAlbumsFlow.toSettingState(false)
    fun setShowHiddenAlbums(show: Boolean) = launchSetting { repository.updateShowHiddenAlbums(show) }

    val showEmptyAlbums: StateFlow<Boolean> = repository.showEmptyAlbumsFlow.toSettingState(false)
    fun setShowEmptyAlbums(show: Boolean) = launchSetting { repository.updateShowEmptyAlbums(show) }

    val showMemories: StateFlow<Boolean> = repository.showMemoriesFlow.toSettingState(false)
    fun setShowMemories(show: Boolean) = launchSetting { repository.updateShowMemories(show) }

    val memoriesDismissed: StateFlow<Boolean> = repository.memoriesDismissedFlow.toSettingState(false)
    fun restoreMemoriesBanner() = launchSetting { repository.updateMemoriesDismissed(false) }

    val memoriesCarouselStyle: StateFlow<MemoriesCarouselStyle> =
        repository.memoriesCarouselStyleFlow.toSettingState(MemoriesCarouselStyle.SPOTLIGHT)

    fun setMemoriesCarouselStyle(style: MemoriesCarouselStyle) =
        launchSetting { repository.updateMemoriesCarouselStyle(style) }

    val pinnedAlbumsStyle: StateFlow<PinnedAlbumsStyle> =
        repository.pinnedAlbumsStyleFlow.toSettingState(PinnedAlbumsStyle.DEFAULT)

    fun setPinnedAlbumsStyle(style: PinnedAlbumsStyle) = launchSetting { repository.updatePinnedAlbumsStyle(style) }

    val dockStyle: StateFlow<DockStyle> = repository.dockStyleFlow
        .map { runCatching { DockStyle.valueOf(it) }.getOrDefault(DockStyle.PILL) }
        .toSettingState(DockStyle.PILL)

    fun setDockStyle(style: DockStyle) = launchSetting { repository.updateDockStyle(style) }

    val dockPosition: StateFlow<DockPosition> = repository.dockPositionFlow
        .map { runCatching { DockPosition.valueOf(it) }.getOrDefault(DockPosition.BOTTOM_CENTER) }
        .toSettingState(DockPosition.BOTTOM_CENTER)

    fun setDockPosition(position: DockPosition) = launchSetting { repository.updateDockPosition(position) }

    val showVideosInDock: StateFlow<Boolean> = repository.showVideosInDockFlow.toSettingState(false)

    fun setShowVideosInDock(show: Boolean) = launchSetting {
        repository.updateShowVideosInDock(show)
        if (!show && _defaultStartupTab.value == "videos") {
            _defaultStartupTab.value = "photos"
            repository.updateDefaultStartupTab("photos")
        }
    }

    val showPillLabels: StateFlow<Boolean> = repository.showPillLabelsFlow.toSettingState(false)
    val pillLabelMode: StateFlow<PillLabelMode> =
        repository.pillLabelModeFlow.toSettingState(PillLabelMode.ICONS_ONLY)

    fun setShowPillLabels(show: Boolean) = launchSetting { repository.updateShowPillLabels(show) }
    fun setPillLabelMode(mode: PillLabelMode) = launchSetting { repository.updatePillLabelMode(mode) }

    val thumbnailCornerRadius: StateFlow<Float> = repository.thumbnailCornerRadiusFlow.toSettingState(0f)
    fun setThumbnailCornerRadius(radius: Float) =
        launchSetting { repository.updateThumbnailCornerRadius(radius.coerceIn(0f, 16f)) }

    val aiIndexingConfig: StateFlow<AiIndexingFolderConfig> =
        repository.aiIndexingFolderConfigFlow.toSettingState(AiIndexingFolderConfig())

    val galleryExcludedFolders: StateFlow<Set<String>> =
        repository.excludedFoldersFlow.toSettingState(emptySet())

    val galleryExcludedPathRules: StateFlow<List<ExcludedPathRule>> =
        repository.excludedPathRulesFlow.toSettingState(emptyList())

    val imageBucketCounts: StateFlow<Map<String, Int>> = db.mediaDao().observeImageBucketCounts()
        .map { list -> list.associate { it.bucketName to it.photoCount } }
        .flowOn(Dispatchers.IO)
        .toSettingState(emptyMap())

    private val _cleanupRefreshTick = MutableStateFlow(0)

    val excludedAiDataSummary: StateFlow<ExcludedAiDataSummary> = combine(
        aiIndexingConfig,
        galleryExcludedFolders,
        _cleanupRefreshTick
    ) { config, excluded, _ ->
        config to excluded
    }.map { (config, excluded) ->
        AiIndexCleanupManager.getExcludedIndexedSummary(db, config, excluded)
    }.flowOn(Dispatchers.IO).toSettingState(ExcludedAiDataSummary())

    fun setAiRespectGalleryExcluded(respect: Boolean) =
        launchSetting { repository.updateAiRespectGalleryExcluded(respect) }

    fun setAiFolderIncluded(feature: AiIndexingFeature?, folderName: String, included: Boolean) =
        launchSetting { repository.setAiFolderIncluded(feature, folderName, included) }

    fun setAiAutoScanNewFolders(enabled: Boolean, knownBuckets: Collection<String>) =
        launchSetting { repository.updateAiAutoScanNewFolders(enabled, knownBuckets) }

    fun setAllAiFoldersSelection(scanAll: Boolean) = launchSetting { repository.setAllAiFoldersSelection(scanAll) }

    fun purgeExcludedAiData(feature: AiIndexingFeature? = null, onComplete: (Int) -> Unit = {}) {
        launchSetting {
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

    val totalImagesCount: StateFlow<Int> = db.mediaDao().observeTotalImageCount().toSettingState(0)
    val totalOcrImagesCount: StateFlow<Int> = observeAiCount(AiIndexingFeature.OCR_TEXT, total = true)
    val unindexedOcrImagesCount: StateFlow<Int> = observeAiCount(AiIndexingFeature.OCR_TEXT, total = false)

    val ocrProgress = IndexingProgressManager.ocrProgress
    val ocrIndexingEnabled: StateFlow<Boolean> = repository.ocrIndexingEnabledFlow.toSettingState(true)

    val ocrModelDownloaded: StateFlow<Boolean> = pollModelDownloaded(5000) {
        OcrEngine.getInstance(getApplication()).isModelDownloaded()
    }

    val ocrModelDownloadWorkInfo: Flow<WorkInfo?> = workInfoFlow(OcrModelDownloadWorker.UNIQUE_WORK_NAME)
    val ocrMigrationPromptShown: StateFlow<Boolean> = repository.ocrMigrationPromptShownFlow.toSettingState(true)

    fun dismissOcrMigrationPrompt() = launchSetting { repository.markOcrMigrationPromptShown() }

    fun acceptOcrMigrationDownload() = launchSetting {
        repository.markOcrMigrationPromptShown()
        startOcrModelDownload()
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
        WorkManager.getInstance(getApplication()).cancelUniqueWork(OcrModelDownloadWorker.UNIQUE_WORK_NAME)
    }

    fun deleteOcrModel() {
        viewModelScope.launch(Dispatchers.IO) {
            stopOcrIndexing()
            cancelOcrModelDownload()
            OcrEngine.getInstance(getApplication()).deleteModels()
        }
    }

    fun setOcrIndexingEnabled(enabled: Boolean) = launchSetting {
        repository.updateOcrIndexingEnabled(enabled)
        if (enabled) {
            val ocrEngine = OcrEngine.getInstance(getApplication())
            if (!ocrEngine.isModelDownloaded()) {
                startOcrModelDownload()
                return@launchSetting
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

    val ocrIndexWorkInfo: Flow<WorkInfo?> = workInfoFlow("OcrIndexWorker")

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

    fun stopOcrIndexing() = launchSetting {
        WorkManager.getInstance(getApplication()).cancelUniqueWork("OcrIndexWorker")
    }

    fun rebuildOcrIndex() = launchSetting {
        val ocrEngine = OcrEngine.getInstance(getApplication())
        db.mediaDao().resetOcrIndexStatus()
        withContext(Dispatchers.IO) {
            db.openHelper.writableDatabase.execSQL("DELETE FROM image_fts")
            db.mediaDao().clearDocumentClassifications()
            db.ocrLayoutDao().clearAll()
        }
        if (!ocrEngine.isModelDownloaded()) {
            startOcrModelDownload()
            return@launchSetting
        }
        val request = OneTimeWorkRequestBuilder<OcrIndexWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        WorkManager.getInstance(getApplication()).enqueueUniqueWork("OcrIndexWorker", ExistingWorkPolicy.REPLACE, request)
    }

    val stripMetadataOnShare: StateFlow<Boolean> = repository.stripMetadataOnShareFlow.toSettingState(false)
    fun setStripMetadataOnShare(enabled: Boolean) = launchSetting { repository.updateStripMetadataOnShare(enabled) }

    val exifStripAction: StateFlow<ExifStripAction> =
        repository.exifStripActionFlow.toSettingState(ExifStripAction.ASK_EVERY_TIME)

    fun setExifStripAction(action: ExifStripAction) = launchSetting { repository.setExifStripAction(action) }

    val smartSearchAutoIndex: StateFlow<Boolean> = repository.smartSearchAutoIndexFlow.toSettingState(false)

    fun setSmartSearchAutoIndex(enabled: Boolean) = launchSetting {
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

    val totalSmartSearchImagesCount: StateFlow<Int> = observeAiCount(AiIndexingFeature.SMART_SEARCH, total = true)
    val unindexedSmartSearchCount: StateFlow<Int> = observeAiCount(AiIndexingFeature.SMART_SEARCH, total = false)

    val smartSearchModelDownloaded: StateFlow<Boolean> = pollModelDownloaded(10000) {
        SmartSearchEngine.getInstance(getApplication()).isModelDownloaded()
    }

    val clipProgress = IndexingProgressManager.clipProgress
    val smartSearchIndexWorkInfo: Flow<WorkInfo?> = workInfoFlow("SmartSearchIndexWorker")
    val modelDownloadWorkInfo: Flow<WorkInfo?> = workInfoFlow("ModelDownloadWorker")

    fun startModelDownload() {
        val request = OneTimeWorkRequestBuilder<ModelDownloadWorker>().build()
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
            val request = OneTimeWorkRequestBuilder<SmartSearchIndexWorker>().build()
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

    val faceRecognitionEnabled: StateFlow<Boolean> = repository.faceRecognitionEnabledFlow.toSettingState(true)

    fun setFaceRecognitionEnabled(enabled: Boolean) = launchSetting {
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

    val totalFaceImagesCount: StateFlow<Int> = observeAiCount(AiIndexingFeature.FACE_RECOGNITION, total = true)
    val unindexedFacesCount: StateFlow<Int> = observeAiCount(AiIndexingFeature.FACE_RECOGNITION, total = false)

    val faceModelDownloaded: StateFlow<Boolean> = pollModelDownloaded(5000) {
        FaceRecognitionEngine.getInstance(getApplication()).isModelDownloaded()
    }

    val faceProgress = IndexingProgressManager.faceProgress
    val faceAutoIndex: StateFlow<Boolean> = repository.faceAutoIndexFlow.toSettingState(true)
    val faceScanVideosEnabled: StateFlow<Boolean> = repository.faceScanVideosEnabledFlow.toSettingState(false)

    fun setFaceScanVideosEnabled(enabled: Boolean) = launchSetting {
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

    fun setFaceAutoIndex(enabled: Boolean) = launchSetting {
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

    val faceIndexWorkInfo: Flow<WorkInfo?> = workInfoFlow("FaceIndexWorker")
    val faceModelDownloadWorkInfo: Flow<WorkInfo?> = workInfoFlow("FaceModelDownloadWorker")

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
            val request = OneTimeWorkRequestBuilder<FaceIndexWorker>().build()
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
        IndexingProgressManager.updateFaceProgress(isIndexing = false, progress = 0, total = 0)
    }

    fun clearFaceIndex() {
        viewModelScope.launch(Dispatchers.IO) {
            stopFaceIndexing()
            db.faceDao().clearAllFaceStatuses()
            db.faceDao().clearAllFaces()
            db.faceDao().clearAllPersons()
            db.faceDao().clearIgnoredFaceExemplars()
            getApplication<Application>()
                .getSharedPreferences("face_scan_meta", Context.MODE_PRIVATE)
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

    val confirmDeleteEnabled: StateFlow<Boolean> = repository.confirmDeleteEnabledFlow.toSettingState(true)
    fun setConfirmDeleteEnabled(enabled: Boolean) = launchSetting { repository.updateConfirmDeleteEnabled(enabled) }

    val autoplayWithSoundEnabled: StateFlow<Boolean> = repository.autoplayWithSoundEnabledFlow.toSettingState(false)
    fun setAutoplayWithSoundEnabled(enabled: Boolean) =
        launchSetting { repository.updateAutoplayWithSoundEnabled(enabled) }

    val autoCleanTrashEnabled: StateFlow<Boolean> = repository.autoCleanTrashEnabledFlow.toSettingState(false)

    fun setAutoCleanTrashEnabled(enabled: Boolean) = launchSetting {
        repository.updateAutoCleanTrashEnabled(enabled)
        setupAutoCleanTrashWorker(enabled, autoCleanTrashDays.value)
    }

    val autoCleanTrashDays: StateFlow<Int> = repository.autoCleanTrashDaysFlow.toSettingState(30)

    fun setAutoCleanTrashDays(days: Int) = launchSetting {
        repository.updateAutoCleanTrashDays(days)
        if (autoCleanTrashEnabled.value) {
            setupAutoCleanTrashWorker(true, days)
        }
    }

    private fun setupAutoCleanTrashWorker(enabled: Boolean, @Suppress("UNUSED_PARAMETER") days: Int) {
        val workManager = WorkManager.getInstance(getApplication())
        if (enabled) {
            val workRequest = PeriodicWorkRequestBuilder<AutoCleanTrashWorker>(24, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(false).build())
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

    val maxBrightnessEnabled: StateFlow<Boolean> = repository.maxBrightnessEnabledFlow.toSettingState(false)
    fun setMaxBrightnessEnabled(enabled: Boolean) = launchSetting { repository.updateMaxBrightnessEnabled(enabled) }

    val viewerBlurEffect: StateFlow<Boolean> = repository.viewerBlurEffectFlow.toSettingState(false)
    fun setViewerBlurEffect(enabled: Boolean) = launchSetting { repository.updateViewerBlurEffect(enabled) }

    val viewerFilmstripEnabled: StateFlow<Boolean> = repository.viewerFilmstripEnabledFlow.toSettingState(false)
    fun setViewerFilmstripEnabled(enabled: Boolean) =
        launchSetting { repository.updateViewerFilmstripEnabled(enabled) }

    val viewerZoomMinimapEnabled: StateFlow<Boolean> = repository.viewerZoomMinimapEnabledFlow.toSettingState(true)
    fun setViewerZoomMinimapEnabled(enabled: Boolean) =
        launchSetting { repository.updateViewerZoomMinimapEnabled(enabled) }

    val viewerTextSelectionEnabled: StateFlow<Boolean> = repository.viewerTextSelectionEnabledFlow.toSettingState(true)
    fun setViewerTextSelectionEnabled(enabled: Boolean) =
        launchSetting { repository.updateViewerTextSelectionEnabled(enabled) }

    val hdrDisplayEnabled: StateFlow<Boolean> = repository.hdrDisplayEnabledFlow.toSettingState(true)
    fun setHdrDisplayEnabled(enabled: Boolean) = launchSetting { repository.updateHdrDisplayEnabled(enabled) }

    val showAlbumSize: StateFlow<Boolean> = repository.showAlbumSizeFlow.toSettingState(false)
    fun setShowAlbumSize(show: Boolean) = launchSetting { repository.updateShowAlbumSize(show) }

    val onboardingV210Completed: StateFlow<Boolean> =
        repository.onboardingV210CompletedFlow.toSettingState(false, SharingStarted.Eagerly)

    fun setOnboardingV210Completed(completed: Boolean) =
        launchSetting { repository.updateOnboardingV210Completed(completed) }

    val onboardingCompleted: StateFlow<Boolean> =
        repository.onboardingCompletedFlow.toSettingState(false, SharingStarted.Eagerly)

    fun setOnboardingCompleted(completed: Boolean) = launchSetting { repository.updateOnboardingCompleted(completed) }

    val autoCheckUpdates: StateFlow<Boolean> = repository.autoCheckUpdatesFlow.toSettingState(true)

    fun setAutoCheckUpdates(enabled: Boolean) = launchSetting {
        repository.updateAutoCheckUpdates(enabled)
        if (enabled) {
            UpdateCheckWorker.schedulePeriodic(getApplication())
        } else {
            UpdateCheckWorker.cancel(getApplication())
        }
    }

    val updateState: StateFlow<UpdateState> = UpdateManager.state

    fun checkForUpdates() {
        UpdateManager.checkForUpdates(viewModelScope, manual = true, context = getApplication())
    }

    fun setAppLockEnabled(enabled: Boolean) {
        _appLockEnabled.value = enabled
        launchSetting { repository.updateAppLockEnabled(enabled) }
    }

    fun setAppLockBiometricEnabled(enabled: Boolean) {
        _appLockBiometricEnabled.value = enabled
        launchSetting { repository.updateAppLockBiometricEnabled(enabled) }
    }

    fun setAppLockTimeoutSeconds(seconds: Int) {
        val safeSeconds = seconds.coerceAtLeast(0)
        _appLockTimeoutSeconds.value = safeSeconds
        launchSetting { repository.updateAppLockTimeoutSeconds(safeSeconds) }
    }

    fun setDefaultStartupTab(tab: String) {
        val clean = SettingsRepository.sanitizeStartupTab(tab, showVideosInDock.value)
        _defaultStartupTab.value = clean
        launchSetting { repository.updateDefaultStartupTab(clean) }
    }

    suspend fun exportSettingsJson(): String = withContext(Dispatchers.IO) {
        repository.exportSettingsToJson()
    }

    suspend fun importSettingsJson(jsonString: String): Int = withContext(Dispatchers.IO) {
        repository.importSettingsFromJson(jsonString)
    }
}
