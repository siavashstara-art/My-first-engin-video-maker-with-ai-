package com.example.afrina.core.avatar

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

enum class PosterExportFormat(
    val widthPx: Int,
    val heightPx: Int,
    val labelEn: String,
    val labelFa: String,
) {
    STORY_9_16(1080, 1920, "Story 9:16", "استوری ۹:۱۶"),
    EDUCATIONAL_4_5(1080, 1350, "Post 4:5", "پست آموزشی ۴:۵"),
    TELEGRAM_SQUARE(1080, 1080, "Square 1:1", "مربع / تلگرام"),
}

data class ExportedPosterResult(
    val file: File,
    val uri: Uri,
    val widthPx: Int,
    val heightPx: Int,
    val format: PosterExportFormat,
)

/**
 * Generates real PNG advertising & editorial posters for Madam Nafas and customized avatars.
 * Uses Android Canvas + Bitmap and saves inside filesDir/afrina_images/ (already exposed via FileProvider),
 * requiring ZERO broad storage permissions.
 */
object AvatarPosterExporter {

    suspend fun exportPosterPng(
        context: Context,
        state: AvatarCustomizationState,
        brandOrHeadline: String,
        subtitleOrCta: String,
        format: PosterExportFormat,
        liveAvatarSnapshot: Bitmap? = null,
    ): Result<ExportedPosterResult> = withContext(Dispatchers.IO) {
        runCatching {
            val w = format.widthPx
            val h = format.heightPx
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            val envTop = withAlpha(state.activeEnvironment.skyColorRgb, 255)
            val envBottom = withAlpha(state.activeEnvironment.floorColorRgb, 255)
            val accentColor = withAlpha(state.currentOutfit.accentColorRgb, 255)
            val primaryOutfit = withAlpha(state.currentOutfit.primaryColorRgb, 255)

            // 1. Background scene gradient
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, w.toFloat(), h.toFloat(),
                    intArrayOf(envTop, blendColors(envTop, primaryOutfit, 0.35f), envBottom),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

            // Subtle luminous studio halo
            val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(state.activeEnvironment.lightColorRgb, 36)
            }
            canvas.drawCircle(w * 0.5f, h * 0.38f, w * 0.42f, haloPaint)

            // 2. Outer editorial frame
            val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 6f
                color = withAlpha(state.currentOutfit.accentColorRgb, 190)
            }
            canvas.drawRoundRect(RectF(42f, 42f, w - 42f, h - 42f), 40f, 40f, framePaint)

            // 3. Top badge
            val badgeRect = RectF(84f, 84f, w - 84f, 174f)
            val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(145, 16, 20, 28) }
            canvas.drawRoundRect(badgeRect, 28f, 28f, badgeBg)

            val badgeTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentColor
                textSize = 36f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(
                "NAFAS • ${state.activeEnvironment.labelFa} • ${format.labelFa}",
                w / 2f,
                badgeRect.centerY() + 13f,
                badgeTextPaint,
            )

            // 4. Visual showcase area: Real Live 3D Avatar Snapshot (primary), Gallery Outfit, or Styled Emblem
            val cardTop = 216f
            val cardHeight = if (format == PosterExportFormat.STORY_9_16) h * 0.48f else h * 0.44f
            val cardRect = RectF(84f, cardTop, w - 84f, cardTop + cardHeight)

            val cardShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(120, 0, 0, 0)
            }
            canvas.drawRoundRect(RectF(cardRect.left + 8f, cardRect.top + 12f, cardRect.right + 8f, cardRect.bottom + 12f), 36f, 36f, cardShadow)

            val cardBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    cardRect.left, cardRect.top, cardRect.right, cardRect.bottom,
                    primaryOutfit, blendColors(primaryOutfit, envBottom, 0.5f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRoundRect(cardRect, 36f, 36f, cardBg)

            val galleryBitmap = state.customGalleryOutfitUri?.let { uriStr ->
                decodeBoundedFromUri(context, Uri.parse(uriStr), cardRect.width().toInt(), cardRect.height().toInt())
            }

            fun drawCenterCropped(bmp: Bitmap, target: RectF, radius: Float) {
                val clipPath = android.graphics.Path().apply {
                    addRoundRect(target, radius, radius, android.graphics.Path.Direction.CW)
                }
                canvas.save()
                canvas.clipPath(clipPath)
                val src = Rect(0, 0, bmp.width, bmp.height)
                val scale = maxOf(
                    target.width() / bmp.width.toFloat(),
                    target.height() / bmp.height.toFloat(),
                )
                val drawW = bmp.width * scale
                val drawH = bmp.height * scale
                val dstLeft = target.centerX() - drawW / 2f
                val dstTop = target.centerY() - drawH / 2f
                canvas.drawBitmap(bmp, src, RectF(dstLeft, dstTop, dstLeft + drawW, dstTop + drawH), Paint(Paint.FILTER_BITMAP_FLAG))
                canvas.restore()
            }

            val hasLive3d = liveAvatarSnapshot != null && !liveAvatarSnapshot.isRecycled
            if (hasLive3d) {
                drawCenterCropped(liveAvatarSnapshot!!, cardRect, 36f)
                // Bottom-left real 3D ribbon
                val ribbonRect = RectF(cardRect.left + 24f, cardRect.bottom - 76f, cardRect.left + 400f, cardRect.bottom - 24f)
                canvas.drawRoundRect(ribbonRect, 18f, 18f, badgeBg)
                val ribbonText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = 25f
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText("تصویر واقعی آواتار سه‌بعدی", ribbonRect.centerX(), ribbonRect.centerY() + 9f, ribbonText)

                // If user also picked a gallery outfit photo, display it as a sleek inset card
                if (galleryBitmap != null) {
                    val insetW = cardRect.width() * 0.28f
                    val insetH = insetW * 1.18f
                    val insetRect = RectF(
                        cardRect.right - insetW - 24f,
                        cardRect.bottom - insetH - 24f,
                        cardRect.right - 24f,
                        cardRect.bottom - 24f,
                    )
                    drawCenterCropped(galleryBitmap, insetRect, 22f)
                    val insetBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = 5f
                        color = accentColor
                    }
                    canvas.drawRoundRect(insetRect, 22f, 22f, insetBorder)
                    galleryBitmap.recycle()
                }
            } else if (galleryBitmap != null) {
                drawCenterCropped(galleryBitmap, cardRect, 36f)
                galleryBitmap.recycle()

                // Small corner ribbon noting gallery outfit
                val ribbonRect = RectF(cardRect.left + 24f, cardRect.bottom - 76f, cardRect.left + 390f, cardRect.bottom - 24f)
                canvas.drawRoundRect(ribbonRect, 18f, 18f, badgeBg)
                val ribbonText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = 26f
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText("لباس انتخابی گالری", ribbonRect.centerX(), ribbonRect.centerY() + 9f, ribbonText)
            } else {
                // Fallback styled avatar emblem card when GL snapshot wasn't available
                val centerCirclePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(state.skinTone.colorRgb, 235)
                }
                canvas.drawCircle(cardRect.centerX(), cardRect.centerY() - 55f, 110f, centerCirclePaint)

                val lensPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(state.eyeLensColor.colorRgb, 255)
                }
                canvas.drawCircle(cardRect.centerX() - 36f, cardRect.centerY() - 62f, 16f, lensPaint)
                canvas.drawCircle(cardRect.centerX() + 36f, cardRect.centerY() - 62f, 16f, lensPaint)

                val drapePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
                val drapeRect = RectF(cardRect.centerX() - 160f, cardRect.centerY() + 70f, cardRect.centerX() + 160f, cardRect.bottom - 44f)
                canvas.drawRoundRect(drapeRect, 64f, 64f, drapePaint)

                val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = envTop
                    textSize = 30f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText(state.currentOutfit.nameFa, drapeRect.centerX(), drapeRect.centerY() + 10f, labelPaint)
            }

            // Border over showcase card
            val cardStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 4f
                color = accentColor
            }
            canvas.drawRoundRect(cardRect, 36f, 36f, cardStroke)

            // 5. Headline & styling summary block
            val textTop = cardRect.bottom + 48f
            val headlineText = brandOrHeadline.trim().ifBlank { "استودیو اختصاصی خانم نفس" }
            val headlinePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 60f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(headlineText.take(36), w / 2f, textTop + 56f, headlinePaint)

            val detailsLines = buildList {
                add("استایل: ${state.currentOutfit.nameFa} • مو: ${state.hairStyle.labelFa}")
                add("لنز: ${state.eyeLensColor.labelFa} • آرایش: ${state.makeupStyle.labelFa}")
                if (state.activeAccessories.isNotEmpty()) {
                    add("اکسسوری: ${state.activeAccessories.take(3).joinToString("، ") { it.labelFa }}")
                }
                val piercings = state.activePiercings.map { it.labelFa } + state.customPiercingNotes
                if (piercings.isNotEmpty()) {
                    add("پیرسینگ: ${piercings.take(4).joinToString("، ")}")
                }
                if (state.activeTattoos.isNotEmpty()) {
                    add("تاتو: ${state.activeTattoos.take(3).joinToString("، ")}")
                }
            }.joinToString("\n")

            val detailsPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(230, 240, 240, 245)
                textSize = 31f
            }
            val detailsLayout = StaticLayout.Builder.obtain(
                detailsLines, 0, detailsLines.length, detailsPaint, w - 180
            )
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(10f, 1.1f)
                .build()
            canvas.save()
            canvas.translate(90f, textTop + 96f)
            detailsLayout.draw(canvas)
            canvas.restore()

            // 6. Footer CTA bar
            val ctaRect = RectF(96f, h - 184f, w - 96f, h - 86f)
            val ctaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
            canvas.drawRoundRect(ctaRect, 30f, 30f, ctaPaint)

            val ctaText = subtitleOrCta.trim().ifBlank { "طراحی‌شده با آفرینا • سفارش و مشاوره" }
            val ctaTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(18, 22, 30)
                textSize = 34f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(ctaText.take(42), ctaRect.centerX(), ctaRect.centerY() + 12f, ctaTextPaint)

            val outDir = File(context.filesDir, "afrina_images").apply { mkdirs() }
            val outFile = File(outDir, "nafas_poster_${format.name.lowercase()}_${System.currentTimeMillis()}.png")
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
            }
            bitmap.recycle()

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            ExportedPosterResult(outFile, uri, w, h, format)
        }
    }

    fun sharePoster(context: Context, uri: Uri, title: String) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, title))
    }

    private fun decodeBoundedFromUri(context: Context, uri: Uri, targetW: Int, targetH: Int): Bitmap? =
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            var sample = 1
            while (bounds.outWidth / sample > targetW * 2 || bounds.outHeight / sample > targetH * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        }.getOrNull()

    private fun withAlpha(rgb: Int, alpha: Int): Int =
        Color.argb(alpha, (rgb shr 16) and 0xFF, (rgb shr 8) and 0xFF, rgb and 0xFF)

    private fun blendColors(c1: Int, c2: Int, ratio: Float): Int {
        val r = (Color.red(c1) * (1 - ratio) + Color.red(c2) * ratio).toInt().coerceIn(0, 255)
        val g = (Color.green(c1) * (1 - ratio) + Color.green(c2) * ratio).toInt().coerceIn(0, 255)
        val b = (Color.blue(c1) * (1 - ratio) + Color.blue(c2) * ratio).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }
}
