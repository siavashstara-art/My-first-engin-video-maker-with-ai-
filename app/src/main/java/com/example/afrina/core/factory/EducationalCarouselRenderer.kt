package com.example.afrina.core.factory

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

data class CarouselSlideArtifact(
    val slideNumber: Int,
    val title: String,
    val bodyFa: String,
    val filePath: String,
    val fileUriString: String,
    val shareUriString: String?,
)

data class CarouselSlidesBundle(
    val jobId: String,
    val jobTitle: String,
    val slides: List<CarouselSlideArtifact>,
    val captionAndHashtagsFa: String,
)

/**
 * Renders 1080x1350 (4:5 Instagram/Social Carousel) PNG educational & promotional slides
 * from any ContentFactoryJob so educational content and ad campaigns produce ready-to-share PNG slides.
 */
object EducationalCarouselRenderer {

    fun renderSlidesForJob(
        context: Context,
        job: ContentFactoryJob,
        widthPx: Int = 1080,
        heightPx: Int = 1350,
    ): Result<CarouselSlidesBundle> = runCatching {
        val script = job.scriptPlan
            ?: throw IllegalStateException("این پروژه هنوز سناریویی برای ساخت اسلاید ندارد.")
        val slidesDir = File(context.filesDir, "afrina_carousels/${job.jobId}").apply { mkdirs() }

        val slideSpecs = mutableListOf<Triple<String, String, String>>()
        // Slide 1: Cover Hook
        slideSpecs += Triple(
            "اسلاید ۱ • قلاب و عنوان",
            job.title,
            "${script.contentConcept}\n\n${script.centralMessage}",
        )
        // Slides 2..N: Educational / Ad Scenes
        script.scenes.forEachIndexed { idx, scene ->
            slideSpecs += Triple(
                "اسلاید ${idx + 2} • ${scene.sceneTitle}",
                scene.sceneTitle,
                "${scene.narrationLineFa}\n\nنکته بصری: ${scene.visualDirection}",
            )
        }
        // Final CTA slide
        val adaptation = script.platformAdaptations[job.targetPlatform]
        val hashtags = adaptation?.hashtags?.take(6)?.joinToString(" ").orEmpty()
        slideSpecs += Triple(
            "اسلاید پایانی • فراخوان (CTA)",
            "قدم بعدی و اقدام",
            "${script.callToActionFa}\n\n$hashtags",
        )

        val palettes = listOf(
            intArrayOf(Color.rgb(22, 24, 34), Color.rgb(66, 38, 30), Color.rgb(232, 134, 82)),
            intArrayOf(Color.rgb(18, 28, 36), Color.rgb(34, 64, 78), Color.rgb(118, 198, 174)),
            intArrayOf(Color.rgb(26, 22, 34), Color.rgb(64, 42, 74), Color.rgb(220, 175, 110)),
            intArrayOf(Color.rgb(20, 29, 24), Color.rgb(45, 72, 54), Color.rgb(154, 210, 148)),
        )

        val artifacts = slideSpecs.mapIndexed { idx, (badge, title, body) ->
            val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val pal = palettes[idx % palettes.size]
            drawSlide(
                canvas = canvas,
                w = widthPx.toFloat(),
                h = heightPx.toFloat(),
                bgStart = pal[0],
                bgEnd = pal[1],
                accent = pal[2],
                badge = "$badge • ${idx + 1}/${slideSpecs.size}",
                title = title,
                body = body,
                footer = "${job.deliverableType.displayNameFa} • AFRINA NAFAS STUDIO",
            )
            val outFile = File(slidesDir, "carousel_slide_${idx + 1}.png")
            FileOutputStream(outFile).use { fos ->
                check(bmp.compress(Bitmap.CompressFormat.PNG, 95, fos)) {
                    "Failed to encode carousel slide ${idx + 1}"
                }
            }
            bmp.recycle()

            val shareUri = runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile).toString()
            }.getOrNull()

            CarouselSlideArtifact(
                slideNumber = idx + 1,
                title = title,
                bodyFa = body,
                filePath = outFile.absolutePath,
                fileUriString = Uri.fromFile(outFile).toString(),
                shareUriString = shareUri,
            )
        }

        val fullCaption = buildString {
            appendLine(job.title)
            appendLine()
            appendLine(adaptation?.captionOrDescription ?: script.centralMessage)
            if (hashtags.isNotBlank()) {
                appendLine()
                appendLine(hashtags)
            }
        }.trim()

        CarouselSlidesBundle(
            jobId = job.jobId,
            jobTitle = job.title,
            slides = artifacts,
            captionAndHashtagsFa = fullCaption,
        )
    }

    private fun drawSlide(
        canvas: Canvas,
        w: Float,
        h: Float,
        bgStart: Int,
        bgEnd: Int,
        accent: Int,
        badge: String,
        title: String,
        body: String,
        footer: String,
    ) {
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w, h, bgStart, bgEnd, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 5f
            color = accent
            alpha = 200
        }
        canvas.drawRoundRect(RectF(36f, 36f, w - 36f, h - 36f), 32f, 32f, borderPaint)

        val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            alpha = 230
        }
        canvas.drawRoundRect(RectF(80f, 84f, w - 80f, 152f), 26f, 26f, badgeBg)

        val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(18, 18, 24)
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(badge, w * 0.5f, 128f, badgePaint)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 54f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.save()
        canvas.translate(80f, 230f)
        StaticLayout.Builder
            .obtain(title, 0, title.length, titlePaint, (w - 160f).toInt())
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .build()
            .draw(canvas)
        canvas.restore()

        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(170, 12, 14, 20)
        }
        canvas.drawRoundRect(RectF(72f, 430f, w - 72f, h - 180f), 28f, 28f, cardPaint)

        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(240, 236, 230)
            textSize = 38f
        }
        canvas.save()
        canvas.translate(108f, 485f)
        StaticLayout.Builder
            .obtain(body, 0, body.length, bodyPaint, (w - 216f).toInt())
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .build()
            .draw(canvas)
        canvas.restore()

        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textSize = 26f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(footer, w * 0.5f, h - 92f, footerPaint)
    }
}
