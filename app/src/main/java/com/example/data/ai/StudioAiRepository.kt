package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.imaging.LocalBackgroundMattingEngine
import com.example.data.imaging.StudioBitmapProcessor
import com.example.model.AiProductCopy
import com.example.model.AiSmartPresetRecommendation
import com.example.model.BackdropPreset
import com.example.model.ExportAspectRatio
import com.example.model.StudioOperation
import com.example.model.ToneAdjustments
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val TAG = "StudioAiRepo"
private const val IMAGE_GEN_TIMEOUT_MS = 60_000L
private const val PRIMARY_VISION_TIMEOUT_MS = 25_000L
private const val FALLBACK_VISION_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class StudioProcessResult(
    val outputBitmap: Bitmap,
    val isAiGenerated: Boolean,
    val processingSummary: String
)

interface StudioAiRepository {
    val isAiConnected: Boolean

    suspend fun processPhoto(
        sourceBitmap: Bitmap,
        operation: StudioOperation,
        backdrop: BackdropPreset,
        customPrompt: String,
        aspectRatio: ExportAspectRatio,
        adjustments: ToneAdjustments
    ): StudioProcessResult

    suspend fun recommendStudioPreset(sourceBitmap: Bitmap): AiSmartPresetRecommendation

    suspend fun generateProductCopy(
        sourceBitmap: Bitmap,
        itemName: String
    ): AiProductCopy
}

class FirebaseStudioAiRepository : StudioAiRepository {

    override val isAiConnected: Boolean = true

    // Image generation & editing model ("Nano Banana 2.1")
    private val imageEditModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    // Structured JSON schemas
    private val presetSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "operation" to Schema.enumeration(
                    values = listOf("AI_REMOVE_BG", "AI_SCENE", "AI_RETOUCH", "AI_EXPAND"),
                    description = "Best studio operation for this photo"
                ),
                "backdrop" to Schema.enumeration(
                    values = listOf(
                        "PURE_WHITE",
                        "WARM_CREAM",
                        "OBSIDIAN",
                        "SAGE_MIST",
                        "CORAL_GLOW",
                        "MARBLE_SCENE",
                        "OAK_SCENE"
                    ),
                    description = "Best studio backdrop preset matching the product colors"
                ),
                "aspect" to Schema.enumeration(
                    values = listOf("SQUARE_1_1", "PORTRAIT_3_4", "STORY_9_16", "LANDSCAPE_16_9"),
                    description = "Best aspect ratio for this product"
                ),
                "customPrompt" to Schema.string(
                    description = "Concise 8-14 word studio scene art direction prompt"
                ),
                "rationale" to Schema.string(
                    description = "Short 1-sentence reason for this studio setup"
                )
            )
        )
    }

    private val copySchema by lazy {
        Schema.obj(
            properties = mapOf(
                "title" to Schema.string(description = "Crisp e-commerce product title (max 70 chars)"),
                "description" to Schema.string(description = "2-sentence conversion-focused product description"),
                "tags" to Schema.array(
                    items = Schema.string(),
                    description = "5 concise SEO search keywords"
                ),
                "lightingTip" to Schema.string(description = "1-sentence studio styling/lighting note")
            )
        )
    }

    private fun createVisionModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = 4096
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private val primaryPresetModel by lazy {
        createVisionModel("gemini-4-hydrogen", ThinkingLevel.LOW, presetSchema)
    }
    private val fallbackPresetModel by lazy {
        createVisionModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, presetSchema)
    }

    private val primaryCopyModel by lazy {
        createVisionModel("gemini-4-hydrogen", ThinkingLevel.LOW, copySchema)
    }
    private val fallbackCopyModel by lazy {
        createVisionModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, copySchema)
    }

    override suspend fun processPhoto(
        sourceBitmap: Bitmap,
        operation: StudioOperation,
        backdrop: BackdropPreset,
        customPrompt: String,
        aspectRatio: ExportAspectRatio,
        adjustments: ToneAdjustments
    ): StudioProcessResult = withContext(Dispatchers.Default) {
        if (!operation.usesAiPipeline) {
            val localBmp = StudioBitmapProcessor.renderStudioFrame(
                sourceBitmap = sourceBitmap,
                operation = operation,
                backdrop = backdrop,
                aspectRatio = aspectRatio,
                adjustments = adjustments
            )
            return@withContext StudioProcessResult(
                outputBitmap = localBmp,
                isAiGenerated = false,
                processingSummary = "Processed on-device: ${operation.label} • ${backdrop.label} (${aspectRatio.label})"
            )
        }

        // Prepare compact payload (< 1024px long edge, well under 20MB limit)
        val aiInputBitmap = downscaleForInference(sourceBitmap, maxDim = 1024)
        val instruction = buildGeminiEditPrompt(
            operation = operation,
            backdrop = backdrop,
            customPrompt = customPrompt,
            aspectRatio = aspectRatio
        )

        val editedBitmap = withTimeout(IMAGE_GEN_TIMEOUT_MS) {
            val response = imageEditModel.generateContent(
                content {
                    image(aiInputBitmap)
                    text(instruction)
                }
            )
            val imagePart = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
            imagePart?.image ?: error("Gemini image model returned no image output.")
        }

        if (aiInputBitmap !== sourceBitmap) {
            aiInputBitmap.recycle()
        }

        // If user chose AI Remove BG + Transparent PNG, extract clean alpha from Gemini's pure white studio isolation
        val finalBitmap = if (operation == StudioOperation.AI_REMOVE_BG && backdrop.isTransparent) {
            val matted = LocalBackgroundMattingEngine.extractForegroundCutout(editedBitmap)
            val framed = StudioBitmapProcessor.renderStudioFrame(
                sourceBitmap = matted,
                operation = StudioOperation.RESIZE_FRAME,
                backdrop = BackdropPreset.TRANSPARENT,
                aspectRatio = aspectRatio,
                adjustments = adjustments
            )
            if (matted !== editedBitmap) matted.recycle()
            framed
        } else {
            StudioBitmapProcessor.renderStudioFrame(
                sourceBitmap = editedBitmap,
                operation = StudioOperation.RESIZE_FRAME,
                backdrop = backdrop,
                aspectRatio = aspectRatio,
                adjustments = adjustments.copy(marginPercent = 0f)
            )
        }

        if (editedBitmap !== finalBitmap) {
            editedBitmap.recycle()
        }

        StudioProcessResult(
            outputBitmap = finalBitmap,
            isAiGenerated = true,
            processingSummary = "Gemini AI (${operation.label}) • ${backdrop.label} • ${aspectRatio.label}"
        )
    }

    override suspend fun recommendStudioPreset(sourceBitmap: Bitmap): AiSmartPresetRecommendation {
        val compact = downscaleForInference(sourceBitmap, maxDim = 768)
        return try {
            val prompt = content {
                image(compact)
                text(
                    "Analyze this product or photo subject and recommend the ideal e-commerce studio preset, " +
                        "background, aspect ratio, and a short creative scene direction prompt."
                )
            }
            val jsonStr = runVisionWithFallback(primaryPresetModel, fallbackPresetModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (jsonStr.isBlank()) error("Model returned an empty preset recommendation.")
            val obj = JSONObject(jsonStr)
            val op = StudioOperation.entries.find { it.name == obj.optString("operation") }
                ?: StudioOperation.AI_SCENE
            val bg = BackdropPreset.entries.find { it.name == obj.optString("backdrop") }
                ?: BackdropPreset.MARBLE_SCENE
            val aspect = ExportAspectRatio.entries.find { it.name == obj.optString("aspect") }
                ?: ExportAspectRatio.SQUARE_1_1

            AiSmartPresetRecommendation(
                recommendedOperation = op,
                recommendedBackdrop = bg,
                recommendedAspect = aspect,
                customPrompt = obj.optString("customPrompt", "Minimalist studio pedestal with soft directional daylight"),
                rationale = obj.optString("rationale", "Balanced studio framing for crisp product presentation.")
            )
        } finally {
            if (compact !== sourceBitmap) compact.recycle()
        }
    }

    override suspend fun generateProductCopy(
        sourceBitmap: Bitmap,
        itemName: String
    ): AiProductCopy {
        val compact = downscaleForInference(sourceBitmap, maxDim = 768)
        return try {
            val prompt = content {
                image(compact)
                text(
                    "Write clean, accurate e-commerce catalog metadata for this photo ($itemName): " +
                        "a concise product title, 2-sentence description, 5 SEO tags, and 1 short lighting/styling tip."
                )
            }
            val jsonStr = runVisionWithFallback(primaryCopyModel, fallbackCopyModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (jsonStr.isBlank()) error("Model returned empty product copy.")
            val obj = JSONObject(jsonStr)
            val tagsArr = obj.optJSONArray("tags")
            val tags = if (tagsArr != null) {
                (0 until tagsArr.length()).mapNotNull { idx ->
                    tagsArr.optString(idx).takeIf { it.isNotBlank() }
                }
            } else {
                emptyList()
            }
            AiProductCopy(
                title = obj.optString("title", itemName),
                description = obj.optString("description", ""),
                tags = tags,
                lightingTip = obj.optString("lightingTip", "")
            )
        } finally {
            if (compact !== sourceBitmap) compact.recycle()
        }
    }

    private suspend fun <T> runVisionWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_VISION_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary vision model timed out; failing over to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary vision model hit transient failure; failing over to flash-lite", e)
        }
        return withTimeout(FALLBACK_VISION_TIMEOUT_MS) { block(fallback) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private fun buildGeminiEditPrompt(
        operation: StudioOperation,
        backdrop: BackdropPreset,
        customPrompt: String,
        aspectRatio: ExportAspectRatio
    ): String {
        val aspectText = if (aspectRatio == ExportAspectRatio.ORIGINAL) {
            "Keep the original aspect framing."
        } else {
            "Compose cleanly for a ${aspectRatio.label} frame."
        }
        val backdropDesc = when (backdrop) {
            BackdropPreset.TRANSPARENT -> "a completely flat, uniform pure #FFFFFF white seamless studio background with zero props and crisp subject separation"
            BackdropPreset.PURE_WHITE -> "a seamless pure white commercial photography infinity backdrop with a soft natural contact shadow beneath the subject"
            BackdropPreset.WARM_CREAM -> "a warm matte cream editorial studio backdrop with gentle diffused side light and natural contact shadow"
            BackdropPreset.OBSIDIAN -> "a sleek dark obsidian charcoal studio surface with dramatic rim lighting and subtle surface reflection"
            BackdropPreset.SAGE_MIST -> "a soft sage pastel matte studio backdrop with airy commercial daylight"
            BackdropPreset.CORAL_GLOW -> "a soft warm peach-coral studio backdrop with clean editorial lighting"
            BackdropPreset.MARBLE_SCENE -> "a luxury light-veined marble pedestal inside a bright minimalist photography studio with soft shadows"
            BackdropPreset.OAK_SCENE -> "a warm natural oak tabletop surface with soft golden-hour window light and shallow depth of field"
        }

        return when (operation) {
            StudioOperation.AI_REMOVE_BG ->
                "Isolate the main subject cleanly and accurately, removing all background clutter completely. " +
                    "Preserve fine edges, textures, logos, and proportions of the subject without altering it, " +
                    "and place it centered on $backdropDesc. $aspectText"

            StudioOperation.AI_SCENE -> {
                val scene = customPrompt.trim().ifEmpty { backdropDesc }
                "Keep the exact main product/subject intact with all original details, labels, and shape preserved. " +
                    "Remove its current surroundings and stage it naturally on $scene, matching shadows, reflections, and perspective. $aspectText"
            }

            StudioOperation.AI_RETOUCH ->
                "Professionally retouch and relight this product photograph in studio quality: balance exposure, " +
                    "remove harsh reflections and dust, sharpen micro-textures and edges, and enhance contrast naturally while keeping the subject faithful. $aspectText"

            StudioOperation.AI_EXPAND ->
                "Outpaint and seamlessly expand the surrounding scene around the main subject so it fits comfortably inside a ${aspectRatio.label} frame " +
                    "without cropping or distorting the subject, maintaining consistent lighting and texture. $aspectText"

            else -> "Cleanly frame the subject for commercial photography."
        }
    }

    private fun downscaleForInference(source: Bitmap, maxDim: Int): Bitmap {
        val w = source.width
        val h = source.height
        val longest = max(w, h)
        if (longest <= maxDim) return source
        val scale = maxDim.toFloat() / longest.toFloat()
        return Bitmap.createScaledBitmap(
            source,
            (w * scale).roundToInt().coerceAtLeast(1),
            (h * scale).roundToInt().coerceAtLeast(1),
            true
        )
    }
}
