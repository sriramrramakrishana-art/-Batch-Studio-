package com.example.model

import android.net.Uri
import androidx.annotation.DrawableRes

enum class StudioOperation(
    val label: String,
    val shortLabel: String,
    val description: String,
    val usesAiPipeline: Boolean
) {
    AI_REMOVE_BG(
        label = "AI Remove BG",
        shortLabel = "AI Cutout",
        description = "Gemini precision subject isolation onto transparent or studio backdrop",
        usesAiPipeline = true
    ),
    AI_SCENE(
        label = "AI Studio Scene",
        shortLabel = "AI Scene",
        description = "Gemini generative staging on luxury surfaces & realistic shadows",
        usesAiPipeline = true
    ),
    AI_RETOUCH(
        label = "AI Relight & Pro",
        shortLabel = "AI Relight",
        description = "Gemini studio relighting, glare cleanup & crisp detail recovery",
        usesAiPipeline = true
    ),
    AI_EXPAND(
        label = "AI Magic Expand",
        shortLabel = "AI Expand",
        description = "Gemini smart outpainting to fill target aspect ratio cleanly",
        usesAiPipeline = true
    ),
    LOCAL_CUTOUT(
        label = "Local Cutout",
        shortLabel = "Local BG",
        description = "Instant offline on-device matting onto transparent or solid canvas",
        usesAiPipeline = false
    ),
    RESIZE_FRAME(
        label = "Bulk Resize & Frame",
        shortLabel = "Resize",
        description = "Instant on-device aspect framing, padding, and color grade",
        usesAiPipeline = false
    )
}

enum class BackdropPreset(
    val label: String,
    val primaryColorHex: Long,
    val secondaryColorHex: Long,
    val isTransparent: Boolean = false,
    val isAiScene: Boolean = false
) {
    TRANSPARENT("Transparent", 0xFF2B3242, 0xFF1E2430, isTransparent = true),
    PURE_WHITE("Studio White", 0xFFFFFFFF, 0xFFF3F4F6),
    WARM_CREAM("Warm Cream", 0xFFF7F1E8, 0xFFEADBC8),
    OBSIDIAN("Obsidian", 0xFF111827, 0xFF090D16),
    SAGE_MIST("Sage Mist", 0xFFD9E8DC, 0xFFB8D4BE),
    CORAL_GLOW("Coral Glow", 0xFFFFE4D6, 0xFFFBCFE8),
    MARBLE_SCENE("Marble Pedestal", 0xFFE2E8F0, 0xFF94A3B8, isAiScene = true),
    OAK_SCENE("Warm Oak Studio", 0xFFD6B48C, 0xFF8C6239, isAiScene = true)
}

enum class ExportAspectRatio(
    val label: String,
    val dimensionsLabel: String,
    val widthRatio: Int?,
    val heightRatio: Int?,
    val targetLongEdge: Int
) {
    SQUARE_1_1("1:1", "1024×1024", 1, 1, 1024),
    PORTRAIT_3_4("3:4", "960×1280", 3, 4, 1280),
    STORY_9_16("9:16", "1080×1920", 9, 16, 1920),
    LANDSCAPE_16_9("16:9", "1920×1080", 16, 9, 1920),
    ORIGINAL("Original", "Source", null, null, 1440)
}

enum class ExportFormat(
    val label: String,
    val extension: String,
    val mimeType: String
) {
    PNG("PNG", "png", "image/png"),
    JPEG("JPEG", "jpg", "image/jpeg")
}

data class ToneAdjustments(
    val brightness: Float = 0f,
    val contrast: Float = 1.04f,
    val saturation: Float = 1.04f,
    val marginPercent: Float = 8f
)

data class BatchExportSettings(
    val filenamePrefix: String = "studio_batch",
    val format: ExportFormat = ExportFormat.PNG,
    val jpegQuality: Int = 92
)

enum class PhotoProcessStatus {
    QUEUED,
    PROCESSING,
    READY,
    EXPORTED,
    ERROR
}

sealed class PhotoSource {
    abstract val displayName: String

    data class UriSource(
        val uri: Uri,
        override val displayName: String
    ) : PhotoSource()

    data class SampleDrawableSource(
        @DrawableRes val drawableResId: Int,
        override val displayName: String
    ) : PhotoSource()
}

data class AiProductCopy(
    val title: String,
    val description: String,
    val tags: List<String>,
    val lightingTip: String
)

data class AiSmartPresetRecommendation(
    val recommendedOperation: StudioOperation,
    val recommendedBackdrop: BackdropPreset,
    val recommendedAspect: ExportAspectRatio,
    val customPrompt: String,
    val rationale: String
)

data class BatchPhotoItem(
    val id: String,
    val source: PhotoSource,
    val originalWidth: Int = 0,
    val originalHeight: Int = 0,
    val processedFilePath: String? = null,
    val processedWidth: Int = 0,
    val processedHeight: Int = 0,
    val processedSizeBytes: Long = 0L,
    val status: PhotoProcessStatus = PhotoProcessStatus.QUEUED,
    val statusNote: String? = null,
    val isAiGenerated: Boolean = false,
    val aiProductCopy: AiProductCopy? = null
)

data class BatchHistoryEntry(
    val id: String,
    val timestampMillis: Long,
    val operationLabel: String,
    val backdropLabel: String,
    val aspectLabel: String,
    val itemCount: Int,
    val outputPaths: List<String>,
    val usedGeminiAi: Boolean
)
