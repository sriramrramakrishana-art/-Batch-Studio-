package com.example.data.imaging

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import com.example.model.BackdropPreset
import com.example.model.ExportAspectRatio
import com.example.model.ExportFormat
import com.example.model.PhotoSource
import com.example.model.StudioOperation
import com.example.model.ToneAdjustments
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object StudioBitmapProcessor {

    fun decodeSourceBitmap(
        context: Context,
        source: PhotoSource,
        maxDimension: Int = 1440
    ): Bitmap {
        val raw = when (source) {
            is PhotoSource.SampleDrawableSource -> {
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeResource(context.resources, source.drawableResId, options)
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = calculateInSampleSize(options.outWidth, options.outHeight, maxDimension)
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                BitmapFactory.decodeResource(context.resources, source.drawableResId, decodeOpts)
                    ?: error("Could not decode sample image ${source.displayName}")
            }

            is PhotoSource.UriSource -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val imgSource = ImageDecoder.createSource(context.contentResolver, source.uri)
                    ImageDecoder.decodeBitmap(imgSource) { decoder, info, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        val w = info.size.width
                        val h = info.size.height
                        val scale = min(1f, maxDimension.toFloat() / max(1, max(w, h)))
                        if (scale < 1f) {
                            decoder.setTargetSize(
                                (w * scale).roundToInt().coerceAtLeast(1),
                                (h * scale).roundToInt().coerceAtLeast(1)
                            )
                        }
                    }
                } else {
                    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(source.uri)?.use {
                        BitmapFactory.decodeStream(it, null, boundsOpts)
                    }
                    val decodeOpts = BitmapFactory.Options().apply {
                        inSampleSize = calculateInSampleSize(
                            boundsOpts.outWidth,
                            boundsOpts.outHeight,
                            maxDimension
                        )
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    context.contentResolver.openInputStream(source.uri)?.use {
                        BitmapFactory.decodeStream(it, null, decodeOpts)
                    } ?: error("Could not open selected image ${source.displayName}")
                }
            }
        }
        return raw.copy(Bitmap.Config.ARGB_8888, false)
    }

    fun renderStudioFrame(
        sourceBitmap: Bitmap,
        operation: StudioOperation,
        backdrop: BackdropPreset,
        aspectRatio: ExportAspectRatio,
        adjustments: ToneAdjustments
    ): Bitmap {
        val (outW, outH) = resolveOutputDimensions(
            sourceWidth = sourceBitmap.width,
            sourceHeight = sourceBitmap.height,
            aspectRatio = aspectRatio
        )

        val usesCutout = operation == StudioOperation.LOCAL_CUTOUT
        val subjectBitmap = when {
            usesCutout -> LocalBackgroundMattingEngine.extractForegroundCutout(sourceBitmap)
            else -> sourceBitmap
        }

        val output = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        // 1. Paint backdrop (transparent ARGB_8888 or solid/gradient studio backdrop)
        val keepTransparentBg = backdrop.isTransparent &&
            (operation == StudioOperation.LOCAL_CUTOUT || operation == StudioOperation.RESIZE_FRAME)

        if (!keepTransparentBg) {
            drawStudioBackdrop(canvas, outW.toFloat(), outH.toFloat(), backdrop, operation)
        }

        // 2. Compute placement rect with studio margin
        val marginFraction = (adjustments.marginPercent / 100f).coerceIn(0f, 0.28f)

        val availW = outW * (1f - marginFraction * 2f)
        val availH = outH * (1f - marginFraction * 2f)

        val srcW = subjectBitmap.width.toFloat().coerceAtLeast(1f)
        val srcH = subjectBitmap.height.toFloat().coerceAtLeast(1f)

        val scale = if (marginFraction <= 0.005f) {
            max(outW / srcW, outH / srcH)
        } else {
            min(availW / srcW, availH / srcH)
        }

        val drawnW = srcW * scale
        val drawnH = srcH * scale
        val left = (outW - drawnW) / 2f
        val top = (outH - drawnH) / 2f
        val targetRect = RectF(left, top, left + drawnW, top + drawnH)

        // 3. Apply ColorMatrix polish (brightness, contrast, saturation)
        val effectiveContrast = adjustments.contrast
        val effectiveSaturation = adjustments.saturation

        val colorPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(
                buildToneMatrix(
                    brightness = adjustments.brightness,
                    contrast = effectiveContrast,
                    saturation = effectiveSaturation
                )
            )
        }

        if (usesCutout) {
            // Draw realistic studio drop shadow from the extracted foreground alpha silhouette
            if (!keepTransparentBg) {
                val alphaMask = subjectBitmap.extractAlpha()
                val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    color = Color.argb(95, 0, 0, 0)
                    maskFilter = BlurMaskFilter(
                        max(outW, outH) * 0.018f,
                        BlurMaskFilter.Blur.NORMAL
                    )
                }
                val shadowOffsetY = max(outW, outH) * 0.018f
                val shadowRect = RectF(
                    targetRect.left,
                    targetRect.top + shadowOffsetY,
                    targetRect.right,
                    targetRect.bottom + shadowOffsetY
                )
                canvas.drawBitmap(alphaMask, null, shadowRect, shadowPaint)
                alphaMask.recycle()
            }
            canvas.drawBitmap(subjectBitmap, null, targetRect, colorPaint)
        } else if (marginFraction > 0.01f) {
            if (!keepTransparentBg) {
                val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(56, 0, 0, 0)
                    setShadowLayer(
                        max(outW, outH) * 0.025f,
                        0f,
                        max(outW, outH) * 0.014f,
                        Color.argb(90, 0, 0, 0)
                    )
                }
                val radius = min(drawnW, drawnH) * 0.045f
                canvas.drawRoundRect(targetRect, radius, radius, shadowPaint)
            }

            val cornerRadius = min(drawnW, drawnH) * 0.045f
            val clipPath = Path().apply {
                addRoundRect(targetRect, cornerRadius, cornerRadius, Path.Direction.CW)
            }
            canvas.save()
            canvas.clipPath(clipPath)
            canvas.drawBitmap(subjectBitmap, null, targetRect, colorPaint)
            canvas.restore()

            if (!keepTransparentBg) {
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(1.5f, outW * 0.002f)
                    color = Color.argb(40, 255, 255, 255)
                }
                canvas.drawRoundRect(targetRect, cornerRadius, cornerRadius, borderPaint)
            }
        } else {
            canvas.drawBitmap(subjectBitmap, null, targetRect, colorPaint)
        }

        if (subjectBitmap !== sourceBitmap) {
            subjectBitmap.recycle()
        }

        return output
    }

    private fun applySubtleSharpen(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        if (w < 8 || h < 8) return source
        val src = IntArray(w * h)
        val dst = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)
        System.arraycopy(src, 0, dst, 0, src.size)

        // Fast 4-neighbor unsharp boost (amount = 0.35)
        val amount = 0.35f
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                val c = src[idx]
                val l = src[idx - 1]
                val r = src[idx + 1]
                val u = src[idx - w]
                val d = src[idx + w]

                val cR = (c shr 16) and 0xFF
                val cG = (c shr 8) and 0xFF
                val cB = c and 0xFF

                val avgR = (((l shr 16) and 0xFF) + ((r shr 16) and 0xFF) + ((u shr 16) and 0xFF) + ((d shr 16) and 0xFF)) * 0.25f
                val avgG = (((l shr 8) and 0xFF) + ((r shr 8) and 0xFF) + ((u shr 8) and 0xFF) + ((d shr 8) and 0xFF)) * 0.25f
                val avgB = ((l and 0xFF) + (r and 0xFF) + (u and 0xFF) + (d and 0xFF)) * 0.25f

                val outR = (cR + (cR - avgR) * amount).roundToInt().coerceIn(0, 255)
                val outG = (cG + (cG - avgG) * amount).roundToInt().coerceIn(0, 255)
                val outB = (cB + (cB - avgB) * amount).roundToInt().coerceIn(0, 255)
                dst[idx] = (c and -0x1000000) or (outR shl 16) or (outG shl 8) or outB
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(dst, 0, w, 0, 0, w, h)
        return out
    }

    fun saveBitmapToFile(
        context: Context,
        bitmap: Bitmap,
        batchId: String,
        filename: String,
        format: ExportFormat,
        jpegQuality: Int
    ): File {
        val dir = File(context.filesDir, "studio_outputs/$batchId").apply { mkdirs() }
        val file = File(dir, "$filename.${format.extension}")
        FileOutputStream(file).use { stream ->
            val compressFormat = when (format) {
                ExportFormat.PNG -> Bitmap.CompressFormat.PNG
                ExportFormat.JPEG -> Bitmap.CompressFormat.JPEG
            }
            bitmap.compress(compressFormat, jpegQuality.coerceIn(50, 100), stream)
        }
        return file
    }

    private fun drawStudioBackdrop(
        canvas: Canvas,
        width: Float,
        height: Float,
        backdrop: BackdropPreset,
        operation: StudioOperation
    ) {
        val c1 = backdrop.primaryColorHex.toInt()
        val c2 = backdrop.secondaryColorHex.toInt()

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                width,
                height,
                c1,
                c2,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width, height, bgPaint)

        if (operation == StudioOperation.AI_SCENE || backdrop == BackdropPreset.OBSIDIAN || backdrop.isAiScene) {
            val spotlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    width * 0.5f,
                    height * 0.35f,
                    max(width, height) * 0.72f,
                    intArrayOf(
                        Color.argb(60, 255, 255, 255),
                        Color.argb(0, 255, 255, 255)
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width, height, spotlightPaint)
        }
    }

    private fun resolveOutputDimensions(
        sourceWidth: Int,
        sourceHeight: Int,
        aspectRatio: ExportAspectRatio
    ): Pair<Int, Int> {
        val wr = aspectRatio.widthRatio
        val hr = aspectRatio.heightRatio
        if (wr == null || hr == null) {
            val scale = min(
                1f,
                aspectRatio.targetLongEdge.toFloat() / max(1, max(sourceWidth, sourceHeight))
            )
            return Pair(
                (sourceWidth * scale).roundToInt().coerceAtLeast(128),
                (sourceHeight * scale).roundToInt().coerceAtLeast(128)
            )
        }
        val longEdge = aspectRatio.targetLongEdge
        return if (wr >= hr) {
            val h = (longEdge.toFloat() * hr / wr).roundToInt()
            Pair(longEdge, h)
        } else {
            val w = (longEdge.toFloat() * wr / hr).roundToInt()
            Pair(w, longEdge)
        }
    }

    private fun buildToneMatrix(
        brightness: Float,
        contrast: Float,
        saturation: Float
    ): ColorMatrix {
        val result = ColorMatrix()
        val satMatrix = ColorMatrix().apply { setSaturation(saturation) }
        result.postConcat(satMatrix)

        val translate = (-0.5f * contrast + 0.5f + brightness) * 255f
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        result.postConcat(contrastMatrix)
        return result
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        while ((width / inSampleSize) > maxDim * 2 || (height / inSampleSize) > maxDim * 2) {
            inSampleSize *= 2
        }
        return inSampleSize
    }
}
