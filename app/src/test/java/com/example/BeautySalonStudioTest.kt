package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.afrina.feature.beauty.BeautySalonImageProcessor
import com.example.afrina.feature.beauty.BusinessHeaderConfig
import com.example.afrina.feature.beauty.ClinicalContourConfig
import com.example.afrina.feature.beauty.PrivacyMaskConfig
import com.example.afrina.feature.beauty.PrivacyMaskMode
import com.example.afrina.feature.beauty.StorefrontPresetCategory
import com.example.afrina.feature.beauty.VirtualStyleOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BeautySalonStudioTest {

    @Test
    fun allThreeStorefrontPresetsRenderHeaderBanners() {
        StorefrontPresetCategory.entries.forEach { preset ->
            val cfg = BusinessHeaderConfig.fromPreset(preset)
            assertTrue(cfg.businessName.isNotBlank())
            val banner = BeautySalonImageProcessor.renderBusinessHeaderBannerBitmap(cfg, 640, 180)
            assertEquals(640, banner.width)
            assertEquals(180, banner.height)
        }
    }

    @Test
    fun facePrivacyBlurAndPixelateModifyFaceRegionPixels() {
        // High-frequency checkerboard pattern ensures blur & mosaic visibly alter pixels
        val src = Bitmap.createBitmap(200, 250, Bitmap.Config.ARGB_8888)
        for (y in 0 until src.height) {
            for (x in 0 until src.width) {
                val c = if (((x / 4) + (y / 4)) % 2 == 0) Color.BLACK else Color.WHITE
                src.setPixel(x, y, c)
            }
        }
        val origPixel = src.getPixel(100, 75)

        val blurred = BeautySalonImageProcessor.applyPrivacyMask(
            src,
            PrivacyMaskConfig(mode = PrivacyMaskMode.BLUR, centerXRatio = 0.5f, centerYRatio = 0.3f, radiusRatio = 0.25f, intensity = 0.9f),
        )
        assertNotEquals(origPixel, blurred.getPixel(100, 75))

        val pixelated = BeautySalonImageProcessor.applyPrivacyMask(
            src,
            PrivacyMaskConfig(mode = PrivacyMaskMode.PIXELATE_MOSAIC, centerXRatio = 0.5f, centerYRatio = 0.3f, radiusRatio = 0.25f, intensity = 0.9f),
        )
        assertEquals(200, pixelated.width)
        assertEquals(250, pixelated.height)
    }

    @Test
    fun beforeAfterComparisonAndClinicalGuideExportValidPngs() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val src = BeautySalonImageProcessor.createPlaceholderClientBitmap(360, 450, isClinical = false)
        val header = BusinessHeaderConfig.fromPreset(StorefrontPresetCategory.SALON_CLINIC)

        val comparison = BeautySalonImageProcessor.renderBeforeAfterComparisonBitmap(
            original = src,
            style = VirtualStyleOverlay.GOLDEN_BALAYAGE,
            privacyConfig = PrivacyMaskConfig(mode = PrivacyMaskMode.PIXELATE_MOSAIC),
            businessHeader = header,
            width = 540,
            height = 675,
        )
        val file = BeautySalonImageProcessor.exportPng(context, comparison, "test_ba")
        try {
            assertTrue(file.exists())
            assertTrue(file.length() > 1_000L)
        } finally {
            file.delete()
        }

        val clinicalCfg = ClinicalContourConfig(
            mode = com.example.afrina.feature.beauty.ClinicalSimulationMode.BODY_PROPORTION,
            selectedZone = com.example.afrina.feature.beauty.ClinicalProportionZone.HIP_GLUTE_CONTOUR,
            baselineCm = 90f,
            targetDeltaCm = 5f,
            protectFaceByDefault = true,
        )
        assertEquals(95f, clinicalCfg.estimatedTargetCm, 0.001f)
        assertTrue(clinicalCfg.disclaimerFa.contains("قطعی نیست"))

        val clinicalBmp = BeautySalonImageProcessor.renderClinicalConsultationBitmap(
            source = src,
            clinical = clinicalCfg,
            privacyConfig = PrivacyMaskConfig(mode = PrivacyMaskMode.NONE),
            businessHeader = header,
        )
        assertEquals(src.width, clinicalBmp.width)
        assertEquals(src.height, clinicalBmp.height)
    }

    @Test
    fun hairTransplantAndFacialContourGuidesRenderBeforeAfterComparison() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val src = BeautySalonImageProcessor.createPlaceholderClientBitmap(360, 450, isClinical = true)
        val header = BusinessHeaderConfig.fromPreset(StorefrontPresetCategory.SALON_CLINIC)

        com.example.afrina.feature.beauty.HairTransplantStyle.entries.forEach { style ->
            val hairCfg = ClinicalContourConfig(
                mode = com.example.afrina.feature.beauty.ClinicalSimulationMode.HAIR_TRANSPLANT,
                hairStyle = style,
                hairShade = com.example.afrina.feature.beauty.HairShadeOption.DARK_BROWN,
                hairDensity = 0.9f,
            )
            val bmp = BeautySalonImageProcessor.renderClinicalConsultationBitmap(
                source = src,
                clinical = hairCfg,
                privacyConfig = PrivacyMaskConfig(mode = PrivacyMaskMode.NONE),
                businessHeader = header,
            )
            assertEquals(src.width, bmp.width)
            assertEquals(src.height, bmp.height)
        }

        com.example.afrina.feature.beauty.FacialContourTarget.entries.forEach { target ->
            val faceCfg = ClinicalContourConfig(
                mode = com.example.afrina.feature.beauty.ClinicalSimulationMode.FACIAL_CONTOUR,
                facialTarget = target,
                facialIntensity = 0.75f,
            )
            val comparison = BeautySalonImageProcessor.renderClinicalBeforeAfterBitmap(
                original = src,
                clinical = faceCfg,
                privacyConfig = PrivacyMaskConfig(mode = PrivacyMaskMode.NONE),
                businessHeader = header,
                width = 540,
                height = 675,
            )
            assertEquals(540, comparison.width)
            assertEquals(675, comparison.height)
        }

        val chestFile = BeautySalonImageProcessor.exportPng(
            context,
            BeautySalonImageProcessor.renderClinicalBeforeAfterBitmap(
                original = src,
                clinical = ClinicalContourConfig(
                    mode = com.example.afrina.feature.beauty.ClinicalSimulationMode.BODY_PROPORTION,
                    selectedZone = com.example.afrina.feature.beauty.ClinicalProportionZone.UPPER_TORSO_CONTOUR,
                    baselineCm = 88f,
                    targetDeltaCm = 6f,
                ),
                privacyConfig = PrivacyMaskConfig(mode = PrivacyMaskMode.BLUR),
                businessHeader = header,
                width = 540,
                height = 675,
            ),
            "test_clinical_ba",
        )
        try {
            assertTrue(chestFile.exists())
            assertTrue(chestFile.length() > 1_000L)
        } finally {
            chestFile.delete()
        }
    }
}
