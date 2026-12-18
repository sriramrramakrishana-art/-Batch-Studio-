package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.ai.FirebaseStudioAiRepository
import com.example.data.ai.StudioAiRepository
import com.example.data.history.BatchHistoryRepository
import com.example.data.imaging.BatchMediaExporter
import com.example.data.imaging.StudioBitmapProcessor
import com.example.model.BackdropPreset
import com.example.model.BatchExportSettings
import com.example.model.BatchHistoryEntry
import com.example.model.BatchPhotoItem
import com.example.model.ExportAspectRatio
import com.example.model.ExportFormat
import com.example.model.PhotoProcessStatus
import com.example.model.PhotoSource
import com.example.model.StudioOperation
import com.example.model.ToneAdjustments
import com.google.firebase.ai.type.QuotaExceededException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private const val TAG = "BatchStudioVM"

enum class StudioTab {
    STUDIO,
    EXPORT,
    HISTORY
}

data class BatchStudioUiState(
    val activeTab: StudioTab = StudioTab.STUDIO,
    val items: List<BatchPhotoItem> = emptyList(),
    val selectedCompareItemId: String? = null,
    val operation: StudioOperation = StudioOperation.AI_REMOVE_BG,
    val backdrop: BackdropPreset = BackdropPreset.PURE_WHITE,
    val customScenePrompt: String = "",
    val aspectRatio: ExportAspectRatio = ExportAspectRatio.SQUARE_1_1,
    val adjustments: ToneAdjustments = ToneAdjustments(),
    val exportSettings: BatchExportSettings = BatchExportSettings(),
    val isProcessing: Boolean = false,
    val processedCount: Int = 0,
    val totalToProcess: Int = 0,
    val isExporting: Boolean = false,
    val isRecommendingPreset: Boolean = false,
    val aiDirectorRationale: String? = null,
    val isGeneratingCopy: Boolean = false,
    val aiErrorMessage: String? = null,
    val isAiConnected: Boolean = true,
    val toastMessage: String? = null,
    val historyEntries: List<BatchHistoryEntry> = emptyList()
)

class BatchStudioViewModel(application: Application) : AndroidViewModel(application) {

    private val aiRepository: StudioAiRepository by lazy { FirebaseStudioAiRepository() }
    private val historyRepository = BatchHistoryRepository(application.applicationContext)

    private val _uiState = MutableStateFlow(BatchStudioUiState())
    val uiState: StateFlow<BatchStudioUiState> = _uiState.asStateFlow()

    private var batchJob: Job? = null

    init {
        viewModelScope.launch {
            historyRepository.historyFlow.collect { entries ->
                _uiState.update { it.copy(historyEntries = entries) }
            }
        }
    }

    fun selectTab(tab: StudioTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun selectOperation(operation: StudioOperation) {
        _uiState.update { state ->
            val adjustedBackdrop = when {
                operation == StudioOperation.AI_SCENE && !state.backdrop.isAiScene -> BackdropPreset.MARBLE_SCENE
                operation == StudioOperation.AI_REMOVE_BG && state.backdrop.isAiScene -> BackdropPreset.PURE_WHITE
                else -> state.backdrop
            }
            state.copy(operation = operation, backdrop = adjustedBackdrop, aiErrorMessage = null)
        }
    }

    fun selectBackdrop(backdrop: BackdropPreset) {
        _uiState.update { it.copy(backdrop = backdrop) }
    }

    fun updateCustomScenePrompt(prompt: String) {
        _uiState.update { it.copy(customScenePrompt = prompt) }
    }

    fun selectAspectRatio(aspectRatio: ExportAspectRatio) {
        _uiState.update { it.copy(aspectRatio = aspectRatio) }
    }

    fun updateAdjustments(adjustments: ToneAdjustments) {
        _uiState.update { it.copy(adjustments = adjustments) }
    }

    fun resetAdjustments() {
        _uiState.update { it.copy(adjustments = ToneAdjustments()) }
    }

    fun updateExportSettings(settings: BatchExportSettings) {
        _uiState.update { it.copy(exportSettings = settings) }
    }

    fun selectCompareItem(itemId: String) {
        _uiState.update {
            it.copy(
                selectedCompareItemId = itemId,
                activeTab = StudioTab.EXPORT,
                aiErrorMessage = null
            )
        }
    }

    fun dismissAiError() {
        _uiState.update { it.copy(aiErrorMessage = null) }
    }

    fun consumeToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun addPickedUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val context = getApplication<Application>().applicationContext
        val currentCount = _uiState.value.items.size

        val newItems = uris.mapIndexed { index, uri ->
            val name = resolveDisplayName(context, uri) ?: "photo_${currentCount + index + 1}"
            BatchPhotoItem(
                id = UUID.randomUUID().toString(),
                source = PhotoSource.UriSource(uri = uri, displayName = name)
            )
        }

        _uiState.update { state ->
            state.copy(
                items = state.items + newItems,
                toastMessage = "Added ${newItems.size} photo(s) to batch queue."
            )
        }
    }

    fun loadSampleBatch() {
        val sampleSources = listOf(
            PhotoSource.SampleDrawableSource(R.drawable.img_sample_sneaker_1797563937011, "sneaker_studio.jpg"),
            PhotoSource.SampleDrawableSource(R.drawable.img_sample_bottle_1797563937432, "serum_bottle.jpg"),
            PhotoSource.SampleDrawableSource(R.drawable.img_sample_watch_1797563937683, "steel_watch.jpg")
        )
        val newItems = sampleSources.map { src ->
            BatchPhotoItem(
                id = UUID.randomUUID().toString(),
                source = src
            )
        }
        _uiState.update { state ->
            state.copy(
                items = state.items + newItems,
                toastMessage = "Loaded 3 sample product photos."
            )
        }
    }

    fun removeItem(itemId: String) {
        _uiState.update { state ->
            val filtered = state.items.filterNot { it.id == itemId }
            val nextCompare = if (state.selectedCompareItemId == itemId) {
                filtered.firstOrNull { it.processedFilePath != null }?.id
            } else {
                state.selectedCompareItemId
            }
            state.copy(items = filtered, selectedCompareItemId = nextCompare)
        }
    }

    fun clearQueue() {
        if (_uiState.value.isProcessing) return
        _uiState.update {
            it.copy(
                items = emptyList(),
                selectedCompareItemId = null,
                aiDirectorRationale = null,
                aiErrorMessage = null
            )
        }
    }

    fun recommendSmartPreset() {
        val firstItem = _uiState.value.items.firstOrNull() ?: return
        if (_uiState.value.isRecommendingPreset || _uiState.value.isProcessing) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(isRecommendingPreset = true, aiErrorMessage = null, aiDirectorRationale = null)
            }
            try {
                val context = getApplication<Application>().applicationContext
                val decoded = withContext(Dispatchers.IO) {
                    StudioBitmapProcessor.decodeSourceBitmap(context, firstItem.source, maxDimension = 768)
                }
                val rec = aiRepository.recommendStudioPreset(decoded)
                decoded.recycle()

                _uiState.update { state ->
                    state.copy(
                        isRecommendingPreset = false,
                        operation = rec.recommendedOperation,
                        backdrop = rec.recommendedBackdrop,
                        aspectRatio = rec.recommendedAspect,
                        customScenePrompt = rec.customPrompt,
                        aiDirectorRationale = rec.rationale,
                        toastMessage = "Gemini Studio Director applied recommended preset."
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Smart preset timed out", e)
                _uiState.update {
                    it.copy(
                        isRecommendingPreset = false,
                        aiErrorMessage = "AI Smart Preset timed out. Please try again."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Smart preset failed", e)
                _uiState.update {
                    it.copy(
                        isRecommendingPreset = false,
                        aiErrorMessage = formatAiError(e)
                    )
                }
            }
        }
    }

    fun generateCopyForItem(itemId: String) {
        val item = _uiState.value.items.find { it.id == itemId } ?: return
        if (_uiState.value.isGeneratingCopy) return

        viewModelScope.launch {
            _uiState.update { it.copy(isGeneratingCopy = true, aiErrorMessage = null) }
            try {
                val context = getApplication<Application>().applicationContext
                val decoded = withContext(Dispatchers.IO) {
                    StudioBitmapProcessor.decodeSourceBitmap(context, item.source, maxDimension = 768)
                }
                val copy = aiRepository.generateProductCopy(decoded, item.source.displayName)
                decoded.recycle()

                _uiState.update { state ->
                    state.copy(
                        isGeneratingCopy = false,
                        items = state.items.map {
                            if (it.id == itemId) it.copy(aiProductCopy = copy) else it
                        },
                        toastMessage = "Generated AI product copy & SEO tags."
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Product copy generation timed out", e)
                _uiState.update {
                    it.copy(
                        isGeneratingCopy = false,
                        aiErrorMessage = "AI product copy timed out. Please try again."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Product copy generation failed", e)
                _uiState.update {
                    it.copy(
                        isGeneratingCopy = false,
                        aiErrorMessage = formatAiError(e)
                    )
                }
            }
        }
    }

    fun processBatch() {
        val snapshot = _uiState.value
        if (snapshot.isProcessing || snapshot.items.isEmpty()) return

        batchJob?.cancel()
        batchJob = viewModelScope.launch {
            val context = getApplication<Application>().applicationContext
            val batchId = "batch_${System.currentTimeMillis()}"
            val itemsToProcess = snapshot.items

            _uiState.update { state ->
                state.copy(
                    isProcessing = true,
                    processedCount = 0,
                    totalToProcess = itemsToProcess.size,
                    aiErrorMessage = null,
                    items = state.items.map {
                        it.copy(status = PhotoProcessStatus.QUEUED, statusNote = null)
                    }
                )
            }

            val exportedPaths = mutableListOf<String>()
            var anyAiUsed = false
            var firstProcessedId: String? = null
            var lastErrorMsg: String? = null

            try {
                itemsToProcess.forEachIndexed { index, item ->
                    _uiState.update { state ->
                        state.copy(
                            items = state.items.map {
                                if (it.id == item.id) it.copy(status = PhotoProcessStatus.PROCESSING) else it
                            }
                        )
                    }

                    try {
                        val decoded = withContext(Dispatchers.IO) {
                            StudioBitmapProcessor.decodeSourceBitmap(context, item.source)
                        }
                        val origW = decoded.width
                        val origH = decoded.height

                        val result = aiRepository.processPhoto(
                            sourceBitmap = decoded,
                            operation = snapshot.operation,
                            backdrop = snapshot.backdrop,
                            customPrompt = snapshot.customScenePrompt,
                            aspectRatio = snapshot.aspectRatio,
                            adjustments = snapshot.adjustments
                        )

                        val safePrefix = snapshot.exportSettings.filenamePrefix
                            .trim()
                            .ifEmpty { "studio_batch" }
                            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
                        val numberedName = "${safePrefix}_${(index + 1).toString().padStart(2, '0')}"

                        val savedFile = withContext(Dispatchers.IO) {
                            StudioBitmapProcessor.saveBitmapToFile(
                                context = context,
                                bitmap = result.outputBitmap,
                                batchId = batchId,
                                filename = numberedName,
                                format = snapshot.exportSettings.format,
                                jpegQuality = snapshot.exportSettings.jpegQuality
                            )
                        }

                        if (result.isAiGenerated) anyAiUsed = true
                        exportedPaths.add(savedFile.absolutePath)
                        if (firstProcessedId == null) firstProcessedId = item.id

                        _uiState.update { state ->
                            state.copy(
                                processedCount = index + 1,
                                items = state.items.map {
                                    if (it.id == item.id) {
                                        it.copy(
                                            originalWidth = origW,
                                            originalHeight = origH,
                                            processedFilePath = savedFile.absolutePath,
                                            processedWidth = result.outputBitmap.width,
                                            processedHeight = result.outputBitmap.height,
                                            processedSizeBytes = savedFile.length(),
                                            status = PhotoProcessStatus.READY,
                                            statusNote = result.processingSummary,
                                            isAiGenerated = result.isAiGenerated
                                        )
                                    } else {
                                        it
                                    }
                                }
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Batch item failed: ${item.source.displayName}", e)
                        val msg = formatAiError(e)
                        lastErrorMsg = msg
                        _uiState.update { state ->
                            state.copy(
                                processedCount = index + 1,
                                items = state.items.map {
                                    if (it.id == item.id) {
                                        it.copy(
                                            status = PhotoProcessStatus.ERROR,
                                            statusNote = msg
                                        )
                                    } else {
                                        it
                                    }
                                }
                            )
                        }
                    }
                }

                if (exportedPaths.isNotEmpty()) {
                    historyRepository.addEntry(
                        BatchHistoryEntry(
                            id = batchId,
                            timestampMillis = System.currentTimeMillis(),
                            operationLabel = snapshot.operation.label,
                            backdropLabel = snapshot.backdrop.label,
                            aspectLabel = snapshot.aspectRatio.label,
                            itemCount = exportedPaths.size,
                            outputPaths = exportedPaths,
                            usedGeminiAi = anyAiUsed
                        )
                    )
                }

                _uiState.update { state ->
                    state.copy(
                        isProcessing = false,
                        aiErrorMessage = lastErrorMsg,
                        selectedCompareItemId = firstProcessedId ?: state.selectedCompareItemId,
                        activeTab = if (firstProcessedId != null) StudioTab.EXPORT else state.activeTab,
                        toastMessage = if (exportedPaths.isNotEmpty()) {
                            "Batch complete: ${exportedPaths.size} photo(s) ready."
                        } else {
                            "Batch finished with errors."
                        }
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update { state ->
                    state.copy(
                        isProcessing = false,
                        toastMessage = "Batch processing cancelled."
                    )
                }
            }
        }
    }

    fun cancelBatch() {
        batchJob?.cancel()
    }

    fun saveAllToGallery() {
        val state = _uiState.value
        val readyItems = state.items.filter { it.processedFilePath != null }
        if (readyItems.isEmpty() || state.isExporting) return

        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            val context = getApplication<Application>().applicationContext
            val safePrefix = state.exportSettings.filenamePrefix
                .trim()
                .ifEmpty { "studio_batch" }
                .replace(Regex("[^a-zA-Z0-9_-]"), "_")

            val files = readyItems.mapIndexedNotNull { idx, item ->
                val path = item.processedFilePath ?: return@mapIndexedNotNull null
                val name = "${safePrefix}_${(idx + 1).toString().padStart(2, '0')}"
                File(path) to name
            }

            val savedCount = withContext(Dispatchers.IO) {
                BatchMediaExporter.saveFilesToGallery(
                    context = context,
                    files = files,
                    format = state.exportSettings.format
                )
            }

            _uiState.update { current ->
                current.copy(
                    isExporting = false,
                    items = if (savedCount > 0) {
                        current.items.map {
                            if (it.processedFilePath != null) it.copy(status = PhotoProcessStatus.EXPORTED) else it
                        }
                    } else {
                        current.items
                    },
                    toastMessage = if (savedCount > 0) {
                        "Saved $savedCount photo(s) to Pictures/BatchStudio."
                    } else {
                        "Could not save photos to gallery."
                    }
                )
            }
        }
    }

    fun shareCurrentBatch(onLaunchShare: (Intent) -> Unit) {
        val state = _uiState.value
        val readyItems = state.items.filter { it.processedFilePath != null }
        if (readyItems.isEmpty()) return

        viewModelScope.launch {
            val context = getApplication<Application>().applicationContext
            val safePrefix = state.exportSettings.filenamePrefix
                .trim()
                .ifEmpty { "studio_batch" }
                .replace(Regex("[^a-zA-Z0-9_-]"), "_")

            val files = readyItems.mapIndexedNotNull { idx, item ->
                val path = item.processedFilePath ?: return@mapIndexedNotNull null
                val name = "${safePrefix}_${(idx + 1).toString().padStart(2, '0')}"
                File(path) to name
            }

            val intent = withContext(Dispatchers.IO) {
                BatchMediaExporter.buildShareIntent(context, files, state.exportSettings.format)
            }
            if (intent != null) {
                onLaunchShare(Intent.createChooser(intent, "Share Batch Studio Photos"))
            } else {
                _uiState.update { it.copy(toastMessage = "No processed files available to share.") }
            }
        }
    }

    fun shareHistoryEntry(entry: BatchHistoryEntry, onLaunchShare: (Intent) -> Unit) {
        viewModelScope.launch {
            val context = getApplication<Application>().applicationContext
            val files = entry.outputPaths.mapIndexedNotNull { idx, path ->
                val f = File(path)
                if (f.exists()) f to "batch_${idx + 1}" else null
            }
            val format = if (entry.outputPaths.firstOrNull()?.endsWith(".jpg", true) == true) {
                ExportFormat.JPEG
            } else {
                ExportFormat.PNG
            }
            val intent = withContext(Dispatchers.IO) {
                BatchMediaExporter.buildShareIntent(context, files, format)
            }
            if (intent != null) {
                onLaunchShare(Intent.createChooser(intent, "Share Saved Batch"))
            } else {
                _uiState.update { it.copy(toastMessage = "Saved batch files are no longer on disk.") }
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            historyRepository.clearHistory()
            _uiState.update { it.copy(toastMessage = "Batch history cleared.") }
        }
    }

    private fun formatAiError(e: Exception): String = when (e) {
        is TimeoutCancellationException -> "Gemini AI request timed out. Please retry."
        is QuotaExceededException -> "AI quota exceeded. Note: Gemini image generation requires the Firebase Blaze plan."
        else -> e.localizedMessage ?: "AI processing failed."
    }

    private fun resolveDisplayName(context: android.content.Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        } catch (_: Exception) {
            null
        }
    }
}
