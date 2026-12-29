package com.example.afrina.feature.livecall

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import com.example.afrina.core.model.AfrinaPersona
import kotlin.math.min
import kotlin.math.sin

/**
 * 60fps real-time expressive AI presenter canvas for the Live Video Call & Lip-Sync Studio.
 * Works 100% offline with zero network dependency:
 * - Articulated breathing shoulders & torso
 * - Head nod & emotional head tilt
 * - Expressive eyes with periodic blinking & eyebrow emotion curves
 * - Viseme-driven mouth & lips (jaw open, lip rounding, teeth reveal, bilabial close)
 * - Studio bokeh backdrop & live reactive audio halo rings
 */
@Composable
fun LiveCallAvatarCanvas(
    persona: AfrinaPersona,
    pose: AvatarPoseFrame,
    backdrop: StudioBackdropPreset,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val unit = min(w, h) / 400f

        // 1. Studio Backdrop Gradient
        drawBackdrop(backdrop, w, h, pose.audioLevel, unit)

        val cx = w * 0.50f
        val baseHeadY = h * 0.37f - pose.breathingLift * 5f * unit
        val headRadius = min(w, h) * 0.205f

        val isMale = persona == AfrinaPersona.RADIN
        val hairColor = when (persona) {
            AfrinaPersona.NAFAS -> Color(0xFF3A241A)
            AfrinaPersona.AVA -> Color(0xFF6B3E26)
            AfrinaPersona.RADIN -> Color(0xFF231B18)
            else -> Color(0xFF3E2A20)
        }
        val skinBase = when (persona) {
            AfrinaPersona.NAFAS -> Color(0xFFECBEA0)
            AfrinaPersona.AVA -> Color(0xFFF2CBB0)
            AfrinaPersona.RADIN -> Color(0xFFDDA885)
            else -> Color(0xFFEBC0A2)
        }
        val skinShade = when (persona) {
            AfrinaPersona.NAFAS -> Color(0xFFD49D7E)
            AfrinaPersona.AVA -> Color(0xFFDCAB8D)
            AfrinaPersona.RADIN -> Color(0xFFC18A66)
            else -> Color(0xFFD19B7C)
        }
        val outfitColor = when (persona) {
            AfrinaPersona.NAFAS -> Color(0xFF8C4C36)
            AfrinaPersona.AVA -> Color(0xFF626E55)
            AfrinaPersona.RADIN -> Color(0xFF2F343C)
            else -> Color(0xFF6F4D3D)
        }
        val lipColor = if (isMale) Color(0xFFBC7468) else Color(0xFFC45B59)
        val accentGold = Color(0xFFD6B58A)

        // 2. Reactive Voice Halo behind speaker
        val haloRadius = headRadius * (1.35f + pose.audioLevel * 0.42f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    accentGold.copy(alpha = 0.22f + pose.audioLevel * 0.28f),
                    Color.Transparent,
                ),
                center = Offset(cx, baseHeadY),
                radius = haloRadius,
            ),
            radius = haloRadius,
            center = Offset(cx, baseHeadY),
        )

        // 3. Breathing Shoulders & Blazer/Attire
        val shoulderTopY = baseHeadY + headRadius * 1.15f + pose.breathingLift * 3f * unit
        val torsoPath = Path().apply {
            moveTo(cx - headRadius * 1.75f, h + 10f)
            quadraticTo(cx - headRadius * 1.55f, shoulderTopY, cx - headRadius * 0.48f, shoulderTopY - headRadius * 0.12f)
            lineTo(cx + headRadius * 0.48f, shoulderTopY - headRadius * 0.12f)
            quadraticTo(cx + headRadius * 1.55f, shoulderTopY, cx + headRadius * 1.75f, h + 10f)
            close()
        }
        drawPath(torsoPath, color = outfitColor)
        // Neckline collar
        val collar = Path().apply {
            moveTo(cx - headRadius * 0.36f, shoulderTopY - headRadius * 0.14f)
            lineTo(cx, shoulderTopY + headRadius * 0.56f)
            lineTo(cx + headRadius * 0.36f, shoulderTopY - headRadius * 0.14f)
            close()
        }
        drawPath(collar, color = if (isMale) Color(0xFFF3EFE8) else skinBase.copy(alpha = 0.94f))
        // Subtle blazer lapels
        drawLine(
            color = accentGold.copy(alpha = 0.55f),
            start = Offset(cx - headRadius * 0.36f, shoulderTopY - headRadius * 0.12f),
            end = Offset(cx, shoulderTopY + headRadius * 0.56f),
            strokeWidth = 3f * unit,
        )
        drawLine(
            color = accentGold.copy(alpha = 0.55f),
            start = Offset(cx + headRadius * 0.36f, shoulderTopY - headRadius * 0.12f),
            end = Offset(cx, shoulderTopY + headRadius * 0.56f),
            strokeWidth = 3f * unit,
        )

        // 4. Neck
        drawRoundRect(
            color = skinShade,
            topLeft = Offset(cx - headRadius * 0.25f, baseHeadY + headRadius * 0.62f),
            size = Size(headRadius * 0.50f, headRadius * 0.72f),
            cornerRadius = CornerRadius(18f * unit, 18f * unit),
        )

        // 5. Articulated Head & Facial Features (coordinated nod + tilt)
        withTransform({
            translate(left = 0f, top = pose.headNodDeg * 1.2f * unit)
            rotate(degrees = pose.headTiltDeg, pivot = Offset(cx, baseHeadY + headRadius * 0.55f))
        }) {
            // Back Hair volume
            if (!isMale) {
                drawOval(
                    color = hairColor,
                    topLeft = Offset(cx - headRadius * 1.12f, baseHeadY - headRadius * 1.06f),
                    size = Size(headRadius * 2.24f, headRadius * 2.48f),
                )
            } else {
                drawOval(
                    color = hairColor,
                    topLeft = Offset(cx - headRadius * 0.98f, baseHeadY - headRadius * 1.08f),
                    size = Size(headRadius * 1.96f, headRadius * 1.45f),
                )
            }

            // Ears
            drawOval(
                color = skinShade,
                topLeft = Offset(cx - headRadius * 0.96f, baseHeadY - headRadius * 0.08f),
                size = Size(headRadius * 0.22f, headRadius * 0.40f),
            )
            drawOval(
                color = skinShade,
                topLeft = Offset(cx + headRadius * 0.74f, baseHeadY - headRadius * 0.08f),
                size = Size(headRadius * 0.22f, headRadius * 0.40f),
            )
            if (!isMale) {
                // Delicate gold earrings
                drawCircle(accentGold, radius = 5f * unit, center = Offset(cx - headRadius * 0.85f, baseHeadY + headRadius * 0.32f))
                drawCircle(accentGold, radius = 5f * unit, center = Offset(cx + headRadius * 0.85f, baseHeadY + headRadius * 0.32f))
            }

            // Face Oval with soft warm contour shading
            drawOval(
                brush = Brush.verticalGradient(
                    colors = listOf(skinBase, skinShade),
                    startY = baseHeadY - headRadius * 0.9f,
                    endY = baseHeadY + headRadius * 1.0f,
                ),
                topLeft = Offset(cx - headRadius * 0.83f, baseHeadY - headRadius * 0.94f),
                size = Size(headRadius * 1.66f, headRadius * 1.95f),
            )

            // Front Hair fringe
            val fringePath = Path().apply {
                moveTo(cx - headRadius * 0.86f, baseHeadY - headRadius * 0.22f)
                quadraticTo(cx - headRadius * 0.78f, baseHeadY - headRadius * 1.08f, cx, baseHeadY - headRadius * 0.98f)
                quadraticTo(cx + headRadius * 0.82f, baseHeadY - headRadius * 1.08f, cx + headRadius * 0.86f, baseHeadY - headRadius * 0.22f)
                quadraticTo(cx + headRadius * 0.35f, baseHeadY - headRadius * 0.68f, cx, baseHeadY - headRadius * 0.56f)
                quadraticTo(cx - headRadius * 0.35f, baseHeadY - headRadius * 0.68f, cx - headRadius * 0.86f, baseHeadY - headRadius * 0.22f)
                close()
            }
            drawPath(fringePath, color = hairColor)

            // Warm Cheek Blush
            val blushColor = Color(0xFFD97E78).copy(alpha = if (isMale) 0.10f else 0.24f + pose.smileAmount * 0.08f)
            drawCircle(blushColor, radius = headRadius * 0.24f, center = Offset(cx - headRadius * 0.44f, baseHeadY + headRadius * 0.22f))
            drawCircle(blushColor, radius = headRadius * 0.24f, center = Offset(cx + headRadius * 0.44f, baseHeadY + headRadius * 0.22f))

            // Eyes (smooth blink & glint)
            val eyeY = baseHeadY - headRadius * 0.05f
            val eyeOffsetX = headRadius * 0.34f
            drawEye(cx - eyeOffsetX, eyeY, headRadius * 0.16f, pose.blinkAmount, hairColor, unit)
            drawEye(cx + eyeOffsetX, eyeY, headRadius * 0.16f, pose.blinkAmount, hairColor, unit)

            // Expressive Eyebrows
            val browLiftPx = pose.eyebrowRaise * 14f * unit
            val browY = eyeY - headRadius * 0.24f - browLiftPx
            val browStroke = Stroke(width = (if (isMale) 7f else 4.5f) * unit, cap = StrokeCap.Round)
            val leftBrow = Path().apply {
                moveTo(cx - eyeOffsetX - headRadius * 0.18f, browY + 3f * unit)
                quadraticTo(cx - eyeOffsetX, browY - 7f * unit, cx - eyeOffsetX + headRadius * 0.17f, browY + 1f * unit)
            }
            val rightBrow = Path().apply {
                moveTo(cx + eyeOffsetX - headRadius * 0.17f, browY + 1f * unit)
                quadraticTo(cx + eyeOffsetX, browY - 7f * unit, cx + eyeOffsetX + headRadius * 0.18f, browY + 3f * unit)
            }
            drawPath(leftBrow, color = hairColor, style = browStroke)
            drawPath(rightBrow, color = hairColor, style = browStroke)

            // Subtle Sculpted Nose
            val nosePath = Path().apply {
                moveTo(cx, baseHeadY - headRadius * 0.02f)
                quadraticTo(cx - headRadius * 0.08f, baseHeadY + headRadius * 0.28f, cx, baseHeadY + headRadius * 0.30f)
                quadraticTo(cx + headRadius * 0.09f, baseHeadY + headRadius * 0.31f, cx + headRadius * 0.08f, baseHeadY + headRadius * 0.23f)
            }
            drawPath(nosePath, color = skinShade, style = Stroke(width = 3.2f * unit, cap = StrokeCap.Round))

            // 6. Viseme-Driven Real-Time Mouth & Lips
            drawVisemeMouth(
                cx = cx,
                cy = baseHeadY + headRadius * 0.56f,
                headRadius = headRadius,
                pose = pose,
                lipColor = lipColor,
                unit = unit,
            )
        }

        // 7. Live Symmetric Audio Visualizer Bars at bottom of stage
        drawAudioVisualizerBars(w, h, pose.audioLevel, accentGold, unit)
    }
}

private fun DrawScope.drawBackdrop(
    backdrop: StudioBackdropPreset,
    w: Float,
    h: Float,
    audioLevel: Float,
    unit: Float,
) {
    val colors = when (backdrop) {
        StudioBackdropPreset.WARM_STUDIO -> listOf(Color(0xFF2B211B), Color(0xFF5A3B2D), Color(0xFF201915))
        StudioBackdropPreset.SALON_LUXE -> listOf(Color(0xFF332026), Color(0xFF7B4A4A), Color(0xFF23181B))
        StudioBackdropPreset.ROYAL_STAGE -> listOf(Color(0xFF241E14), Color(0xFF6B532F), Color(0xFF1A1510))
        StudioBackdropPreset.SOFT_SAGE -> listOf(Color(0xFF212922), Color(0xFF4D5D49), Color(0xFF171D18))
    }
    drawRect(
        brush = Brush.verticalGradient(colors = colors, startY = 0f, endY = h),
        size = Size(w, h),
    )
    // Soft bokeh circles
    val bokehColor = Color(0xFFF6DFB8).copy(alpha = 0.09f + audioLevel * 0.08f)
    drawCircle(bokehColor, radius = 64f * unit, center = Offset(w * 0.14f, h * 0.18f))
    drawCircle(bokehColor, radius = 48f * unit, center = Offset(w * 0.86f, h * 0.24f))
    drawCircle(bokehColor, radius = 78f * unit, center = Offset(w * 0.82f, h * 0.66f))
    drawCircle(bokehColor, radius = 42f * unit, center = Offset(w * 0.18f, h * 0.58f))
}

private fun DrawScope.drawEye(
    cx: Float,
    cy: Float,
    radius: Float,
    blinkAmount: Float,
    lashColor: Color,
    unit: Float,
) {
    val openFactor = (1f - blinkAmount).coerceIn(0.06f, 1f)
    val eyeH = radius * 1.15f * openFactor
    val eyeW = radius * 2.0f

    if (openFactor < 0.22f) {
        drawLine(
            color = lashColor,
            start = Offset(cx - eyeW * 0.5f, cy),
            end = Offset(cx + eyeW * 0.5f, cy + 2f * unit),
            strokeWidth = 4.2f * unit,
            cap = StrokeCap.Round,
        )
        return
    }

    drawOval(
        color = Color(0xFFFAF6F0),
        topLeft = Offset(cx - eyeW / 2f, cy - eyeH / 2f),
        size = Size(eyeW, eyeH),
    )
    val irisR = radius * 0.58f * openFactor.coerceAtLeast(0.45f)
    drawCircle(color = Color(0xFF4A3123), radius = irisR, center = Offset(cx, cy))
    drawCircle(color = Color(0xFF1A1412), radius = irisR * 0.54f, center = Offset(cx, cy))
    // Specular catchlight glint
    drawCircle(color = Color.White.copy(alpha = 0.90f), radius = irisR * 0.24f, center = Offset(cx - irisR * 0.30f, cy - irisR * 0.30f))
    // Upper eyelid lash arc
    drawArc(
        color = lashColor,
        startAngle = 190f,
        sweepAngle = 160f,
        useCenter = false,
        topLeft = Offset(cx - eyeW / 2f, cy - eyeH / 2f),
        size = Size(eyeW, eyeH),
        style = Stroke(width = 4.5f * unit, cap = StrokeCap.Round),
    )
}

private fun DrawScope.drawVisemeMouth(
    cx: Float,
    cy: Float,
    headRadius: Float,
    pose: AvatarPoseFrame,
    lipColor: Color,
    unit: Float,
) {
    val halfW = headRadius * (0.20f + pose.lipWidth * 0.22f) * (1f - pose.lipRound * 0.28f)
    val openH = headRadius * (0.02f + pose.jawOpen * 0.22f)
    val smileLift = pose.smileAmount * 9f * unit

    // Closed bilabial lip line (M/B/P)
    if (pose.jawOpen < 0.06f) {
        val line = Path().apply {
            moveTo(cx - halfW, cy - smileLift)
            quadraticTo(cx, cy + 5f * unit, cx + halfW, cy - smileLift)
        }
        drawPath(line, color = lipColor, style = Stroke(width = 7f * unit, cap = StrokeCap.Round))
        return
    }

    // Inner mouth cavity
    val cavityRect = Rect(cx - halfW * 0.92f, cy - openH * 0.5f, cx + halfW * 0.92f, cy + openH * 0.65f)
    drawOval(
        color = Color(0xFF471A1A),
        topLeft = cavityRect.topLeft,
        size = cavityRect.size,
    )

    // Upper teeth reveal
    if (pose.teethVisible > 0.15f && openH > 4f * unit) {
        val teethH = (openH * 0.34f * pose.teethVisible).coerceAtLeast(2f * unit)
        drawRoundRect(
            color = Color(0xFFFAF5EC),
            topLeft = Offset(cx - halfW * 0.62f, cavityRect.top + 1.5f * unit),
            size = Size(halfW * 1.24f, teethH),
            cornerRadius = CornerRadius(4f * unit, 4f * unit),
        )
    }

    // Subtle tongue tint on wide open vowels
    if (pose.jawOpen > 0.5f) {
        drawOval(
            color = Color(0xFFC25C5D),
            topLeft = Offset(cx - halfW * 0.45f, cavityRect.bottom - openH * 0.38f),
            size = Size(halfW * 0.90f, openH * 0.36f),
        )
    }

    // Upper & lower sculpted lip contour
    val lipStroke = Stroke(width = 5.5f * unit, cap = StrokeCap.Round)
    val upperLip = Path().apply {
        moveTo(cx - halfW, cy - smileLift * 0.6f)
        quadraticTo(cx - halfW * 0.4f, cavityRect.top - 5f * unit, cx, cavityRect.top - 1f * unit)
        quadraticTo(cx + halfW * 0.4f, cavityRect.top - 5f * unit, cx + halfW, cy - smileLift * 0.6f)
    }
    val lowerLip = Path().apply {
        moveTo(cx - halfW, cy - smileLift * 0.6f)
        quadraticTo(cx, cavityRect.bottom + 8f * unit, cx + halfW, cy - smileLift * 0.6f)
    }
    drawPath(upperLip, color = lipColor, style = lipStroke)
    drawPath(lowerLip, color = lipColor, style = lipStroke)
}

private fun DrawScope.drawAudioVisualizerBars(
    w: Float,
    h: Float,
    audioLevel: Float,
    color: Color,
    unit: Float,
) {
    val barCount = 18
    val spacing = (w * 0.56f) / barCount
    val startX = w * 0.22f
    val baseY = h * 0.92f
    for (i in 0 until barCount) {
        val wave = ((sin(i * 0.7f + audioLevel * 12f) + 1f) * 0.5f)
        val barH = (4f + audioLevel * 32f * wave) * unit
        drawRoundRect(
            color = color.copy(alpha = 0.35f + audioLevel * 0.55f),
            topLeft = Offset(startX + i * spacing, baseY - barH),
            size = Size(spacing * 0.52f, barH),
            cornerRadius = CornerRadius(4f * unit, 4f * unit),
        )
    }
}
