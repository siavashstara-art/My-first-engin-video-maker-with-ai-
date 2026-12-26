package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.afrina.feature.wedding.BrideAttireOption
import com.example.afrina.feature.wedding.GroomAttireOption
import com.example.afrina.feature.wedding.WeddingMontageConfig
import com.example.afrina.feature.wedding.WeddingMontageExporter
import com.example.afrina.feature.wedding.WeddingSceneType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WeddingMontageStudioTest {

    @Test
    fun allFourWeddingScenesRenderValidBitmaps() {
        val brideBmp = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(235, 195, 175))
        }
        val groomBmp = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(80, 95, 120))
        }

        WeddingSceneType.entries.forEach { scene ->
            val config = WeddingMontageConfig(
                scene = scene,
                brideAttire = BrideAttireOption.PRINCESS_GOWN,
                groomAttire = GroomAttireOption.CLASSIC_TUXEDO,
                brideName = "مریم",
                groomName = "علی",
                weddingDate = "۱۴۰۵/۰۹/۱۰",
                venueOrMaisonWatermark = "تالار مجلل بهار",
            )
            val rendered = WeddingMontageExporter.renderMontageBitmap(
                config = config,
                brideBitmap = brideBmp,
                groomBitmap = groomBmp,
                width = 480,
                height = 600,
            )
            assertEquals(480, rendered.width)
            assertEquals(600, rendered.height)
            assertEquals("مریم  ♥  علی", config.sanitizedCoupleTitle)
        }
    }

    @Test
    fun exportMontagePngWritesNonEmptyFile() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val config = WeddingMontageConfig(
            scene = WeddingSceneType.CAR_DEPARTURE,
            brideName = "نگار",
            groomName = "رضا",
        )
        val file = WeddingMontageExporter.exportMontagePng(
            context = context,
            config = config,
            width = 360,
            height = 450,
        )
        try {
            assertTrue(file.exists())
            assertTrue(file.length() > 1_000L)
            assertTrue(file.name.endsWith(".png"))
        } finally {
            file.delete()
        }
    }

    @Test
    fun configClampsScaleAndSpacingSafely() {
        val extreme = WeddingMontageConfig(portraitScale = 5.0f, coupleSpacing = 0.01f)
        assertEquals(1.25f, extreme.sanitizedScale(), 0.001f)
        assertEquals(0.14f, extreme.sanitizedSpacing(), 0.001f)
    }
}
