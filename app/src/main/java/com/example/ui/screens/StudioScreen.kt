package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BackdropPreset
import com.example.model.BatchPhotoItem
import com.example.model.ExportAspectRatio
import com.example.model.PhotoProcessStatus
import com.example.model.StudioOperation
import com.example.model.ToneAdjustments
import com.example.ui.BatchStudioUiState
import com.example.ui.components.AiErrorBanner
import com.example.ui.components.AiStudioBanner
import com.example.ui.components.BackdropSwatchItem
import com.example.ui.components.GeminiAiBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioPhotoThumbnail
import com.example.ui.components.formatBytesLabel
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.StudioObsidian

@Composable
fun StudioScreen(
    uiState: BatchStudioUiState,
    onPickPhotos: () -> Unit,
    onLoadSamples: () -> Unit,
    onRemoveItem: (String) -> Unit,
    onClearQueue: () -> Unit,
    onSelectOperation: (StudioOperation) -> Unit,
    onSelectBackdrop: (BackdropPreset) -> Unit,
    onUpdateCustomPrompt: (String) -> Unit,
    onSelectAspectRatio: (ExportAspectRatio) -> Unit,
    onUpdateAdjustments: (ToneAdjustments) -> Unit,
    onResetAdjustments: () -> Unit,
    onRecommendPreset: () -> Unit,
    onDismissError: () -> Unit,
    onProcessBatch: () -> Unit,
    onCancelBatch: () -> Unit,
    onInspectItem: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var polishExpanded by rememberSaveable { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 860.dp)
        ) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item(key = "ai_banner") {
                    AiStudioBanner(
                        hasPhotos = uiState.items.isNotEmpty(),
                        isRecommending = uiState.isRecommendingPreset,
                        rationale = uiState.aiDirectorRationale,
                        onRecommendPreset = onRecommendPreset
                    )
                }

                if (uiState.aiErrorMessage != null) {
                    item(key = "ai_error") {
                        AiErrorBanner(
                            message = uiState.aiErrorMessage,
                            onDismiss = onDismissError
                        )
                    }
                }

                if (uiState.items.isEmpty()) {
                    item(key = "hero_empty") {
                        StudioHeroCard(
                            onPickPhotos = onPickPhotos,
                            onLoadSamples = onLoadSamples
                        )
                    }
                } else {
                    item(key = "queue_header_bar") {
                        QueueImportToolbar(
                            count = uiState.items.size,
                            isProcessing = uiState.isProcessing,
                            onPickPhotos = onPickPhotos,
                            onClearQueue = onClearQueue
                        )
                    }
                }

                item(key = "operation_section") {
                    OperationSelectorSection(
                        selected = uiState.operation,
                        onSelect = onSelectOperation
                    )
                }

                item(key = "backdrop_section") {
                    BackdropSection(
                        selected = uiState.backdrop,
                        showCustomPrompt = uiState.operation == StudioOperation.AI_SCENE,
                        customPrompt = uiState.customScenePrompt,
                        onSelectBackdrop = onSelectBackdrop,
                        onUpdatePrompt = onUpdateCustomPrompt
                    )
                }

                item(key = "aspect_section") {
                    AspectRatioSection(
                        selected = uiState.aspectRatio,
                        onSelect = onSelectAspectRatio
                    )
                }

                item(key = "polish_section") {
                    TonePolishCard(
                        expanded = polishExpanded,
                        adjustments = uiState.adjustments,
                        onToggleExpand = { polishExpanded = !polishExpanded },
                        onUpdate = onUpdateAdjustments,
                        onReset = onResetAdjustments
                    )
                }

                if (uiState.items.isNotEmpty()) {
                    item(key = "queue_title") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.section_queue),
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "${uiState.items.size} staged",
                                style = MaterialTheme.typography.labelMedium,
                                color = CyanPulse
                            )
                        }
                    }

                    itemsIndexed(
                        items = uiState.items,
                        key = { _, item -> item.id }
                    ) { index, item ->
                        BatchQueueItemCard(
                            index = index,
                            item = item,
                            isProcessingAny = uiState.isProcessing,
                            onRemove = { onRemoveItem(item.id) },
                            onInspect = { onInspectItem(item.id) }
                        )
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            BatchActionFooter(
                itemCount = uiState.items.size,
                isProcessing = uiState.isProcessing,
                processedCount = uiState.processedCount,
                totalToProcess = uiState.totalToProcess,
                operationLabel = uiState.operation.shortLabel,
                onProcess = onProcessBatch,
                onCancel = onCancelBatch
            )
        }
    }
}

@Composable
private fun StudioHeroCard(
    onPickPhotos: () -> Unit,
    onLoadSamples: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_studio_hero_1797563936200),
                    contentDescription = stringResource(R.string.cd_hero_studio),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    StudioObsidian.copy(alpha = 0.88f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = CyanPulse.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, CyanPulse.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "GEMINI AI + UNLIMITED LOCAL",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanPulse,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.hero_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                }
            }

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.hero_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onPickPhotos,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("pick_photos_button"),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.action_pick_photos))
                    }

                    FilledTonalButton(
                        onClick = onLoadSamples,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("load_samples_button"),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.action_load_samples))
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueImportToolbar(
    count: Int,
    isProcessing: Boolean,
    onPickPhotos: () -> Unit,
    onClearQueue: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$count photo${if (count == 1) "" else "s"} staged",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Tap AI Smart Preset or configure modes below",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = onPickPhotos,
                    enabled = !isProcessing,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("add_more_photos_button"),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AddPhotoAlternate,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_add_more))
                }
                IconButton(
                    onClick = onClearQueue,
                    enabled = !isProcessing,
                    modifier = Modifier.testTag("clear_queue_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteSweep,
                        contentDescription = stringResource(R.string.action_clear_batch),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun OperationSelectorSection(
    selected: StudioOperation,
    onSelect: (StudioOperation) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(R.string.section_operation),
            style = MaterialTheme.typography.titleMedium
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(StudioOperation.entries) { op ->
                val isSelected = op == selected
                val icon: ImageVector = when (op) {
                    StudioOperation.AI_REMOVE_BG -> Icons.Filled.ContentCut
                    StudioOperation.AI_SCENE -> Icons.Filled.AutoAwesome
                    StudioOperation.AI_RETOUCH -> Icons.Filled.AutoFixHigh
                    StudioOperation.AI_EXPAND -> Icons.Filled.OpenInFull
                    StudioOperation.LOCAL_CUTOUT -> Icons.Filled.ContentCut
                    StudioOperation.RESIZE_FRAME -> Icons.Filled.AspectRatio
                }
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) CyanPulse else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier
                        .width(164.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { onSelect(op) }
                        .testTag("op_${op.name.lowercase()}")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (isSelected) CyanPulse else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = if (op.usesAiPipeline) "GEMINI AI" else "ON-DEVICE",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (op.usesAiPipeline) {
                                    CyanPulse
                                } else {
                                    MaterialTheme.colorScheme.tertiary
                                }
                            )
                        }
                        Text(
                            text = op.label,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = op.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BackdropSection(
    selected: BackdropPreset,
    showCustomPrompt: Boolean,
    customPrompt: String,
    onSelectBackdrop: (BackdropPreset) -> Unit,
    onUpdatePrompt: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(R.string.section_backdrop),
            style = MaterialTheme.typography.titleMedium
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(BackdropPreset.entries) { preset ->
                BackdropSwatchItem(
                    preset = preset,
                    selected = preset == selected,
                    onClick = { onSelectBackdrop(preset) },
                    modifier = Modifier.testTag("backdrop_${preset.name.lowercase()}")
                )
            }
        }

        AnimatedVisibility(visible = showCustomPrompt) {
            OutlinedTextField(
                value = customPrompt,
                onValueChange = onUpdatePrompt,
                label = { Text(stringResource(R.string.label_custom_scene_prompt)) },
                placeholder = { Text(stringResource(R.string.hint_custom_scene_prompt)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_scene_prompt_input"),
                shape = MaterialTheme.shapes.medium
            )
        }
    }
}

@Composable
private fun AspectRatioSection(
    selected: ExportAspectRatio,
    onSelect: (ExportAspectRatio) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.section_framing),
            style = MaterialTheme.typography.titleMedium
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ExportAspectRatio.entries) { ratio ->
                val isSelected = ratio == selected
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelect(ratio) },
                    label = {
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                            Text(
                                text = ratio.label,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = ratio.dimensionsLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.testTag("aspect_${ratio.name.lowercase()}")
                )
            }
        }
    }
}

@Composable
private fun TonePolishCard(
    expanded: Boolean,
    adjustments: ToneAdjustments,
    onToggleExpand: () -> Unit,
    onUpdate: (ToneAdjustments) -> Unit,
    onReset: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = null,
                        tint = CyanPulse,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.section_polish),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Margin ${adjustments.marginPercent.toInt()}% • Contrast ${(adjustments.contrast * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SliderRow(
                        label = stringResource(R.string.label_margin),
                        valueText = "${adjustments.marginPercent.toInt()}%",
                        value = adjustments.marginPercent,
                        valueRange = 0f..24f,
                        onValueChange = { onUpdate(adjustments.copy(marginPercent = it)) }
                    )
                    SliderRow(
                        label = stringResource(R.string.label_brightness),
                        valueText = String.format("%+.2f", adjustments.brightness),
                        value = adjustments.brightness,
                        valueRange = -0.25f..0.25f,
                        onValueChange = { onUpdate(adjustments.copy(brightness = it)) }
                    )
                    SliderRow(
                        label = stringResource(R.string.label_contrast),
                        valueText = "${(adjustments.contrast * 100).toInt()}%",
                        value = adjustments.contrast,
                        valueRange = 0.75f..1.45f,
                        onValueChange = { onUpdate(adjustments.copy(contrast = it)) }
                    )
                    SliderRow(
                        label = stringResource(R.string.label_saturation),
                        valueText = "${(adjustments.saturation * 100).toInt()}%",
                        value = adjustments.saturation,
                        valueRange = 0.5f..1.5f,
                        onValueChange = { onUpdate(adjustments.copy(saturation = it)) }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onReset) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Reset")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, style = MaterialTheme.typography.bodySmall)
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = CyanPulse
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = CyanPulse,
                activeTrackColor = CyanPulse
            )
        )
    }
}

@Composable
private fun BatchQueueItemCard(
    index: Int,
    item: BatchPhotoItem,
    isProcessingAny: Boolean,
    onRemove: () -> Unit,
    onInspect: () -> Unit
) {
    val isReady = item.processedFilePath != null
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(enabled = isReady) { onInspect() }
            .testTag("queue_item_$index")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StudioPhotoThumbnail(
                source = item.source,
                processedPath = item.processedFilePath,
                contentDescription = stringResource(R.string.cd_photo_thumbnail),
                modifier = Modifier
                    .size(64.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = item.source.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusPill(status = item.status)
                    if (item.isAiGenerated) {
                        GeminiAiBadge(text = "GEMINI AI")
                    }
                }
                if (item.processedWidth > 0) {
                    Text(
                        text = "${item.processedWidth}×${item.processedHeight} • ${formatBytesLabel(item.processedSizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (item.statusNote != null && item.status == PhotoProcessStatus.ERROR) {
                    Text(
                        text = item.statusNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isReady) {
                IconButton(
                    onClick = onInspect,
                    modifier = Modifier.testTag("inspect_item_$index")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Compare,
                        contentDescription = "Compare before and after",
                        tint = CyanPulse
                    )
                }
            }

            IconButton(
                onClick = onRemove,
                enabled = !isProcessingAny,
                modifier = Modifier.testTag("remove_item_$index")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.cd_remove_item),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun BatchActionFooter(
    itemCount: Int,
    isProcessing: Boolean,
    processedCount: Int,
    totalToProcess: Int,
    operationLabel: String,
    onProcess: () -> Unit,
    onCancel: () -> Unit
) {
    Surface(
        tonalElevation = 4.dp,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isProcessing && totalToProcess > 0) {
                val progress = processedCount.toFloat() / totalToProcess.toFloat()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Processing photo ${(processedCount + 1).coerceAtMost(totalToProcess)} of $totalToProcess...",
                        style = MaterialTheme.typography.bodySmall,
                        color = CyanPulse
                    )
                    Text(
                        text = "${(progress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = CyanPulse
                    )
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = CyanPulse,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isProcessing) {
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("cancel_batch_button"),
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text(stringResource(R.string.action_cancel_batch))
                    }
                } else {
                    Button(
                        onClick = onProcess,
                        enabled = itemCount > 0,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("process_batch_button"),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (itemCount > 0) {
                                "${stringResource(R.string.action_process_batch)} ($itemCount) • $operationLabel"
                            } else {
                                "Import Photos to Start Batch"
                            }
                        )
                    }
                }
            }
        }
    }
}
