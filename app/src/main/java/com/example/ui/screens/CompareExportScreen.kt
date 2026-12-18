package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AiProductCopy
import com.example.model.BatchExportSettings
import com.example.model.BatchPhotoItem
import com.example.model.ExportFormat
import com.example.ui.BatchStudioUiState
import com.example.ui.components.AiErrorBanner
import com.example.ui.components.CheckerboardCanvas
import com.example.ui.components.GeminiAiBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioPhotoThumbnail
import com.example.ui.components.formatBytesLabel
import com.example.ui.theme.CyanPulse
import kotlin.math.roundToInt

@Composable
fun CompareExportScreen(
    uiState: BatchStudioUiState,
    onSelectCompareItem: (String) -> Unit,
    onGenerateProductCopy: (String) -> Unit,
    onDismissError: () -> Unit,
    onUpdateExportSettings: (BatchExportSettings) -> Unit,
    onSaveAllToGallery: () -> Unit,
    onShareBatch: () -> Unit,
    onGoToStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    val readyItems = remember(uiState.items) {
        uiState.items.filter { it.processedFilePath != null }
    }
    val selectedItem = remember(readyItems, uiState.selectedCompareItemId) {
        readyItems.find { it.id == uiState.selectedCompareItemId } ?: readyItems.firstOrNull()
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        if (readyItems.isEmpty() || selectedItem == null) {
            EmptyCompareState(
                onGoToStudio = onGoToStudio,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 520.dp)
                    .padding(24.dp)
            )
            return@Box
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 1040.dp)
        ) {
            val isWide = maxWidth >= 720.dp

            if (isWide) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1.15f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CompareViewerBlock(
                            item = selectedItem,
                            readyItems = readyItems,
                            onSelectItem = onSelectCompareItem
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(0.85f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (uiState.aiErrorMessage != null) {
                            AiErrorBanner(
                                message = uiState.aiErrorMessage,
                                onDismiss = onDismissError
                            )
                        }
                        AiProductCopyCard(
                            item = selectedItem,
                            isGenerating = uiState.isGeneratingCopy,
                            onGenerate = { onGenerateProductCopy(selectedItem.id) }
                        )
                        ExportControlsBlock(
                            readyCount = readyItems.size,
                            exportSettings = uiState.exportSettings,
                            isExporting = uiState.isExporting,
                            onUpdateExportSettings = onUpdateExportSettings,
                            onSaveAllToGallery = onSaveAllToGallery,
                            onShareBatch = onShareBatch
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (uiState.aiErrorMessage != null) {
                        AiErrorBanner(
                            message = uiState.aiErrorMessage,
                            onDismiss = onDismissError
                        )
                    }
                    CompareViewerBlock(
                        item = selectedItem,
                        readyItems = readyItems,
                        onSelectItem = onSelectCompareItem
                    )
                    AiProductCopyCard(
                        item = selectedItem,
                        isGenerating = uiState.isGeneratingCopy,
                        onGenerate = { onGenerateProductCopy(selectedItem.id) }
                    )
                    ExportControlsBlock(
                        readyCount = readyItems.size,
                        exportSettings = uiState.exportSettings,
                        isExporting = uiState.isExporting,
                        onUpdateExportSettings = onUpdateExportSettings,
                        onSaveAllToGallery = onSaveAllToGallery,
                        onShareBatch = onShareBatch
                    )
                }
            }
        }
    }
}

@Composable
private fun CompareViewerBlock(
    item: BatchPhotoItem,
    readyItems: List<BatchPhotoItem>,
    onSelectItem: (String) -> Unit
) {
    var splitFraction by remember(item.id) { mutableFloatStateOf(0.5f) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.source.displayName,
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "${item.processedWidth}×${item.processedHeight} • ${formatBytesLabel(item.processedSizeBytes)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (item.isAiGenerated) {
                    GeminiAiBadge()
                }
                StatusPill(status = item.status)
            }
        }

        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(MaterialTheme.shapes.large)
                    .testTag("compare_slider")
                    .pointerInput(item.id) {
                        detectHorizontalDragGestures { change, dragAmount ->
                            change.consume()
                            val widthPx = size.width.toFloat().coerceAtLeast(1f)
                            splitFraction = (splitFraction + dragAmount / widthPx).coerceIn(0.05f, 0.95f)
                        }
                    }
            ) {
                val widthPx = with(LocalDensity.current) { maxWidth.toPx() }
                val handleX = (widthPx * splitFraction).roundToInt()

                CheckerboardCanvas(modifier = Modifier.fillMaxSize())

                StudioPhotoThumbnail(
                    source = item.source,
                    processedPath = item.processedFilePath,
                    contentDescription = "Processed studio photo",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )

                val leftClipShape = remember(splitFraction) {
                    GenericShape { size, _ ->
                        moveTo(0f, 0f)
                        lineTo(size.width * splitFraction, 0f)
                        lineTo(size.width * splitFraction, size.height)
                        lineTo(0f, size.height)
                        close()
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(leftClipShape)
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    StudioPhotoThumbnail(
                        source = item.source,
                        processedPath = null,
                        contentDescription = "Original photo",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                }

                Box(
                    modifier = Modifier
                        .offset { IntOffset(handleX - 1, 0) }
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(CyanPulse)
                )

                Surface(
                    shape = CircleShape,
                    color = CyanPulse,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .offset { IntOffset(handleX - 20.dp.roundToPx(), 0) }
                        .align(Alignment.CenterStart)
                        .size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.CompareArrows,
                            contentDescription = stringResource(R.string.cd_compare_handle),
                            tint = Color.Black,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.label_before),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = CyanPulse.copy(alpha = 0.88f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.label_after),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.Black,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Text(
            text = item.statusNote ?: stringResource(R.string.drag_to_compare),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (readyItems.size > 1) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                items(readyItems, key = { it.id }) { batchItem ->
                    val isSelected = batchItem.id == item.id
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(MaterialTheme.shapes.small)
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) CyanPulse else MaterialTheme.colorScheme.outline,
                                shape = MaterialTheme.shapes.small
                            )
                            .clickable { onSelectItem(batchItem.id) }
                    ) {
                        CheckerboardCanvas(modifier = Modifier.fillMaxSize(), cellSize = 6.dp)
                        StudioPhotoThumbnail(
                            source = batchItem.source,
                            processedPath = batchItem.processedFilePath,
                            contentDescription = batchItem.source.displayName,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiProductCopyCard(
    item: BatchPhotoItem,
    isGenerating: Boolean,
    onGenerate: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val copy: AiProductCopy? = item.aiProductCopy

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, CyanPulse.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = CyanPulse,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "AI E-Commerce Copy",
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                if (copy != null) {
                    TextButton(
                        onClick = {
                            val formatted = buildString {
                                appendLine(copy.title)
                                appendLine()
                                appendLine(copy.description)
                                if (copy.tags.isNotEmpty()) {
                                    appendLine()
                                    append(copy.tags.joinToString(" • "))
                                }
                            }
                            clipboard.setText(AnnotatedString(formatted))
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy")
                    }
                }
            }

            if (copy == null) {
                Text(
                    text = "Use Gemini 4 Hydrogen to generate a catalog title, description, SEO tags, and studio lighting tip for this photo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilledTonalButton(
                    onClick = onGenerate,
                    enabled = !isGenerating,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("generate_ai_copy_button")
                ) {
                    if (isGenerating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.action_generate_copy))
                    }
                }
            } else {
                Text(
                    text = copy.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = CyanPulse
                )
                if (copy.description.isNotBlank()) {
                    Text(
                        text = copy.description,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                if (copy.tags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        copy.tags.forEach { tag ->
                            AssistChip(
                                onClick = { clipboard.setText(AnnotatedString(tag)) },
                                label = {
                                    Text(
                                        text = "#$tag",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }
                }
                if (copy.lightingTip.isNotBlank()) {
                    Text(
                        text = "Lighting tip: ${copy.lightingTip}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ExportControlsBlock(
    readyCount: Int,
    exportSettings: BatchExportSettings,
    isExporting: Boolean,
    onUpdateExportSettings: (BatchExportSettings) -> Unit,
    onSaveAllToGallery: () -> Unit,
    onShareBatch: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.section_export_settings),
                style = MaterialTheme.typography.titleLarge
            )

            OutlinedTextField(
                value = exportSettings.filenamePrefix,
                onValueChange = { onUpdateExportSettings(exportSettings.copy(filenamePrefix = it)) },
                label = { Text(stringResource(R.string.label_file_prefix)) },
                supportingText = {
                    val samplePrefix = exportSettings.filenamePrefix.trim().ifEmpty { "studio_batch" }
                    Text(
                        text = "Outputs: ${samplePrefix}_01.${exportSettings.format.extension}, ${samplePrefix}_02.${exportSettings.format.extension}...",
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("export_prefix_input"),
                shape = MaterialTheme.shapes.medium
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.label_output_format),
                    style = MaterialTheme.typography.titleSmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ExportFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = exportSettings.format == fmt,
                            onClick = { onUpdateExportSettings(exportSettings.copy(format = fmt)) },
                            label = { Text("${fmt.label} (.${fmt.extension})") },
                            modifier = Modifier.testTag("format_${fmt.name.lowercase()}")
                        )
                    }
                }
            }

            if (exportSettings.format == ExportFormat.JPEG) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.label_jpeg_quality),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "${exportSettings.jpegQuality}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = CyanPulse
                        )
                    }
                    Slider(
                        value = exportSettings.jpegQuality.toFloat(),
                        onValueChange = {
                            onUpdateExportSettings(exportSettings.copy(jpegQuality = it.roundToInt()))
                        },
                        valueRange = 70f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = CyanPulse,
                            activeTrackColor = CyanPulse
                        )
                    )
                }
            }

            Button(
                onClick = onSaveAllToGallery,
                enabled = !isExporting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_gallery_button"),
                shape = MaterialTheme.shapes.medium
            ) {
                if (isExporting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text("${stringResource(R.string.action_save_gallery)} ($readyCount)")
            }

            OutlinedButton(
                onClick = onShareBatch,
                enabled = !isExporting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("share_batch_button"),
                shape = MaterialTheme.shapes.medium
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.action_share_batch))
            }
        }
    }
}

@Composable
private fun EmptyCompareState(
    onGoToStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.PhotoLibrary,
                    contentDescription = null,
                    tint = CyanPulse,
                    modifier = Modifier.size(32.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.compare_empty_title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.compare_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = onGoToStudio,
            modifier = Modifier.height(48.dp)
        ) {
            Text("Open Studio")
        }
    }
}
