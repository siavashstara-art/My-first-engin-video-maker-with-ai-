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
     * Renders clinical consultation preview for doctors:
     * - HAIR_TRANSPLANT: realistic hairline & hair-density simulation on patient photo
     * - FACIAL_CONTOUR: nose, cheek, chin & jawline aesthetic guides + subtle highlights
     * - BODY_PROPORTION: tasteful, non-explicit clothed chest/waist/hip proportion guide in cm
     */
    fun renderClinicalConsultationBitmap(
        source: Bitmap,
        clinical: ClinicalContourConfig,
        privacyConfig: PrivacyMaskConfig,
        businessHeader: BusinessHeaderConfig,
    ): Bitmap {
        val applyFaceMask = clinical.mode == ClinicalSimulationMode.BODY_PROPORTION &&
            clinical.protectFaceByDefault
        val effectivePrivacy = when {
            applyFaceMask && privacyConfig.mode == PrivacyMaskMode.NONE ->
                privacyConfig.copy(mode = PrivacyMaskMode.BLUR)
            clinical.mode == ClinicalSimulationMode.BODY_PROPORTION -> privacyConfig
            else -> privacyConfig.copy(mode = PrivacyMaskMode.NONE)
        }
        val base = applyPrivacyMask(source, effectivePrivacy)
        val canvas = Canvas(base)
        val w = base.width.toFloat()
        val h = base.height.toFloat()
        val unit = w / 720f

        if (clinical.showMeasurementGrid) {
            val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(55, 255, 255, 255)
                strokeWidth = 1.2f * unit
            }
            for (i in 1..7) {
                val x = w * (i / 8f)
                canvas.drawLine(x, 0f, x, h, grid)
                val y = h * (i / 8f)
                canvas.drawLine(0f, y, w, y, grid)
            }
        }

        if (clinical.showSymmetryAxis) {
            val axis = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(190, 214, 181, 138)
                strokeWidth = 2.4f * unit
                pathEffect = DashPathEffect(floatArrayOf(12f * unit, 8f * unit), 0f)
            }
            canvas.drawLine(w * 0.5f, h * 0.06f, w * 0.5f, h * 0.85f, axis)
        }

        val badgeText = when (clinical.mode) {
            ClinicalSimulationMode.HAIR_TRANSPLANT -> {
                drawHairTransplantOverlay(canvas, w, h, unit, clinical)
                "شبیه‌سازی کاشت مو: ${clinical.hairStyle.labelFa}  •  تراکم ${(clinical.hairDensity * 100).roundToInt()}%"
            }
            ClinicalSimulationMode.FACIAL_CONTOUR -> {
                drawFacialContourOverlay(canvas, w, h, unit, clinical)
                "مشاوره زیبایی چهره: ${clinical.facialTarget.labelFa}  •  شدت ${(clinical.facialIntensity * 100).roundToInt()}%"
            }
            ClinicalSimulationMode.BODY_PROPORTION -> {
                drawClothedBodyProportionGuide(canvas, w, h, unit, clinical)
                "فعلی: ${clinical.baselineCm.roundToInt()}cm  ←  هدف: ${clinical.estimatedTargetCm.roundToInt()}cm (${if (clinical.targetDeltaCm >= 0) "+" else ""}${clinical.targetDeltaCm.roundToInt()}cm)"
            }
        }

        // Measurement / mode readout badge
        val badgeRect = RectF(w * 0.05f, h * 0.74f, w * 0.95f, h * 0.83f)
        canvas.drawRoundRect(
            badgeRect,
            18f * unit,
            18f * unit,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(215, 28, 22, 18) },
        )
        val readout = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(248, 232, 200)
            textSize = 21.5f * unit
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(badgeText, w * 0.5f, badgeRect.centerY() + 7f * unit, readout)

        // Prominent non-medical-guarantee disclaimer footer
        val footerRect = RectF(0f, h * 0.86f, w, h)
        canvas.drawRect(footerRect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(230, 36, 26, 20) })
        val disclaimerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(240, 214, 174)
            textSize = 18.5f * unit
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            if (clinical.mode == ClinicalSimulationMode.BODY_PROPORTION) {
                "تخمین مشاوره‌ای (روی لباس) — نتیجه پزشکی قطعی نیست"
            } else {
                "تخمین مشاوره‌ای — نتیجه پزشکی قطعی نیست"
            },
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

    /**
     * Side-by-side Before / After comparison PNG for clinic consultations and social sharing.
     */
    fun renderClinicalBeforeAfterBitmap(
        original: Bitmap,
        clinical: ClinicalContourConfig,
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
        val headerH = h * 0.155f
        val banner = renderBusinessHeaderBannerBitmap(businessHeader, width, headerH.toInt())
        canvas.drawBitmap(banner, 0f, 0f, null)

        val protect = clinical.mode == ClinicalSimulationMode.BODY_PROPORTION && clinical.protectFaceByDefault
        val beforePrivacy = when {
            protect && privacyConfig.mode == PrivacyMaskMode.NONE -> privacyConfig.copy(mode = PrivacyMaskMode.BLUR)
            clinical.mode == ClinicalSimulationMode.BODY_PROPORTION -> privacyConfig
            else -> privacyConfig.copy(mode = PrivacyMaskMode.NONE)
        }
        val beforeBmp = applyPrivacyMask(original, beforePrivacy)
        val afterBmp = renderClinicalConsultationBitmap(original, clinical, privacyConfig, businessHeader)

        val pad = 24f * unit
        val topY = headerH + pad
        val bottomY = h - 140f * unit
        val colW = (w - pad * 3f) / 2f

        drawFittedCard(canvas, beforeBmp, RectF(pad, topY, pad + colW, bottomY), "قبل", unit)
        drawFittedCard(canvas, afterBmp, RectF(pad * 2f + colW, topY, w - pad, bottomY), "بعد • ${clinical.mode.labelFa}", unit)

        val footer = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(48, 44, 40)
            textSize = 24f * unit
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(
            "تخمین مشاوره‌ای — ${businessHeader.businessName}",
            w * 0.5f,
            h - 62f * unit,
            footer,
        )
        return out
    }

    private fun drawHairTransplantOverlay(
        canvas: Canvas,
        w: Float,
        h: Float,
        unit: Float,
        clinical: ClinicalContourConfig,
    ) {
        val baseColor = clinical.hairShade.colorInt
        val r = Color.red(baseColor)
        val g = Color.green(baseColor)
        val b = Color.blue(baseColor)
        val densityAlpha = (120 + (clinical.hairDensity * 120f)).roundToInt().coerceIn(85, 240)
        val hairlineY = h * clinical.hairlineYRatio.coerceIn(0.12f, 0.30f)
        val topY = (hairlineY - h * when (clinical.hairStyle) {
            HairTransplantStyle.HIGH_VOLUME_SIDE -> 0.145f
            HairTransplantStyle.FULL_LONG_CROWN -> 0.15f
            else -> 0.125f
        }).coerceAtLeast(h * 0.04f)
        val halfW = w * when (clinical.hairStyle) {
            HairTransplantStyle.HIGH_VOLUME_SIDE, HairTransplantStyle.CURLY_TEXTURE -> 0.255f
            HairTransplantStyle.FULL_LONG_CROWN -> 0.265f
            else -> 0.235f
        }
        val templeDip = when (clinical.hairStyle) {
            HairTransplantStyle.NATURAL_MATURE -> h * 0.048f
            HairTransplantStyle.CLASSIC_STRAIGHT -> h * 0.022f
            HairTransplantStyle.HIGH_VOLUME_SIDE -> h * 0.030f
            HairTransplantStyle.CURLY_TEXTURE -> h * 0.025f
            HairTransplantStyle.FULL_LONG_CROWN -> h * 0.035f
        }

        // Main hair crown shape with soft vertical shading
        val crownPath = Path().apply {
            moveTo(w * 0.5f - halfW, hairlineY + templeDip)
            quadTo(w * 0.5f - halfW * 1.08f, topY + (hairlineY - topY) * 0.28f, w * 0.5f, topY)
            quadTo(w * 0.5f + halfW * 1.08f, topY + (hairlineY - topY) * 0.28f, w * 0.5f + halfW, hairlineY + templeDip)
            // Front hairline curve
            when (clinical.hairStyle) {
                HairTransplantStyle.NATURAL_MATURE -> {
                    quadTo(w * 0.5f + halfW * 0.48f, hairlineY - h * 0.022f, w * 0.5f, hairlineY + h * 0.008f)
                    quadTo(w * 0.5f - halfW * 0.48f, hairlineY - h * 0.022f, w * 0.5f - halfW, hairlineY + templeDip)
                }
                HairTransplantStyle.CLASSIC_STRAIGHT -> {
                    quadTo(w * 0.5f + halfW * 0.55f, hairlineY + h * 0.002f, w * 0.5f, hairlineY - h * 0.008f)
                    quadTo(w * 0.5f - halfW * 0.55f, hairlineY + h * 0.002f, w * 0.5f - halfW, hairlineY + templeDip)
                }
                else -> {
                    quadTo(w * 0.5f + halfW * 0.45f, hairlineY + h * 0.012f, w * 0.5f, hairlineY - h * 0.012f)
                    quadTo(w * 0.5f - halfW * 0.45f, hairlineY + h * 0.012f, w * 0.5f - halfW, hairlineY + templeDip)
                }
            }
            close()
        }

        val crownPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, topY, 0f, hairlineY + templeDip,
                Color.argb(densityAlpha, (r * 0.85f).roundToInt(), (g * 0.85f).roundToInt(), (b * 0.85f).roundToInt()),
                Color.argb((densityAlpha * 0.82f).roundToInt(), r, g, b),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawPath(crownPath, crownPaint)

        // Optional side drape for FULL_LONG_CROWN
        if (clinical.hairStyle == HairTransplantStyle.FULL_LONG_CROWN) {
            val sidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((densityAlpha * 0.72f).roundToInt(), r, g, b)
            }
            val leftDrape = Path().apply {
                moveTo(w * 0.5f - halfW, hairlineY + h * 0.01f)
                quadTo(w * 0.5f - halfW * 1.12f, h * 0.32f, w * 0.5f - halfW * 0.92f, h * 0.45f)
                lineTo(w * 0.5f - halfW * 0.68f, h * 0.40f)
                quadTo(w * 0.5f - halfW * 0.82f, h * 0.28f, w * 0.5f - halfW * 0.72f, hairlineY + h * 0.02f)
                close()
            }
            val rightDrape = Path().apply {
                moveTo(w * 0.5f + halfW, hairlineY + h * 0.01f)
                quadTo(w * 0.5f + halfW * 1.12f, h * 0.32f, w * 0.5f + halfW * 0.92f, h * 0.45f)
                lineTo(w * 0.5f + halfW * 0.68f, h * 0.40f)
                quadTo(w * 0.5f + halfW * 0.82f, h * 0.28f, w * 0.5f + halfW * 0.72f, hairlineY + h * 0.02f)
                close()
            }
            canvas.drawPath(leftDrape, sidePaint)
            canvas.drawPath(rightDrape, sidePaint)
        }

        // Layered strand texture strokes for natural sheen
        val strandHighlight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(
                (55 + clinical.hairDensity * 55f).roundToInt().coerceIn(40, 120),
                min(255, r + 48),
                min(255, g + 42),
                min(255, b + 36),
            )
            style = Paint.Style.STROKE
            strokeWidth = (if (clinical.hairStyle == HairTransplantStyle.CURLY_TEXTURE) 3.4f else 2.2f) * unit
            strokeCap = Paint.Cap.ROUND
        }
        canvas.save()
        canvas.clipPath(crownPath)
        val strandCount = (18 + (clinical.hairDensity * 20f)).roundToInt()
        for (i in 0..strandCount) {
            val frac = i / strandCount.toFloat()
            val sx = w * 0.5f - halfW + frac * (halfW * 2f)
            val curveDir = if (clinical.hairStyle == HairTransplantStyle.HIGH_VOLUME_SIDE) 1f else (frac - 0.5f) * 1.4f
            val strand = Path().apply {
                moveTo(sx, topY + h * 0.01f)
                if (clinical.hairStyle == HairTransplantStyle.CURLY_TEXTURE) {
                    val wobble = if (i % 2 == 0) 12f * unit else -12f * unit
                    quadTo(sx + wobble, (topY + hairlineY) * 0.5f, sx - wobble * 0.6f, hairlineY + templeDip * 0.8f)
                } else {
                    quadTo(sx + curveDir * 24f * unit, (topY + hairlineY) * 0.52f, sx + curveDir * 10f * unit, hairlineY + templeDip)
                }
            }
            canvas.drawPath(strand, strandHighlight)
        }
        canvas.restore()

        // Dashed hairline consultation guide arc
        val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(210, 214, 181, 138)
            style = Paint.Style.STROKE
            strokeWidth = 2.6f * unit
            pathEffect = DashPathEffect(floatArrayOf(9f * unit, 6f * unit), 0f)
        }
        val guidePath = Path().apply {
            moveTo(w * 0.5f - halfW, hairlineY + templeDip)
            quadTo(w * 0.5f, hairlineY - h * 0.012f, w * 0.5f + halfW, hairlineY + templeDip)
        }
        canvas.drawPath(guidePath, guidePaint)
    }

    private fun drawFacialContourOverlay(
        canvas: Canvas,
        w: Float,
        h: Float,
        unit: Float,
        clinical: ClinicalContourConfig,
    ) {
        val cy = h * clinical.facialCenterYRatio.coerceIn(0.22f, 0.48f)
        val alphaBoost = (0.35f + clinical.facialIntensity * 0.65f).coerceIn(0.35f, 1.0f)

        val guideStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((210 * alphaBoost).roundToInt(), 214, 181, 138)
            style = Paint.Style.STROKE
            strokeWidth = 2.8f * unit
            pathEffect = DashPathEffect(floatArrayOf(8f * unit, 6f * unit), 0f)
        }
        val fineLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(252, 240, 216)
            textSize = 18f * unit
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(4f * unit, 0f, 1f * unit, Color.argb(180, 0, 0, 0))
        }

        // Nose / Rhinoplasty symmetry & dorsal highlight
        if (clinical.facialTarget == FacialContourTarget.NOSE_RHINOPLASTY ||
            clinical.facialTarget == FacialContourTarget.FULL_FACE_HARMONY
        ) {
            val bridgeTop = cy - h * 0.055f
            val tipY = cy + h * 0.015f
            val sideOffset = w * 0.028f * (1f - clinical.facialIntensity * 0.28f)
            val shadePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((72 * alphaBoost).roundToInt(), 86, 58, 44)
                style = Paint.Style.STROKE
                strokeWidth = 6f * unit
                strokeCap = Paint.Cap.ROUND
            }
            val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((125 * alphaBoost).roundToInt(), 255, 246, 232)
                style = Paint.Style.STROKE
                strokeWidth = 4.2f * unit
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawLine(w * 0.5f - sideOffset, bridgeTop, w * 0.5f - sideOffset * 1.15f, tipY, shadePaint)
            canvas.drawLine(w * 0.5f + sideOffset, bridgeTop, w * 0.5f + sideOffset * 1.15f, tipY, shadePaint)
            canvas.drawLine(w * 0.5f, bridgeTop, w * 0.5f, tipY - h * 0.008f, highlightPaint)
            canvas.drawCircle(w * 0.5f, tipY, w * 0.022f, guideStroke)
            canvas.drawText("بینی", w * 0.5f, bridgeTop - 10f * unit, fineLabel)
        }

        // Cheek volume / lift highlights
        if (clinical.facialTarget == FacialContourTarget.CHEEK_FILLER ||
            clinical.facialTarget == FacialContourTarget.FULL_FACE_HARMONY
        ) {
            val cheekY = cy + h * 0.005f
            val cheekOffset = w * 0.115f
            val cheekGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((88 * alphaBoost).roundToInt(), 248, 198, 182)
            }
            val cheekLiftArc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((195 * alphaBoost).roundToInt(), 255, 240, 220)
                style = Paint.Style.STROKE
                strokeWidth = 2.6f * unit
            }
            canvas.drawOval(
                RectF(w * 0.5f - cheekOffset - w * 0.048f, cheekY - h * 0.026f, w * 0.5f - cheekOffset + w * 0.048f, cheekY + h * 0.028f),
                cheekGlow,
            )
            canvas.drawOval(
                RectF(w * 0.5f + cheekOffset - w * 0.048f, cheekY - h * 0.026f, w * 0.5f + cheekOffset + w * 0.048f, cheekY + h * 0.028f),
                cheekGlow,
            )
            canvas.drawArc(
                RectF(w * 0.5f - cheekOffset - w * 0.052f, cheekY - h * 0.032f, w * 0.5f - cheekOffset + w * 0.052f, cheekY + h * 0.022f),
                195f, 130f, false, cheekLiftArc,
            )
            canvas.drawArc(
                RectF(w * 0.5f + cheekOffset - w * 0.052f, cheekY - h * 0.032f, w * 0.5f + cheekOffset + w * 0.052f, cheekY + h * 0.022f),
                215f, 130f, false, cheekLiftArc,
            )
            canvas.drawText("گونه", w * 0.5f - cheekOffset, cheekY + h * 0.048f, fineLabel)
            canvas.drawText("گونه", w * 0.5f + cheekOffset, cheekY + h * 0.048f, fineLabel)
        }

        // Chin & Jawline contouring
        if (clinical.facialTarget == FacialContourTarget.CHIN_JAWLINE ||
            clinical.facialTarget == FacialContourTarget.FULL_FACE_HARMONY
        ) {
            val jawTopY = cy + h * 0.025f
            val chinY = cy + h * 0.115f
            val jawHalfW = w * (0.16f - clinical.facialIntensity * 0.015f)
            val jawPath = Path().apply {
                moveTo(w * 0.5f - jawHalfW, jawTopY)
                quadTo(w * 0.5f - jawHalfW * 0.85f, chinY - h * 0.015f, w * 0.5f, chinY)
                quadTo(w * 0.5f + jawHalfW * 0.85f, chinY - h * 0.015f, w * 0.5f + jawHalfW, jawTopY)
            }
            val jawShade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((95 * alphaBoost).roundToInt(), 110, 74, 54)
                style = Paint.Style.STROKE
                strokeWidth = 7f * unit
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawPath(jawPath, jawShade)
            canvas.drawPath(jawPath, guideStroke)
            canvas.drawOval(
                RectF(w * 0.5f - w * 0.045f, chinY - h * 0.022f, w * 0.5f + w * 0.045f, chinY + h * 0.012f),
                guideStroke,
            )
            canvas.drawText("چانه و خط فک", w * 0.5f, chinY + 26f * unit, fineLabel)
        }
    }

    private fun drawClothedBodyProportionGuide(
        canvas: Canvas,
        w: Float,
        h: Float,
        unit: Float,
        clinical: ClinicalContourConfig,
    ) {
        val lineY = h * clinical.selectedZone.guidelineYRatio
        val deltaRatio = (clinical.targetDeltaCm / 40f).coerceIn(-0.18f, 0.30f)
        val halfSpanBase = when (clinical.selectedZone) {
            ClinicalProportionZone.HIP_GLUTE_CONTOUR -> w * 0.26f
            ClinicalProportionZone.WAIST_LINE -> w * 0.19f
            ClinicalProportionZone.UPPER_TORSO_CONTOUR -> w * 0.23f
            ClinicalProportionZone.SHOULDER_LINE -> w * 0.27f
        }
        val halfSpanTarget = (halfSpanBase * (1f + deltaRatio)).coerceIn(w * 0.14f, w * 0.39f)

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(166, 94, 67)
            strokeWidth = 3.2f * unit
        }
        canvas.drawLine(w * 0.5f - halfSpanBase, lineY, w * 0.5f + halfSpanBase, lineY, linePaint)

        val targetArc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(225, 214, 181, 138)
            style = Paint.Style.STROKE
            strokeWidth = 3.6f * unit
            pathEffect = DashPathEffect(floatArrayOf(10f * unit, 6f * unit), 0f)
        }
        canvas.drawArc(
            RectF(w * 0.5f - halfSpanTarget, lineY - h * 0.058f, w * 0.5f + halfSpanTarget, lineY + h * 0.058f),
            0f,
            360f,
            false,
            targetArc,
        )

        val zonePill = RectF(w * 0.16f, lineY - h * 0.105f, w * 0.84f, lineY - h * 0.068f)
        canvas.drawRoundRect(
            zonePill,
            zonePill.height() / 2f,
            zonePill.height() / 2f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(195, 36, 26, 20) },
        )
        val zoneLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(252, 238, 208)
            textSize = 18.5f * unit
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(clinical.selectedZone.labelFa, w * 0.5f, zonePill.centerY() + 6f * unit, zoneLabel)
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
