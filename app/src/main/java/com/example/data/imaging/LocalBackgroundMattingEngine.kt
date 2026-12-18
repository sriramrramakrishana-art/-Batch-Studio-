package com.example.data.imaging

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Pure-Kotlin, zero-network on-device foreground matting engine using
 * Minimum-Barrier Geodesic Distance (MBD) from border background seeds
 * combined with Sobel-like edge barriers and soft alpha feathering.
 */
object LocalBackgroundMattingEngine {

    private const val WORK_MAX_DIM = 240

    fun extractForegroundCutout(source: Bitmap): Bitmap {
        val srcW = source.width
        val srcH = source.height
        if (srcW <= 2 || srcH <= 2) return source.copy(Bitmap.Config.ARGB_8888, false)

        // 1. Downscale to compact working grid for fast geodesic barrier computation
        val scale = min(1f, WORK_MAX_DIM.toFloat() / max(srcW, srcH))
        val workW = (srcW * scale).roundToInt().coerceAtLeast(32)
        val workH = (srcH * scale).roundToInt().coerceAtLeast(32)
        val workBmp = Bitmap.createScaledBitmap(source, workW, workH, true)

        val n = workW * workH
        val pixels = IntArray(n)
        workBmp.getPixels(pixels, 0, workW, 0, 0, workW, workH)
        if (workBmp !== source) workBmp.recycle()

        val rArr = FloatArray(n)
        val gArr = FloatArray(n)
        val bArr = FloatArray(n)
        val luma = FloatArray(n)
        for (i in 0 until n) {
            val c = pixels[i]
            val r = Color.red(c).toFloat()
            val g = Color.green(c).toFloat()
            val b = Color.blue(c).toFloat()
            rArr[i] = r
            gArr[i] = g
            bArr[i] = b
            luma[i] = 0.299f * r + 0.587f * g + 0.114f * b
        }

        // 2. Compute local edge magnitude to reinforce object boundaries
        val edge = FloatArray(n)
        for (y in 1 until workH - 1) {
            val row = y * workW
            for (x in 1 until workW - 1) {
                val idx = row + x
                val gx = abs(rArr[idx + 1] - rArr[idx - 1]) +
                    abs(gArr[idx + 1] - gArr[idx - 1]) +
                    abs(bArr[idx + 1] - bArr[idx - 1])
                val gy = abs(rArr[idx + workW] - rArr[idx - workW]) +
                    abs(gArr[idx + workW] - gArr[idx - workW]) +
                    abs(bArr[idx + workW] - bArr[idx - workW])
                edge[idx] = (gx + gy) / 6f
            }
        }

        // 3. Estimate border background color mean & variance across top/left/right/bottom margins
        var sumR = 0f
        var sumG = 0f
        var sumB = 0f
        var borderCount = 0
        for (y in 0 until workH) {
            for (x in 0 until workW) {
                if (x < 3 || x >= workW - 3 || y < 3 || y >= workH - 3) {
                    val idx = y * workW + x
                    sumR += rArr[idx]
                    sumG += gArr[idx]
                    sumB += bArr[idx]
                    borderCount++
                }
            }
        }
        val bgR = sumR / borderCount.coerceAtLeast(1)
        val bgG = sumG / borderCount.coerceAtLeast(1)
        val bgB = sumB / borderCount.coerceAtLeast(1)

        // 4. Minimum-Barrier Distance (MBD) raster passes from image border
        val minR = FloatArray(n)
        val maxR = FloatArray(n)
        val minG = FloatArray(n)
        val maxG = FloatArray(n)
        val minB = FloatArray(n)
        val maxB = FloatArray(n)
        val dist = FloatArray(n)

        val large = 1e6f
        for (y in 0 until workH) {
            for (x in 0 until workW) {
                val idx = y * workW + x
                val isBorder = (x == 0 || y == 0 || x == workW - 1 || y == workH - 1)
                if (isBorder) {
                    minR[idx] = rArr[idx]
                    maxR[idx] = rArr[idx]
                    minG[idx] = gArr[idx]
                    maxG[idx] = gArr[idx]
                    minB[idx] = bArr[idx]
                    maxB[idx] = bArr[idx]
                    dist[idx] = 0f
                } else {
                    minR[idx] = rArr[idx]
                    maxR[idx] = rArr[idx]
                    minG[idx] = gArr[idx]
                    maxG[idx] = gArr[idx]
                    minB[idx] = bArr[idx]
                    maxB[idx] = bArr[idx]
                    dist[idx] = large
                }
            }
        }

        // 3 alternating forward/backward raster sweeps converge quickly for MBD
        repeat(3) { pass ->
            val forward = (pass % 2 == 0)
            val yRange = if (forward) (1 until workH - 1) else (workH - 2 downTo 1)
            val xRange = if (forward) (1 until workW - 1) else (workW - 2 downTo 1)

            for (y in yRange) {
                for (x in xRange) {
                    val idx = y * workW + x
                    val neighbors = if (forward) {
                        intArrayOf(idx - 1, idx - workW, idx - workW - 1, idx - workW + 1)
                    } else {
                        intArrayOf(idx + 1, idx + workW, idx + workW + 1, idx + workW - 1)
                    }

                    for (nb in neighbors) {
                        val nMinR = min(minR[nb], rArr[idx])
                        val nMaxR = max(maxR[nb], rArr[idx])
                        val nMinG = min(minG[nb], gArr[idx])
                        val nMaxG = max(maxG[nb], gArr[idx])
                        val nMinB = min(minB[nb], bArr[idx])
                        val nMaxB = max(maxB[nb], bArr[idx])

                        val barrier = (nMaxR - nMinR) + (nMaxG - nMinG) + (nMaxB - nMinB) +
                            edge[idx] * 0.45f
                        if (barrier < dist[idx]) {
                            dist[idx] = barrier
                            minR[idx] = nMinR
                            maxR[idx] = nMaxR
                            minG[idx] = nMinG
                            maxG[idx] = nMaxG
                            minB[idx] = nMinB
                            maxB[idx] = nMaxB
                        }
                    }
                }
            }
        }

        // 5. Combine MBD saliency + border color difference + subtle center prior
        val score = FloatArray(n)
        var maxScore = 1f
        val cx = workW * 0.5f
        val cy = workH * 0.5f
        val maxRad = sqrt(cx * cx + cy * cy).coerceAtLeast(1f)

        for (y in 0 until workH) {
            for (x in 0 until workW) {
                val idx = y * workW + x
                val colorDiff = abs(rArr[idx] - bgR) + abs(gArr[idx] - bgG) + abs(bArr[idx] - bgB)
                val dx = (x - cx)
                val dy = (y - cy)
                val normRad = sqrt(dx * dx + dy * dy) / maxRad
                val centerWeight = (1.18f - 0.36f * normRad).coerceIn(0.75f, 1.18f)

                val combined = (dist[idx] * 0.72f + colorDiff * 0.28f) * centerWeight
                score[idx] = combined
                if (combined > maxScore && combined < large * 0.5f) {
                    maxScore = combined
                }
            }
        }

        // Adaptive threshold based on mean interior saliency
        var sumInterior = 0.0
        var countInterior = 0
        for (y in workH / 6 until (workH * 5) / 6) {
            for (x in workW / 6 until (workW * 5) / 6) {
                sumInterior += score[y * workW + x]
                countInterior++
            }
        }
        val meanInterior = (sumInterior / countInterior.coerceAtLeast(1)).toFloat()
        val lowThresh = (meanInterior * 0.42f).coerceIn(32f, maxScore * 0.35f)
        val highThresh = (meanInterior * 0.78f).coerceAtLeast(lowThresh + 24f)

        val alphaLow = FloatArray(n)
        for (i in 0 until n) {
            val t = ((score[i] - lowThresh) / (highThresh - lowThresh)).coerceIn(0f, 1f)
            // Smoothstep feathering
            alphaLow[i] = t * t * (3f - 2f * t)
        }

        // 6. Soft 3x3 box smoothing on low-res matte to eliminate jagged pixelation
        val smoothAlpha = FloatArray(n)
        for (y in 0 until workH) {
            for (x in 0 until workW) {
                var acc = 0f
                var cnt = 0
                for (ky in -1..1) {
                    val ny = (y + ky).coerceIn(0, workH - 1)
                    for (kx in -1..1) {
                        val nx = (x + kx).coerceIn(0, workW - 1)
                        acc += alphaLow[ny * workW + nx]
                        cnt++
                    }
                }
                smoothAlpha[y * workW + x] = acc / cnt
            }
        }

        // 7. Upsample alpha matte bilinearly onto full-resolution ARGB_8888 output
        val outPixels = IntArray(srcW * srcH)
        source.getPixels(outPixels, 0, srcW, 0, 0, srcW, srcH)

        val xScale = (workW - 1).toFloat() / max(1, srcW - 1)
        val yScale = (workH - 1).toFloat() / max(1, srcH - 1)

        for (y in 0 until srcH) {
            val fy = y * yScale
            val y0 = fy.toInt().coerceIn(0, workH - 2)
            val y1 = (y0 + 1).coerceAtMost(workH - 1)
            val wy = fy - y0
            val rowOffset = y * srcW

            for (x in 0 until srcW) {
                val fx = x * xScale
                val x0 = fx.toInt().coerceIn(0, workW - 2)
                val x1 = (x0 + 1).coerceAtMost(workW - 1)
                val wx = fx - x0

                val a00 = smoothAlpha[y0 * workW + x0]
                val a10 = smoothAlpha[y0 * workW + x1]
                val a01 = smoothAlpha[y1 * workW + x0]
                val a11 = smoothAlpha[y1 * workW + x1]

                val aTop = a00 + (a10 - a00) * wx
                val aBot = a01 + (a11 - a01) * wx
                val alphaNorm = (aTop + (aBot - aTop) * wy).coerceIn(0f, 1f)
                val alphaByte = (alphaNorm * 255f).roundToInt().coerceIn(0, 255)

                val idx = rowOffset + x
                val px = outPixels[idx]
                outPixels[idx] = (alphaByte shl 24) or (px and 0x00FFFFFF)
            }
        }

        val cutout = Bitmap.createBitmap(srcW, srcH, Bitmap.Config.ARGB_8888)
        cutout.setPixels(outPixels, 0, srcW, 0, 0, srcW, srcH)
        return cutout
    }
}
