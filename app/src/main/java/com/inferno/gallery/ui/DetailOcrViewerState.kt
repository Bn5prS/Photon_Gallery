package com.inferno.gallery.ui

import android.content.Context
import android.content.res.Resources
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.inferno.gallery.R
import com.inferno.gallery.data.SettingsRepository
import com.inferno.gallery.data.ai.OcrEngine
import com.inferno.gallery.data.ai.OcrPostProcessor
import com.inferno.gallery.data.ai.OcrRect
import com.inferno.gallery.data.ai.OcrResult
import com.inferno.gallery.data.db.DatabaseProvider
import com.inferno.gallery.data.db.OcrCacheStore
import com.inferno.gallery.ui.components.SelectableOcrWord
import com.inferno.gallery.ui.components.flattenSelectableOcrWords
import com.inferno.gallery.workers.OcrModelDownloadWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class DetailOcrViewerState(
    private val context: Context,
    private val resources: Resources,
    private val viewModel: GalleryViewModel,
    private val settingsRepo: SettingsRepository,
    private val coroutineScope: CoroutineScope,
    private val pagerState: PagerState
) {
    var activeHighlight by mutableStateOf<String?>(null)
    var highlightOwnerMediaId by mutableStateOf<String?>(null)
    var highlightRects by mutableStateOf<List<android.graphics.Rect>>(emptyList())
    var highlightImageSize by mutableStateOf<Size?>(null)
    var highlightOverlayVisible by mutableStateOf(false)
    var highlightSpotlightVisible by mutableStateOf(false)

    var textSelectionModeActive by mutableStateOf(false)
    var isOcrRecognizing by mutableStateOf(false)
    var textSelectionOwnerMediaId by mutableStateOf<String?>(null)
    var selectableOcrWords by mutableStateOf<List<SelectableOcrWord>>(emptyList())
    var selectableOcrImageSize by mutableStateOf<Size?>(null)
    var textSelectionRange by mutableStateOf<IntRange?>(null)
    var isDraggingTextSelection by mutableStateOf(false)
    var showOcrModelDownloadSheet by mutableStateOf(false)
    var autoRunOcrAfterDownload by mutableStateOf(false)
    var ocrRecognitionJob by mutableStateOf<Job?>(null)
    var hasInitialScrolled by mutableStateOf(false)
    var isOcrDownloading by mutableStateOf(false)
    var ocrDownloadProgress by mutableStateOf(0f)
    var runViewerTextRecognition: () -> Unit = {}

    @Composable
    fun BindEffects(
        galleryItems: List<GalleryItem>,
        rawGalleryItems: List<GalleryItem>,
        currentItem: GalleryItem?,
        mediaId: String,
        highlightText: String?,
        resolvedCurrentUri: Uri?,
        isOcrSupported: Boolean,
        viewerTextSelectionEnabled: Boolean
    ) {
        LaunchedEffect(highlightText, mediaId) {
            activeHighlight = highlightText
            highlightOwnerMediaId = null
            highlightRects = emptyList()
            highlightImageSize = null
            highlightOverlayVisible = false
            highlightSpotlightVisible = false
        }

        val ocrWorkInfos by remember(context) {
            WorkManager.getInstance(context)
                .getWorkInfosForUniqueWorkFlow(OcrModelDownloadWorker.UNIQUE_WORK_NAME)
        }.collectAsState(initial = emptyList())
        val activeOcrWork = ocrWorkInfos.firstOrNull()
        LaunchedEffect(activeOcrWork?.state, activeOcrWork?.progress) {
            isOcrDownloading = activeOcrWork?.state == WorkInfo.State.RUNNING ||
                activeOcrWork?.state == WorkInfo.State.ENQUEUED
            ocrDownloadProgress = (activeOcrWork?.progress?.getInt("progress", 0) ?: 0) / 100f
        }
        runViewerTextRecognition = {
            val targetItem = currentItem
            val targetUri = resolvedCurrentUri ?: targetItem?.uri
            if (targetItem != null && !targetItem.isVideo && targetItem.localExists && targetUri != null) {
                if (textSelectionModeActive && textSelectionOwnerMediaId == targetItem.id) {
                    textSelectionModeActive = false
                    textSelectionRange = null
                    isDraggingTextSelection = false
                } else if (isOcrRecognizing) {
                    ocrRecognitionJob?.cancel()
                    ocrRecognitionJob = null
                    isOcrRecognizing = false
                } else {
                    val ocrEngine = OcrEngine.getInstance(context)
                    val targetId = targetItem.id
                    val numericId = targetId.toLongOrNull()
                    val targetDateModified = targetItem.dateModified
                    val targetPath = targetItem.path
                    ocrRecognitionJob?.cancel()
                    ocrRecognitionJob = coroutineScope.launch {
                        val db = DatabaseProvider.getDatabase(context)
                        val cachedResult = if (numericId != null) {
                            withContext(Dispatchers.IO) {
                                OcrCacheStore.getCachedOcrResult(
                                    db = db,
                                    mediaId = numericId,
                                    expectedDateModified = targetDateModified
                                )
                            }
                        } else {
                            null
                        }

                        val result = if (cachedResult != null) {
                            cachedResult
                        } else if (!ocrEngine.isModelDownloaded()) {
                            autoRunOcrAfterDownload = true
                            showOcrModelDownloadSheet = true
                            return@launch
                        } else {
                            isOcrRecognizing = true
                            withContext(Dispatchers.IO) {
                                val fresh = runCatching {
                                    ocrEngine.recognizeUriForViewer(context, targetUri, targetPath)
                                }.getOrNull()
                                if (fresh != null && numericId != null) {
                                    withContext(NonCancellable) {
                                        OcrCacheStore.saveCachedOcrResult(
                                            db = db,
                                            mediaId = numericId,
                                            dateModified = targetDateModified,
                                            result = fresh
                                        )
                                    }
                                }
                                fresh
                            }
                        }

                        if (currentItem?.id != targetId) {
                            isOcrRecognizing = false
                            return@launch
                        }
                        val words = result?.let { flattenSelectableOcrWords(it) }
                            ?: emptyList()
                        isOcrRecognizing = false
                        if (words.isEmpty() || result == null) {
                            Toast.makeText(
                                context,
                                resources.getString(R.string.viewer_ocr_no_text),
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            activeHighlight = null
                            highlightOverlayVisible = false
                            highlightSpotlightVisible = false
                            textSelectionOwnerMediaId = targetId
                            selectableOcrWords = words
                            selectableOcrImageSize = Size(
                                result.imageWidth.toFloat(),
                                result.imageHeight.toFloat()
                            )
                            textSelectionRange = null
                            isDraggingTextSelection = false
                            textSelectionModeActive = true
                        }
                    }
                }
            }
        }

        LaunchedEffect(isOcrSupported, viewerTextSelectionEnabled) {
            if (isOcrSupported && viewerTextSelectionEnabled) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        OcrEngine.getInstance(context).warmUpIfDownloaded()
                    }
                }
            }
        }

        // Quietly populate ocr_layouts after settling on a photo so tapping Select Text is instant even
        // for photos indexed before persisted OCR boxes existed or newly captured unindexed photos.
        LaunchedEffect(
            currentItem?.id,
            resolvedCurrentUri,
            viewerTextSelectionEnabled,
            isOcrSupported,
            activeHighlight
        ) {
            if (activeHighlight != null) return@LaunchedEffect
            val targetItem = currentItem ?: return@LaunchedEffect
            val targetUri = resolvedCurrentUri ?: targetItem.uri
            if (!isOcrSupported || !viewerTextSelectionEnabled) return@LaunchedEffect
            if (targetItem.isVideo || !targetItem.localExists) return@LaunchedEffect
            val numericId = targetItem.id.toLongOrNull() ?: return@LaunchedEffect

            delay(120L)

            withContext(Dispatchers.IO) {
                val ocrEngine = OcrEngine.getInstance(context)
                if (!ocrEngine.isModelDownloaded()) return@withContext
                val db = DatabaseProvider.getDatabase(context)
                val cacheState = OcrCacheStore.lookupOcrCacheState(
                    db = db,
                    mediaId = numericId,
                    expectedDateModified = targetItem.dateModified
                )
                if (cacheState.cachedResult != null) return@withContext
                // Skip normal camera roll photos that background indexing already confirmed have zero text
                if (cacheState.isOcrIndexed && !cacheState.hasSearchableText) return@withContext

                val fresh = runCatching {
                    ocrEngine.recognizeUriForViewer(context, targetUri, targetItem.path)
                }.getOrNull()
                if (fresh != null) {
                    withContext(NonCancellable) {
                        OcrCacheStore.saveCachedOcrResult(
                            db = db,
                            mediaId = numericId,
                            dateModified = targetItem.dateModified,
                            result = fresh
                        )
                    }
                }
            }
        }

        LaunchedEffect(activeOcrWork?.state, autoRunOcrAfterDownload) {
            if (autoRunOcrAfterDownload && activeOcrWork?.state == WorkInfo.State.SUCCEEDED) {
                autoRunOcrAfterDownload = false
                showOcrModelDownloadSheet = false
                if (OcrEngine.getInstance(context).isModelDownloaded()) {
                    runViewerTextRecognition()
                }
            }
        }

        LaunchedEffect(pagerState.currentPage, activeHighlight, galleryItems) {
            val visibleId = galleryItems.getOrNull(pagerState.currentPage)?.id
            if (activeHighlight == null || (highlightOwnerMediaId != null && highlightOwnerMediaId != visibleId)) {
                highlightOverlayVisible = false
                highlightSpotlightVisible = false
                highlightRects = emptyList()
                highlightImageSize = null
                highlightOwnerMediaId = null
            }
            if (textSelectionOwnerMediaId != null && textSelectionOwnerMediaId != visibleId) {
                ocrRecognitionJob?.cancel()
                ocrRecognitionJob = null
                isOcrRecognizing = false
                textSelectionModeActive = false
                textSelectionOwnerMediaId = null
                selectableOcrWords = emptyList()
                selectableOcrImageSize = null
                textSelectionRange = null
                isDraggingTextSelection = false
            }
        }

        LaunchedEffect(galleryItems, mediaId) {
            if (!hasInitialScrolled && galleryItems.isNotEmpty()) {
                val targetIndex = galleryItems.indexOfFirst {
                    it.id == mediaId || it.uri.toString() == mediaId || it.path == mediaId
                }
                if (targetIndex >= 0) {
                    if (rawGalleryItems.isNotEmpty() || galleryItems.size > 1) {
                        if (pagerState.currentPage != targetIndex) {
                            pagerState.scrollToPage(targetIndex)
                        }
                        hasInitialScrolled = true
                    }
                }
            }
        }

        // Hoisted search-result highlight runner: checks persisted ocr_layouts first (<10ms), then
        // fast viewer OCR (saving into ocr_layouts so Select Text is also hot), and only falls back to
        // the higher-resolution highlight profile if the fast pass misses the query text.
        LaunchedEffect(
            activeHighlight,
            currentItem?.id,
            resolvedCurrentUri,
            hasInitialScrolled
        ) {
            val currentQuery = activeHighlight ?: return@LaunchedEffect
            val targetItem = currentItem ?: return@LaunchedEffect
            val targetUri = resolvedCurrentUri ?: targetItem.uri
            if (targetItem.isVideo || !targetItem.localExists) return@LaunchedEffect
            if (!hasInitialScrolled &&
                targetItem.id != mediaId &&
                targetItem.uri.toString() != mediaId &&
                targetItem.path != mediaId
            ) {
                return@LaunchedEffect
            }

            fun android.graphics.Rect.toOcrRect() =
                OcrRect(left, top, right, bottom)

            fun matchBoxes(result: OcrResult): List<android.graphics.Rect> {
                val matched = OcrPostProcessor.findMatchingHighlightBoxes(
                    lines = result.lines.map { line ->
                        Triple(
                            line.text,
                            line.boundingBox.toOcrRect(),
                            line.words.map { w -> w.text to w.boundingBox.toOcrRect() }
                        )
                    },
                    query = currentQuery
                )
                return matched.map { r -> android.graphics.Rect(r.left, r.top, r.right, r.bottom) }
            }

            var foundRects = emptyList<android.graphics.Rect>()
            var imgSize: Size? = null
            withContext(Dispatchers.IO) {
                try {
                    val db = DatabaseProvider.getDatabase(context)
                    val numericId = targetItem.id.toLongOrNull()
                    val cachedOcr = if (numericId != null) {
                        OcrCacheStore.getCachedOcrResult(
                            db = db,
                            mediaId = numericId,
                            expectedDateModified = targetItem.dateModified
                        )
                    } else {
                        null
                    }
                    val ocrEngine = OcrEngine.getInstance(context)
                    var bestResult = cachedOcr
                    if (bestResult != null) {
                        foundRects = matchBoxes(bestResult)
                        imgSize = Size(
                            bestResult.imageWidth.toFloat(),
                            bestResult.imageHeight.toFloat()
                        )
                    } else if (ocrEngine.isModelDownloaded()) {
                        val fastResult = ocrEngine.recognizeUriForViewer(context, targetUri, targetItem.path)
                        if (fastResult != null) {
                            bestResult = fastResult
                            if (numericId != null) {
                                withContext(NonCancellable) {
                                    OcrCacheStore.saveCachedOcrResult(
                                        db = db,
                                        mediaId = numericId,
                                        dateModified = targetItem.dateModified,
                                        result = fastResult
                                    )
                                }
                            }
                            foundRects = matchBoxes(fastResult)
                            imgSize = Size(
                                fastResult.imageWidth.toFloat(),
                                fastResult.imageHeight.toFloat()
                            )
                        }
                    }

                    // Fallback high-resolution pass only when query wasn't found in cached/fast layout
                    if (foundRects.isEmpty() && ocrEngine.isModelDownloaded()) {
                        val hiResResult = ocrEngine.recognizeUri(
                            context = context,
                            uri = targetUri,
                            filePath = targetItem.path,
                            maxDim = 2048
                        )
                        if (hiResResult != null) {
                            val hiResMatches = matchBoxes(hiResResult)
                            if (hiResMatches.isNotEmpty() || hiResResult.lines.size > (bestResult?.lines?.size ?: 0)) {
                                if (numericId != null) {
                                    withContext(NonCancellable) {
                                        OcrCacheStore.saveCachedOcrResult(
                                            db = db,
                                            mediaId = numericId,
                                            dateModified = targetItem.dateModified,
                                            result = hiResResult
                                        )
                                    }
                                }
                                if (hiResMatches.isNotEmpty()) {
                                    foundRects = hiResMatches
                                    imgSize = Size(
                                        hiResResult.imageWidth.toFloat(),
                                        hiResResult.imageHeight.toFloat()
                                    )
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.e("DetailScreen", "OCR highlight failed", e)
                }
            }

            if (currentItem?.id == targetItem.id) {
                highlightOwnerMediaId = targetItem.id
                highlightRects = foundRects
                highlightImageSize = imgSize
                if (foundRects.isNotEmpty()) {
                    highlightOverlayVisible = true
                    highlightSpotlightVisible = true
                    delay(1600L)
                    if (highlightOwnerMediaId == targetItem.id) {
                        highlightSpotlightVisible = false
                    }
                    delay(4400L)
                    if (highlightOwnerMediaId == targetItem.id) {
                        highlightOverlayVisible = false
                    }
                } else {
                    highlightOverlayVisible = false
                    highlightSpotlightVisible = false
                }
            }
        }
    }
}
