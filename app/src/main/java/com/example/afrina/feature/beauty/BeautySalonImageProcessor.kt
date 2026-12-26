package com.example.afrina.feature.beauty

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object BeautySalonImageProcessor {

    private const val EXPORT_DIR_NAME = "beauty_exports"
    const val INSTAGRAM_PACKAGE = "com.instagram.android"
    const val TELEGRAM_PACKAGE = "org.telegram.messenger"

    fun loadScaledBitmap(context: Context, uri: Uri, maxDim: Int = 960): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            var sample = 1
            while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
        }.getOrNull()
    }

    /**
     * Generates a tasteful studio mannequin/portrait placeholder bitmap when no client photo is selected yet.
     */
    fun createPlaceholderClientBitmap(width: Int = 720, height: Int = 900, isClinical: Boolean = false): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bg = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, height.toFloat(),
                if (isClinical) Color.rgb(236, 232, 226) else Color.rgb(242, 233, 222),
                if (isClinical) Color.rgb(206, 200, 192) else Color.rgb(212, 192, 174),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bg)

        val w = width.toFloat()
        val h = height.toFloat()
        // Styled clothed silhouette (strictly non-explicit)
        val hairPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isClinical) Color.rgb(88, 76, 68) else Color.rgb(72, 48, 36)
        }
        canvas.drawOval(RectF(w * 0.30f, h * 0.14f, w * 0.70f, h * 0.45f), hairPaint)

        val skinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(232, 198, 174) }
        canvas.drawOval(RectF(w * 0.36f, h * 0.18f, w * 0.64f, h * 0.39f), skinPaint)
        // Neck
        canvas.drawRect(w * 0.455f, h * 0.37f, w * 0.545f, h * 0.44f, skinPaint)

        // Clothed top/blazer silhouette
        val attirePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isClinical) Color.rgb(92, 106, 98) else Color.rgb(166, 94, 67)
        }
        val torso = Path().apply {
            moveTo(w * 0.25f, h * 0.46f)
            quadTo(w * 0.50f, h * 0.41f, w * 0.75f, h * 0.46f)
            lineTo(w * 0.80f, h * 0.96f)
            lineTo(w * 0.20f, h * 0.96f)
            close()
        }
        canvas.drawPath(torso, attirePaint)

        // Subtle label at bottom
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(215, 255, 250, 244)
            textSize = w * 0.042f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(
            if (isClinical) "نمای راهنمای مشاوره‌ای روی لباس" else "نمونه پرتره — عکس مشتری را انتخاب کنید",
            w * 0.5f,
            h * 0.90f,
            label,
        )
        return bmp
    }

    /**
     * Applies real elliptical face privacy anonymization (BLUR or PIXELATE_MOSAIC) to a bitmap copy.
     */
    fun applyPrivacyMask(source: Bitmap, rawConfig: PrivacyMaskConfig): Bitmap {
        val result = source.copy(Bitmap.Config.ARGB_8888, true)
        if (rawConfig.mode == PrivacyMaskMode.NONE) return result

        val cfg = rawConfig.clamped()
        val w = result.width
        val h = result.height
        val cx = w * cfg.centerXRatio
        val cy = h * cfg.centerYRatio
        val rx = min(w, h) * cfg.radiusRatio
        val ry = rx * 1.24f

        val processedOverlay = when (cfg.mode) {
            PrivacyMaskMode.BLUR -> buildBlurredCopy(result, cfg.intensity)
            PrivacyMaskMode.PIXELATE_MOSAIC -> buildPixelatedCopy(result, cfg.intensity)
            PrivacyMaskMode.NONE -> return result
        }

        val canvas = Canvas(result)
        val clipPath = Path().apply {
            addOval(RectF(cx - rx, cy - ry, cx + rx, cy + ry), Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clipPath)
        canvas.drawBitmap(processedOverlay, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        canvas.restore()

        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(145, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = max(2f, min(w, h) * 0.004f)
            pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
        }
        canvas.drawOval(RectF(cx - rx, cy - ry, cx + rx, cy + ry), ring)
        return result
    }

    private fun buildBlurredCopy(source: Bitmap, intensity: Float): Bitmap {
        val scaleFactor = (0.04f + (1f - intensity) * 0.14f).coerceIn(0.03f, 0.22f)
        val smallW = (source.width * scaleFactor).roundToInt().coerceAtLeast(10)
        val smallH = (source.height * scaleFactor).roundToInt().coerceAtLeast(10)
        val down = Bitmap.createScaledBitmap(source, smallW, smallH, true)
        return Bitmap.createScaledBitmap(down, source.width, source.height, true)
    }

    private fun buildPixelatedCopy(source: Bitmap, intensity: Float): Bitmap {
        val blockScale = (0.025f + (1f - intensity) * 0.06f).coerceIn(0.02f, 0.10f)
        val smallW = (source.width * blockScale).roundToInt().coerceAtLeast(8)
        val smallH = (source.height * blockScale).roundToInt().coerceAtLeast(8)
        val down = Bitmap.createScaledBitmap(source, smallW, smallH, false)
        // Nearest-neighbor upscale produces crisp mosaic pixel blocks
        return Bitmap.createScaledBitmap(down, source.width, source.height, false)
    }

    /**
     * Applies soft virtual hairstyle / makeup / studio glow overlay on top of client photo.
     */
    fun applyVirtualStyleOverlay(source: Bitmap, style: VirtualStyleOverlay): Bitmap {
        if (style == VirtualStyleOverlay.NONE) return source.copy(Bitmap.Config.ARGB_8888, true)
        val result = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(result)
        val w = result.width.toFloat()
        val h = result.height.toFloat()

        when (style) {
            VirtualStyleOverlay.GOLDEN_BALAYAGE,
            VirtualStyleOverlay.CHESTNUT_GLOSS,
            -> {
                val hairBand = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, h * 0.06f, 0f, h * 0.46f,
                        style.tintColorInt,
                        Color.TRANSPARENT,
                        Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawOval(RectF(w * 0.16f, h * 0.06f, w * 0.84f, h * 0.50f), hairBand)
            }
            VirtualStyleOverlay.ROSE_BRIDAL_MAKEUP -> {
                val cheekPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = style.tintColorInt }
                canvas.drawCircle(w * 0.40f, h * 0.30f, w * 0.075f, cheekPaint)
                canvas.drawCircle(w * 0.60f, h * 0.30f, w * 0.075f, cheekPaint)
                val softGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(38, 255, 224, 214)
                }
                canvas.drawRect(0f, 0f, w, h, softGlow)
            }
            VirtualStyleOverlay.CLASSIC_FADE_GROOM -> {
                val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = style.tintColorInt
                    this.style = Paint.Style.STROKE
                    strokeWidth = w * 0.04f
                }
                canvas.drawRect(0f, 0f, w, h, frame)
            }
            VirtualStyleOverlay.STUDIO_GLOW -> {
                canvas.drawColor(style.tintColorInt)
            }
            VirtualStyleOverlay.NONE -> Unit
        }

        // Subtle style tag on upper corner
        val unit = w / 720f
        val pillRect = RectF(w * 0.04f, h * 0.03f, w * 0.56f, h * 0.095f)
        canvas.drawRoundRect(pillRect, pillRect.height() / 2f, pillRect.height() / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(180, 32, 24, 20)
        })
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(248, 232, 202)
            textSize = 24f * unit
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(style.labelFa, pillRect.centerX(), pillRect.centerY() + 8f * unit, textPaint)
        return result
    }

    /**
     * Renders a side-by-side Before / After comparison PNG ready for Instagram Story / Telegram.
     */
    fun renderBeforeAfterComparisonBitmap(
        original: Bitmap,
        style: VirtualStyleOverlay,
        privacyConfig: PrivacyMaskConfig,
        businessHeader: BusinessHeaderConfig,
        width: Int = 1080,
        height: Int = 1350,
    ): Bitmap {
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val w = width.toFloat()
        val h = height.toFloat()
        val unit = w / 1080f

        canvas.drawColor(Color.rgb(244, 239, 230))

        // Top customizable storefront header banner
        val headerH = h * 0.16f
        val banner = renderBusinessHeaderBannerBitmap(businessHeader, width, headerH.toInt())
        canvas.drawBitmap(banner, 0f, 0f, null)

        val beforeBmp = applyPrivacyMask(original, privacyConfig)
        val afterBmp = applyPrivacyMask(applyVirtualStyleOverlay(original, style), privacyConfig)

        val pad = 24f * unit
        val topY = headerH + pad
        val bottomY = h - 140f * unit
        val colW = (w - pad * 3f) / 2f

        drawFittedCard(canvas, beforeBmp, RectF(pad, topY, pad + colW, bottomY), "قبل", unit)
        drawFittedCard(canvas, afterBmp, RectF(pad * 2f + colW, topY, w - pad, bottomY), "بعد • ${style.labelFa}", unit)

        // Bottom watermark strip
        val footer = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(48, 44, 40)
            textSize = 26f * unit
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(
            "${businessHeader.businessName}  •  ${businessHeader.contactOrInstagram}",
            w * 0.5f,
            h - 62f * unit,
            footer,
        )
        return out
    }

    /**
     * Renders the customizable top-of-screen storefront header banner for field visitors.
     */
    fun renderBusinessHeaderBannerBitmap(
        config: BusinessHeaderConfig,
        width: Int = 1080,
        height: Int = 280,
    ): Bitmap {
        val out = Bitmap.createBitmap(width.coerceAtLeast(320), height.coerceAtLeast(160), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val w = out.width.toFloat()
        val h = out.height.toFloat()
        val unit = w / 1080f

        val bg = Paint().apply {
            shader = LinearGradient(
                0f, 0f, w, h,
                config.category.surfaceStartHex,
                config.category.surfaceEndHex,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w, h, bg)

        // Accent bar along bottom
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = config.accentColorInt }
        canvas.drawRect(0f, h - 10f * unit, w, h, accentPaint)

        // Badge pill on top-right
        if (config.badgeText.isNotBlank()) {
            val bRect = RectF(w * 0.04f, h * 0.14f, w * 0.34f, h * 0.38f)
            canvas.drawRoundRect(bRect, bRect.height() / 2f, bRect.height() / 2f, accentPaint)
            val bText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 23f * unit
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText(config.badgeText.trim().take(20), bRect.centerX(), bRect.centerY() + 8f * unit, bText)
        }

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(252, 245, 232)
            textSize = 44f * unit
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(config.businessName.trim().ifBlank { config.category.labelFa }, w - 42f * unit, h * 0.43f, titlePaint)

        val taglinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(228, 214, 194)
            textSize = 26f * unit
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(config.tagline.trim(), w - 42f * unit, h * 0.68f, taglinePaint)

        val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(244, 214, 158)
            textSize = 24f * unit
            textAlign = Paint.Align.LEFT
        }
        canvas.drawText(config.contactOrInstagram.trim(), 42f * unit, h * 0.80f, handlePaint)

        return out
    }

    /**
     * Renders a tasteful, strictly non-explicit clothed clinical proportion & symmetry consultation guide in cm.
     */
    fun renderClinicalConsultationBitmap(
        source: Bitmap,
        clinical: ClinicalContourConfig,
        privacyConfig: PrivacyMaskConfig,
        businessHeader: BusinessHeaderConfig,
    ): Bitmap {
        val effectivePrivacy = if (clinical.protectFaceByDefault && privacyConfig.mode == PrivacyMaskMode.NONE) {
            privacyConfig.copy(mode = PrivacyMaskMode.BLUR)
        } else {
            privacyConfig
        }
        val base = applyPrivacyMask(source, effectivePrivacy)
        val canvas = Canvas(base)
        val w = base.width.toFloat()
        val h = base.height.toFloat()
        val unit = w / 720f

        // Subtle measurement grid
        if (clinical.showMeasurementGrid) {
            val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(65, 255, 255, 255)
                strokeWidth = 1.2f * unit
            }
            for (i in 1..7) {
                val x = w * (i / 8f)
                canvas.drawLine(x, 0f, x, h, grid)
                val y = h * (i / 8f)
                canvas.drawLine(0f, y, w, y, grid)
            }
        }

        // Central vertical symmetry axis
        if (clinical.showSymmetryAxis) {
            val axis = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(205, 214, 181, 138)
                strokeWidth = 2.6f * unit
                pathEffect = DashPathEffect(floatArrayOf(12f * unit, 8f * unit), 0f)
            }
            canvas.drawLine(w * 0.5f, h * 0.08f, w * 0.5f, h * 0.88f, axis)
        }

        // Proportion horizontal line & tasteful contour arcs (strictly clothed guide)
        val lineY = h * clinical.selectedZone.guidelineYRatio
        val deltaRatio = (clinical.targetDeltaCm / 40f).coerceIn(-0.18f, 0.28f)
        val halfSpanBase = w * 0.24f
        val halfSpanTarget = (halfSpanBase * (1f + deltaRatio)).coerceIn(w * 0.14f, w * 0.36f)

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(166, 94, 67)
            strokeWidth = 3.2f * unit
        }
        canvas.drawLine(w * 0.5f - halfSpanBase, lineY, w * 0.5f + halfSpanBase, lineY, linePaint)

        val targetArc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(220, 214, 181, 138)
            style = Paint.Style.STROKE
            strokeWidth = 3.6f * unit
            pathEffect = DashPathEffect(floatArrayOf(10f * unit, 6f * unit), 0f)
        }
        canvas.drawArc(
            RectF(w * 0.5f - halfSpanTarget, lineY - h * 0.055f, w * 0.5f + halfSpanTarget, lineY + h * 0.055f),
            0f,
            360f,
            false,
            targetArc,
        )

        // Measurement readout badge
        val badgeRect = RectF(w * 0.08f, h * 0.72f, w * 0.92f, h * 0.82f)
        canvas.drawRoundRect(badgeRect, 18f * unit, 18f * unit, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(215, 28, 22, 18)
        })
        val readout = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(248, 232, 200)
            textSize = 24f * unit
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(
            "فعلی: ${clinical.baselineCm.roundToInt()}cm   ←   هدف تخمینی: ${clinical.estimatedTargetCm.roundToInt()}cm  (${if (clinical.targetDeltaCm >= 0) "+" else ""}${clinical.targetDeltaCm.roundToInt()}cm)",
            w * 0.5f,
            badgeRect.centerY() + 8f * unit,
            readout,
        )

        // Prominent non-medical-guarantee disclaimer footer
        val footerRect = RectF(0f, h * 0.86f, w, h)
        canvas.drawRect(footerRect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(228, 36, 26, 20) })
        val disclaimerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(240, 214, 174)
            textSize = 18.5f * unit
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            "تخمین مشاوره‌ای (روی لباس) — نتیجه پزشکی قطعی نیست",
            w * 0.5f,
            h * 0.918f,
            disclaimerPaint,
        )
        canvas.drawText(
            businessHeader.businessName,
            w * 0.5f,
            h * 0.962f,
            disclaimerPaint,
        )
        return base
    }

    private fun drawFittedCard(canvas: Canvas, bmp: Bitmap, dst: RectF, label: String, unit: Float) {
        val clip = Path().apply { addRoundRect(dst, 26f * unit, 26f * unit, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clip)
        val scale = max(dst.width() / bmp.width, dst.height() / bmp.height)
        val dw = bmp.width * scale
        val dh = bmp.height * scale
        val drawRect = RectF(dst.centerX() - dw / 2f, dst.centerY() - dh / 2f, dst.centerX() + dw / 2f, dst.centerY() + dh / 2f)
        canvas.drawBitmap(bmp, null, drawRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        canvas.restore()

        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(214, 181, 138)
            style = Paint.Style.STROKE
            strokeWidth = 3f * unit
        }
        canvas.drawRoundRect(dst, 26f * unit, 26f * unit, border)

        val pill = RectF(dst.left + 18f * unit, dst.bottom - 62f * unit, dst.right - 18f * unit, dst.bottom - 14f * unit)
        canvas.drawRoundRect(pill, pill.height() / 2f, pill.height() / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, 28, 22, 18)
        })
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(250, 236, 206)
            textSize = 23f * unit
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(label, pill.centerX(), pill.centerY() + 8f * unit, labelPaint)
    }

    fun exportPng(context: Context, bitmap: Bitmap, prefix: String): File {
        val dir = File(context.filesDir, EXPORT_DIR_NAME).apply { mkdirs() }
        val file = File(dir, "${prefix}_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.flush()
        }
        return file
    }

    fun createShareIntent(
        context: Context,
        file: File,
        caption: String,
        targetPackage: String? = null,
    ): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, caption)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (!targetPackage.isNullOrBlank()) {
                setPackage(targetPackage)
            }
        }
    }
}
