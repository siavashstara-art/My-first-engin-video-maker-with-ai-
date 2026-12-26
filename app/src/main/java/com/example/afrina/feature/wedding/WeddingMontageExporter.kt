package com.example.afrina.feature.wedding

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

object WeddingMontageExporter {

    private const val EXPORT_DIR_NAME = "wedding_montages"
    const val DEFAULT_WIDTH = 1080
    const val DEFAULT_HEIGHT = 1350

    fun loadScaledBitmap(context: Context, uri: Uri, maxDim: Int = 900): Bitmap? {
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

    fun renderMontageBitmap(
        config: WeddingMontageConfig,
        brideBitmap: Bitmap? = null,
        groomBitmap: Bitmap? = null,
        width: Int = DEFAULT_WIDTH,
        height: Int = DEFAULT_HEIGHT,
    ): Bitmap {
        val safeW = width.coerceAtLeast(360)
        val safeH = height.coerceAtLeast(450)
        val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val w = safeW.toFloat()
        val h = safeH.toFloat()

        // 1. Scene Background
        when (config.scene) {
            WeddingSceneType.CAR_DEPARTURE -> drawCarDepartureScene(canvas, w, h)
            WeddingSceneType.HALL_ENTRANCE -> drawHallEntranceScene(canvas, w, h)
            WeddingSceneType.DANCE_FLOOR -> drawDanceFloorScene(canvas, w, h)
            WeddingSceneType.SOFREH_AGHD -> drawSofrehAghdScene(canvas, w, h)
        }

        // 2. Decorative Golden/Floral Frame
        if (config.showFloralFrame) {
            drawLuxuryFloralFrame(canvas, w, h)
        }

        // 3. Top Header Ribbon (Scene title)
        drawTopHeaderBanner(canvas, w, h, config.scene.titleFa)

        // 4. Couple Portraits side-by-side with attire silhouettes
        val scale = config.sanitizedScale()
        val radius = min(w, h) * 0.205f * scale
        val centerY = h * 0.455f
        val offsetX = w * config.sanitizedSpacing()
        val brideCx = w * 0.5f - offsetX
        val groomCx = w * 0.5f + offsetX

        // Soft linking glow behind couple
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.5f,
                centerY,
                radius * 2.5f,
                Color.argb(115, 255, 232, 184),
                Color.argb(0, 255, 232, 184),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(w * 0.5f, centerY, radius * 2.5f, haloPaint)

        // Draw stylized attire bases below portraits
        drawBrideAttireBase(canvas, brideCx, centerY, radius, config.brideAttire)
        drawGroomAttireBase(canvas, groomCx, centerY, radius, config.groomAttire)

        // Draw portraits
        drawPortraitMedallion(
            canvas = canvas,
            cx = brideCx,
            cy = centerY,
            radius = radius,
            source = brideBitmap,
            isBride = true,
            borderColor = Color.rgb(243, 210, 148),
        )
        drawPortraitMedallion(
            canvas = canvas,
            cx = groomCx,
            cy = centerY,
            radius = radius,
            source = groomBitmap,
            isBride = false,
            borderColor = Color.rgb(214, 181, 138),
        )

        // Center golden heart emblem linking bride & groom
        drawHeartEmblem(canvas, w * 0.5f, centerY + radius * 0.1f, radius * 0.22f)

        // Tiara above bride portrait when applicable
        if (config.brideAttire == BrideAttireOption.PRINCESS_GOWN ||
            config.brideAttire == BrideAttireOption.ROYAL_LACE
        ) {
            drawMiniTiara(canvas, brideCx, centerY - radius * 0.98f, radius * 0.42f)
        }

        // Attire style badge
        if (config.showAttireBadge && (config.brideAttire != BrideAttireOption.NO_OVERLAY ||
                config.groomAttire != GroomAttireOption.NO_OVERLAY)
        ) {
            val badgeText = buildString {
                if (config.brideAttire != BrideAttireOption.NO_OVERLAY) append(config.brideAttire.badgeFa)
                if (config.brideAttire != BrideAttireOption.NO_OVERLAY &&
                    config.groomAttire != GroomAttireOption.NO_OVERLAY
                ) append("  •  ")
                if (config.groomAttire != GroomAttireOption.NO_OVERLAY) append(config.groomAttire.badgeFa)
            }
            drawPillBadge(canvas, w * 0.5f, centerY + radius * 1.48f, w * 0.84f, badgeText, w / 1080f)
        }

        // 5. Sparkles & rose petals
        if (config.showSparkles) {
            drawSparklesAndPetals(canvas, w, h, config.scene)
        }

        // 6. Bottom Typography & Venue Watermark Card
        drawBottomTypographyCard(canvas, w, h, config)

        return bitmap
    }

    fun exportMontagePng(
        context: Context,
        config: WeddingMontageConfig,
        brideBitmap: Bitmap? = null,
        groomBitmap: Bitmap? = null,
        width: Int = DEFAULT_WIDTH,
        height: Int = DEFAULT_HEIGHT,
    ): File {
        val dir = File(context.filesDir, EXPORT_DIR_NAME).apply { mkdirs() }
        val file = File(dir, "wedding_${config.scene.id}_${System.currentTimeMillis()}.png")
        val rendered = renderMontageBitmap(config, brideBitmap, groomBitmap, width, height)
        FileOutputStream(file).use { out ->
            rendered.compress(Bitmap.CompressFormat.PNG, 100, out)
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

    private fun drawCarDepartureScene(canvas: Canvas, w: Float, h: Float) {
        val bg = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, h,
                intArrayOf(
                    Color.rgb(42, 30, 38),
                    Color.rgb(122, 72, 62),
                    Color.rgb(218, 169, 128),
                    Color.rgb(72, 54, 48),
                ),
                floatArrayOf(0f, 0.36f, 0.68f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w, h, bg)

        // Sunset boulevard glow
        val sunGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.5f, h * 0.62f, w * 0.62f,
                Color.argb(150, 255, 224, 178),
                Color.argb(0, 255, 224, 178),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(w * 0.5f, h * 0.62f, w * 0.62f, sunGlow)

        // Stylized luxury white bridal car silhouette near lower half
        val carBody = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(248, 244, 236) }
        val carShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(110, 20, 14, 12) }
        val carTopY = h * 0.61f
        canvas.drawOval(RectF(w * 0.10f, carTopY + h * 0.115f, w * 0.90f, carTopY + h * 0.165f), carShadow)

        // Car cabin
        val cabin = Path().apply {
            moveTo(w * 0.24f, carTopY + h * 0.055f)
            lineTo(w * 0.35f, carTopY - h * 0.025f)
            lineTo(w * 0.65f, carTopY - h * 0.025f)
            lineTo(w * 0.76f, carTopY + h * 0.055f)
            close()
        }
        canvas.drawPath(cabin, carBody)
        val glass = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(88, 72, 74) }
        val glassPath = Path().apply {
            moveTo(w * 0.28f, carTopY + h * 0.05f)
            lineTo(w * 0.37f, carTopY - h * 0.012f)
            lineTo(w * 0.63f, carTopY - h * 0.012f)
            lineTo(w * 0.72f, carTopY + h * 0.05f)
            close()
        }
        canvas.drawPath(glassPath, glass)

        // Car hood & body
        canvas.drawRoundRect(
            RectF(w * 0.12f, carTopY + h * 0.042f, w * 0.88f, carTopY + h * 0.135f),
            w * 0.05f, w * 0.05f, carBody,
        )
        // Gold ribbons
        val ribbon = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(214, 174, 114)
            strokeWidth = w * 0.014f
            style = Paint.Style.STROKE
        }
        canvas.drawLine(w * 0.5f, carTopY + h * 0.045f, w * 0.22f, carTopY + h * 0.12f, ribbon)
        canvas.drawLine(w * 0.5f, carTopY + h * 0.045f, w * 0.78f, carTopY + h * 0.12f, ribbon)
        // Floral bouquet on car hood
        drawMiniFlowerCluster(canvas, w * 0.5f, carTopY + h * 0.068f, w * 0.055f)
        // Wheels
        val wheel = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(34, 30, 28) }
        val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(220, 194, 152) }
        canvas.drawCircle(w * 0.25f, carTopY + h * 0.132f, w * 0.048f, wheel)
        canvas.drawCircle(w * 0.25f, carTopY + h * 0.132f, w * 0.025f, rim)
        canvas.drawCircle(w * 0.75f, carTopY + h * 0.132f, w * 0.048f, wheel)
        canvas.drawCircle(w * 0.75f, carTopY + h * 0.132f, w * 0.025f, rim)
    }

    private fun drawHallEntranceScene(canvas: Canvas, w: Float, h: Float) {
        val bg = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, h,
                intArrayOf(
                    Color.rgb(28, 22, 18),
                    Color.rgb(66, 46, 36),
                    Color.rgb(98, 66, 44),
                    Color.rgb(38, 24, 20),
                ),
                floatArrayOf(0f, 0.35f, 0.65f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w, h, bg)

        // Grand golden archway
        val archPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = w * 0.022f
            color = Color.argb(175, 224, 186, 122)
        }
        canvas.drawArc(RectF(w * 0.08f, h * 0.10f, w * 0.92f, h * 0.94f), 180f, 180f, false, archPaint)

        // Red/burgundy royal carpet converging up
        val carpet = Path().apply {
            moveTo(w * 0.34f, h * 0.56f)
            lineTo(w * 0.66f, h * 0.56f)
            lineTo(w * 0.94f, h)
            lineTo(w * 0.06f, h)
            close()
        }
        val carpetPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, h * 0.56f, 0f, h,
                Color.rgb(142, 34, 42),
                Color.rgb(86, 16, 22),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawPath(carpet, carpetPaint)

        // Cold sparkler fountains along entrance carpet
        listOf(w * 0.18f, w * 0.82f, w * 0.28f, w * 0.72f).forEachIndexed { i, fx ->
            val fy = if (i < 2) h * 0.74f else h * 0.64f
            val sparkGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    fx, fy - h * 0.06f, w * 0.13f,
                    Color.argb(200, 255, 238, 175),
                    Color.argb(0, 255, 200, 110),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawCircle(fx, fy - h * 0.06f, w * 0.13f, sparkGlow)
            val rayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(220, 255, 246, 210)
                strokeWidth = w * 0.004f
            }
            for (r in -3..3) {
                canvas.drawLine(fx, fy, fx + r * w * 0.018f, fy - h * (0.09f + (3 - kotlin.math.abs(r)) * 0.012f), rayPaint)
            }
        }

        // Stylized cheering guests silhouettes on left & right edges
        val guestPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(145, 22, 16, 14) }
        val guestXs = listOf(0.06f, 0.13f, 0.20f, 0.80f, 0.87f, 0.94f)
        guestXs.forEachIndexed { idx, gx ->
            val baseX = w * gx
            val baseY = h * (0.72f + (idx % 2) * 0.04f)
            canvas.drawCircle(baseX, baseY - h * 0.055f, w * 0.025f, guestPaint)
            canvas.drawRoundRect(
                RectF(baseX - w * 0.032f, baseY - h * 0.03f, baseX + w * 0.032f, baseY + h * 0.08f),
                w * 0.02f, w * 0.02f, guestPaint,
            )
            // Raised applauding arms
            val armPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(145, 22, 16, 14)
                strokeWidth = w * 0.014f
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawLine(baseX - w * 0.022f, baseY - h * 0.01f, baseX - w * 0.042f, baseY - h * 0.075f, armPaint)
            canvas.drawLine(baseX + w * 0.022f, baseY - h * 0.01f, baseX + w * 0.042f, baseY - h * 0.075f, armPaint)
        }
    }

    private fun drawDanceFloorScene(canvas: Canvas, w: Float, h: Float) {
        val bg = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, h,
                intArrayOf(
                    Color.rgb(22, 18, 28),
                    Color.rgb(58, 38, 48),
                    Color.rgb(92, 62, 54),
                    Color.rgb(26, 20, 26),
                ),
                floatArrayOf(0f, 0.38f, 0.68f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w, h, bg)

        // Overhead chandelier spotlights
        listOf(0.24f, 0.5f, 0.76f).forEach { sx ->
            val cone = Path().apply {
                moveTo(w * sx, 0f)
                lineTo(w * (sx - 0.16f), h * 0.72f)
                lineTo(w * (sx + 0.16f), h * 0.72f)
                close()
            }
            val conePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, h * 0.72f,
                    Color.argb(95, 255, 232, 185),
                    Color.argb(0, 255, 232, 185),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawPath(cone, conePaint)
        }

        // Illuminated circular dance floor & romantic dry-ice mist
        val floorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.5f, h * 0.72f, w * 0.45f,
                Color.argb(180, 250, 224, 174),
                Color.argb(25, 198, 152, 118),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawOval(RectF(w * 0.05f, h * 0.61f, w * 0.95f, h * 0.85f), floorPaint)

        val mistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(72, 255, 248, 240) }
        for (i in 0..7) {
            val mx = w * (0.12f + i * 0.11f)
            val my = h * (0.68f + (i % 3) * 0.03f)
            canvas.drawOval(RectF(mx - w * 0.13f, my - h * 0.035f, mx + w * 0.13f, my + h * 0.045f), mistPaint)
        }
    }

    private fun drawSofrehAghdScene(canvas: Canvas, w: Float, h: Float) {
        val bg = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, h,
                intArrayOf(
                    Color.rgb(248, 242, 232),
                    Color.rgb(236, 221, 198),
                    Color.rgb(214, 188, 154),
                    Color.rgb(164, 126, 90),
                ),
                floatArrayOf(0f, 0.35f, 0.72f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w, h, bg)

        // Arched Persian mirror behind couple
        val mirrorFrame = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(206, 168, 108)
            style = Paint.Style.STROKE
            strokeWidth = w * 0.028f
        }
        canvas.drawArc(RectF(w * 0.12f, h * 0.14f, w * 0.88f, h * 0.82f), 180f, 180f, false, mirrorFrame)

        val mirrorGlass = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, h * 0.14f, w, h * 0.65f,
                Color.argb(120, 255, 252, 245),
                Color.argb(60, 220, 200, 175),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawArc(RectF(w * 0.14f, h * 0.16f, w * 0.86f, h * 0.80f), 180f, 180f, true, mirrorGlass)

        // Twin royal candelabras
        listOf(w * 0.16f, w * 0.84f).forEach { cx ->
            val gold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(194, 150, 88)
                strokeWidth = w * 0.015f
            }
            canvas.drawLine(cx, h * 0.56f, cx, h * 0.74f, gold)
            canvas.drawOval(RectF(cx - w * 0.045f, h * 0.73f, cx + w * 0.045f, h * 0.76f), gold)
            val flame = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 212, 118) }
            canvas.drawOval(RectF(cx - w * 0.012f, h * 0.51f, cx + w * 0.012f, h * 0.56f), flame)
        }

        // White floral garlands at corners of sofreh
        drawMiniFlowerCluster(canvas, w * 0.24f, h * 0.72f, w * 0.075f)
        drawMiniFlowerCluster(canvas, w * 0.50f, h * 0.74f, w * 0.085f)
        drawMiniFlowerCluster(canvas, w * 0.76f, h * 0.72f, w * 0.075f)
    }

    private fun drawLuxuryFloralFrame(canvas: Canvas, w: Float, h: Float) {
        val outer = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(210, 214, 181, 138)
            style = Paint.Style.STROKE
            strokeWidth = w * 0.008f
        }
        val inner = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(150, 245, 226, 190)
            style = Paint.Style.STROKE
            strokeWidth = w * 0.003f
        }
        canvas.drawRoundRect(RectF(w * 0.035f, h * 0.028f, w * 0.965f, h * 0.972f), w * 0.03f, w * 0.03f, outer)
        canvas.drawRoundRect(RectF(w * 0.052f, h * 0.042f, w * 0.948f, h * 0.958f), w * 0.022f, w * 0.022f, inner)
        drawMiniFlowerCluster(canvas, w * 0.075f, h * 0.06f, w * 0.05f)
        drawMiniFlowerCluster(canvas, w * 0.925f, h * 0.06f, w * 0.05f)
    }

    private fun drawTopHeaderBanner(canvas: Canvas, w: Float, h: Float, title: String) {
        val unit = w / 1080f
        val rect = RectF(w * 0.17f, h * 0.075f, w * 0.83f, h * 0.132f)
        val pill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(185, 36, 26, 20) }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(220, 185, 132)
            style = Paint.Style.STROKE
            strokeWidth = 2.5f * unit
        }
        canvas.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, pill)
        canvas.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, stroke)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(248, 232, 202)
            textSize = 36f * unit
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(title, w * 0.5f, rect.centerY() + 12f * unit, textPaint)
    }

    private fun drawBrideAttireBase(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        attire: BrideAttireOption,
    ) {
        if (attire == BrideAttireOption.NO_OVERLAY) return
        val gownColor = when (attire) {
            BrideAttireOption.PRINCESS_GOWN -> Color.rgb(252, 248, 244)
            BrideAttireOption.MODERN_SLIM -> Color.rgb(244, 236, 228)
            BrideAttireOption.ROYAL_LACE -> Color.rgb(250, 242, 226)
            BrideAttireOption.NO_OVERLAY -> return
        }
        val path = Path().apply {
            moveTo(cx - r * 0.62f, cy + r * 0.52f)
            lineTo(cx + r * 0.62f, cy + r * 0.52f)
            lineTo(cx + r * 1.15f, cy + r * 1.55f)
            lineTo(cx - r * 1.15f, cy + r * 1.55f)
            close()
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = gownColor }
        canvas.drawPath(path, paint)

        val trim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(218, 184, 130)
            style = Paint.Style.STROKE
            strokeWidth = r * 0.03f
        }
        canvas.drawPath(path, trim)
    }

    private fun drawGroomAttireBase(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        attire: GroomAttireOption,
    ) {
        if (attire == GroomAttireOption.NO_OVERLAY) return
        val suitColor = when (attire) {
            GroomAttireOption.CLASSIC_TUXEDO -> Color.rgb(30, 30, 34)
            GroomAttireOption.DIPLOMAT_SUIT -> Color.rgb(34, 46, 68)
            GroomAttireOption.IVORY_ROYAL -> Color.rgb(236, 229, 214)
            GroomAttireOption.NO_OVERLAY -> return
        }
        val path = Path().apply {
            moveTo(cx - r * 0.65f, cy + r * 0.52f)
            lineTo(cx + r * 0.65f, cy + r * 0.52f)
            lineTo(cx + r * 0.92f, cy + r * 1.55f)
            lineTo(cx - r * 0.92f, cy + r * 1.55f)
            close()
        }
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = suitColor })

        // Shirt V-collar & bowtie
        val shirt = Path().apply {
            moveTo(cx - r * 0.24f, cy + r * 0.52f)
            lineTo(cx + r * 0.24f, cy + r * 0.52f)
            lineTo(cx, cy + r * 1.18f)
            close()
        }
        canvas.drawPath(shirt, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(252, 250, 246) })
        val tieColor = if (attire == GroomAttireOption.IVORY_ROYAL) Color.rgb(166, 94, 67) else Color.rgb(214, 178, 122)
        val tiePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tieColor }
        canvas.drawCircle(cx, cy + r * 0.88f, r * 0.055f, tiePaint)
        canvas.drawOval(RectF(cx - r * 0.16f, cy + r * 0.81f, cx - r * 0.02f, cy + r * 0.95f), tiePaint)
        canvas.drawOval(RectF(cx + r * 0.02f, cy + r * 0.81f, cx + r * 0.16f, cy + r * 0.95f), tiePaint)
    }

    private fun drawPortraitMedallion(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        source: Bitmap?,
        isBride: Boolean,
        borderColor: Int,
    ) {
        val clipPath = Path().apply {
            addCircle(cx, cy, radius, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clipPath)

        if (source != null) {
            val scale = maxOf(radius * 2f / source.width, radius * 2f / source.height)
            val drawW = source.width * scale
            val drawH = source.height * scale
            val dst = RectF(cx - drawW / 2f, cy - drawH / 2f, cx + drawW / 2f, cy + drawH / 2f)
            canvas.drawBitmap(source, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        } else {
            // Tasteful illustrated portrait placeholder so preview is instantly inviting
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    cx, cy - radius, cx, cy + radius,
                    if (isBride) Color.rgb(245, 226, 212) else Color.rgb(214, 218, 224),
                    if (isBride) Color.rgb(210, 174, 152) else Color.rgb(122, 132, 148),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(cx - radius, cy - radius, cx + radius, cy + radius, bg)
            val silhouette = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isBride) Color.rgb(156, 108, 92) else Color.rgb(54, 62, 76)
            }
            canvas.drawCircle(cx, cy - radius * 0.15f, radius * 0.28f, silhouette)
            canvas.drawOval(RectF(cx - radius * 0.52f, cy + radius * 0.20f, cx + radius * 0.52f, cy + radius * 1.15f), silhouette)
            val hint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = radius * 0.19f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText(if (isBride) "عکس عروس" else "عکس داماد", cx, cy + radius * 0.65f, hint)
        }
        canvas.restore()

        val outerRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderColor
            style = Paint.Style.STROKE
            strokeWidth = radius * 0.065f
        }
        val innerRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(200, 255, 248, 232)
            style = Paint.Style.STROKE
            strokeWidth = radius * 0.02f
        }
        canvas.drawCircle(cx, cy, radius, outerRing)
        canvas.drawCircle(cx, cy, radius * 0.94f, innerRing)
    }

    private fun drawMiniTiara(canvas: Canvas, cx: Float, bottomY: Float, width: Float) {
        val tiara = Path().apply {
            moveTo(cx - width * 0.5f, bottomY)
            lineTo(cx - width * 0.35f, bottomY - width * 0.28f)
            lineTo(cx - width * 0.16f, bottomY - width * 0.10f)
            lineTo(cx, bottomY - width * 0.44f)
            lineTo(cx + width * 0.16f, bottomY - width * 0.10f)
            lineTo(cx + width * 0.35f, bottomY - width * 0.28f)
            lineTo(cx + width * 0.5f, bottomY)
            close()
        }
        canvas.drawPath(tiara, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(245, 214, 134) })
        canvas.drawCircle(cx, bottomY - width * 0.44f, width * 0.055f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
    }

    private fun drawHeartEmblem(canvas: Canvas, cx: Float, cy: Float, size: Float) {
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(166, 70, 62) }
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(244, 218, 162)
            style = Paint.Style.STROKE
            strokeWidth = size * 0.12f
        }
        canvas.drawCircle(cx, cy, size, bg)
        canvas.drawCircle(cx, cy, size, border)

        val heart = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 240, 224)
            textSize = size * 1.15f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("♥", cx, cy + size * 0.38f, heart)
    }

    private fun drawPillBadge(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        maxWidth: Float,
        text: String,
        unit: Float,
    ) {
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(248, 232, 200)
            textSize = 25f * unit
            textAlign = Paint.Align.CENTER
        }
        val measured = (textPaint.measureText(text) + 64f * unit).coerceAtMost(maxWidth)
        val rect = RectF(cx - measured / 2f, cy - 28f * unit, cx + measured / 2f, cy + 28f * unit)
        canvas.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(185, 34, 26, 20)
        })
        canvas.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(214, 181, 138)
            style = Paint.Style.STROKE
            strokeWidth = 2f * unit
        })
        canvas.drawText(text, cx, rect.centerY() + 9f * unit, textPaint)
    }

    private fun drawBottomTypographyCard(
        canvas: Canvas,
        w: Float,
        h: Float,
        config: WeddingMontageConfig,
    ) {
        val unit = w / 1080f
        val rect = RectF(w * 0.065f, h * 0.785f, w * 0.935f, h * 0.945f)
        val cardBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(215, 28, 22, 18) }
        val cardBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(220, 186, 132)
            style = Paint.Style.STROKE
            strokeWidth = 3f * unit
        }
        canvas.drawRoundRect(rect, 36f * unit, 36f * unit, cardBg)
        canvas.drawRoundRect(rect, 36f * unit, 36f * unit, cardBorder)

        val namesPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(252, 232, 192)
            textSize = 52f * unit
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(config.sanitizedCoupleTitle, w * 0.5f, rect.top + 72f * unit, namesPaint)

        val captionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(236, 224, 206)
            textSize = 27f * unit
            textAlign = Paint.Align.CENTER
        }
        val caption = config.romanticCaption.trim().take(72)
        if (caption.isNotEmpty()) {
            canvas.drawText(caption, w * 0.5f, rect.top + 126f * unit, captionPaint)
        }

        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(214, 181, 138)
            textSize = 24f * unit
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val metaLine = listOf(config.weddingDate.trim(), config.venueOrMaisonWatermark.trim())
            .filter { it.isNotEmpty() }
            .joinToString("  •  ")
        if (metaLine.isNotEmpty()) {
            canvas.drawText(metaLine, w * 0.5f, rect.bottom - 28f * unit, metaPaint)
        }
    }

    private fun drawMiniFlowerCluster(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        val petalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(252, 240, 232) }
        val blushPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(236, 188, 178) }
        val leafPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(112, 128, 96) }
        for (i in 0..5) {
            val angle = i * (Math.PI / 3.0)
            val lx = cx + (cos(angle) * radius * 0.85f).toFloat()
            val ly = cy + (sin(angle) * radius * 0.85f).toFloat()
            canvas.drawCircle(lx, ly, radius * 0.28f, if (i % 2 == 0) leafPaint else blushPaint)
        }
        canvas.drawCircle(cx, cy, radius * 0.42f, petalPaint)
        canvas.drawCircle(cx, cy, radius * 0.16f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(228, 190, 118) })
    }

    private fun drawSparklesAndPetals(canvas: Canvas, w: Float, h: Float, scene: WeddingSceneType) {
        val sparkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(195, 255, 238, 192) }
        val petalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (scene == WeddingSceneType.SOFREH_AGHD) {
                Color.argb(175, 255, 246, 236)
            } else {
                Color.argb(165, 232, 168, 160)
            }
        }
        val positions = listOf(
            0.12f to 0.20f, 0.22f to 0.16f, 0.86f to 0.18f, 0.78f to 0.26f,
            0.09f to 0.42f, 0.91f to 0.44f, 0.15f to 0.62f, 0.84f to 0.60f,
            0.50f to 0.19f, 0.42f to 0.26f, 0.59f to 0.24f, 0.31f to 0.69f,
        )
        positions.forEachIndexed { idx, (px, py) ->
            val x = w * px
            val y = h * py
            if (idx % 2 == 0) {
                val r = w * 0.008f
                canvas.drawCircle(x, y, r, sparkPaint)
                canvas.drawCircle(x, y, r * 2.1f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(65, 255, 238, 192)
                })
            } else {
                canvas.drawOval(RectF(x - w * 0.011f, y - w * 0.006f, x + w * 0.011f, y + w * 0.006f), petalPaint)
            }
        }
    }
}
