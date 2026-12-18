package com.topgames.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ═══════════════════════════════════════════════════════════════════════════════
// SHARED ARTICULATED 2.5D HUMANOID SPORTS CHARACTER RENDERER
// Realistic human proportions, skin-tone palettes, sportswear, cast ground shadow,
// elbow/knee articulation, facial features, batting/bowling/running/celebration poses.
// ═══════════════════════════════════════════════════════════════════════════════

internal enum class HumanPose {
    IDLE,
    RUN,
    CRICKET_STANCE,
    CRICKET_SWING,
    CRICKET_BOWL,
    TACKLE_LUNGE,
    CELEBRATE
}

internal data class HumanAppearance(
    val skinTone: Color = Color(0xFFD99B6C),
    val hairColor: Color = Color(0xFF1E1B18),
    val jerseyColor: Color = Color(0xFF1D4ED8),
    val jerseyAccent: Color = Color(0xFFFACC15),
    val shortsColor: Color = Color(0xFF0F172A),
    val hasHelmet: Boolean = false,
    val hasPads: Boolean = false
)

internal fun DrawScope.drawArticulatedHuman(
    footCenter: Offset,
    scale: Float,
    pose: HumanPose,
    animPhase: Float = 0f,
    facingRight: Boolean = true,
    appearance: HumanAppearance = HumanAppearance()
) {
    val dir = if (facingRight) 1f else -1f
    val s = scale

    // Ground contact shadow (soft elliptical shadow anchors the athlete in 3D space)
    drawOval(
        color = Color.Black.copy(alpha = 0.34f),
        topLeft = Offset(footCenter.x - 16f * s, footCenter.y - 4f * s),
        size = Size(32f * s, 9f * s)
    )

    val stride = when (pose) {
        HumanPose.RUN -> sin(animPhase) * 11f * s
        HumanPose.TACKLE_LUNGE -> 13f * s
        HumanPose.CRICKET_BOWL -> sin(animPhase) * 10f * s
        HumanPose.CRICKET_STANCE -> 5f * s
        HumanPose.CRICKET_SWING -> 8f * s
        HumanPose.CELEBRATE -> 4f * s
        HumanPose.IDLE -> 3f * s
    }
    val bounceY = when (pose) {
        HumanPose.RUN -> absSin(animPhase) * 3.5f * s
        HumanPose.CELEBRATE -> absSin(animPhase * 2f) * 6f * s
        else -> 0f
    }

    val hipY = footCenter.y - 24f * s - bounceY
    val shoulderY = hipY - 20f * s
    val leanX = when (pose) {
        HumanPose.RUN -> dir * 4f * s
        HumanPose.TACKLE_LUNGE -> dir * 10f * s
        HumanPose.CRICKET_SWING -> dir * 5f * s
        HumanPose.CRICKET_BOWL -> dir * 6f * s
        else -> 0f
    }

    val hip = Offset(footCenter.x, hipY)
    val shoulder = Offset(footCenter.x + leanX, shoulderY)

    // Legs (Upper thigh + articulated knee + lower calf + sports shoe/pads)
    val leftFoot = Offset(footCenter.x - stride, footCenter.y)
    val rightFoot = Offset(footCenter.x + stride, footCenter.y)
    val leftKnee = Offset((hip.x + leftFoot.x) / 2f + dir * 2.5f * s, (hip.y + leftFoot.y) / 2f)
    val rightKnee = Offset((hip.x + rightFoot.x) / 2f + dir * 2.5f * s, (hip.y + rightFoot.y) / 2f)

    // Back leg
    drawLine(appearance.shortsColor, hip, leftKnee, 6.2f * s, StrokeCap.Round)
    drawLine(if (appearance.hasPads) Color(0xFFF8FAFC) else appearance.skinTone, leftKnee, leftFoot, 5.4f * s, StrokeCap.Round)
    drawOval(Color.White, Offset(leftFoot.x - 4.5f * s, leftFoot.y - 3f * s), Size(9f * s, 4.5f * s))

    // Front leg
    drawLine(appearance.shortsColor, hip, rightKnee, 6.5f * s, StrokeCap.Round)
    drawLine(if (appearance.hasPads) Color(0xFFFFFFFF) else appearance.skinTone, rightKnee, rightFoot, 5.8f * s, StrokeCap.Round)
    drawOval(Color(0xFFE2E8F0), Offset(rightFoot.x - 4.5f * s, rightFoot.y - 3f * s), Size(9f * s, 4.5f * s))

    // Torso (anatomical tapered athletic jersey with collar & stripe)
    val torsoW = 14f * s
    drawRoundRect(
        color = appearance.jerseyColor,
        topLeft = Offset((hip.x + shoulder.x) / 2f - torsoW / 2f, shoulderY - 2f * s),
        size = Size(torsoW, 23f * s),
        cornerRadius = CornerRadius(6f * s, 6f * s)
    )
    // Athletic chest stripe
    drawLine(
        color = appearance.jerseyAccent,
        start = Offset((hip.x + shoulder.x) / 2f - torsoW * 0.42f, shoulderY + 8f * s),
        end = Offset((hip.x + shoulder.x) / 2f + torsoW * 0.42f, shoulderY + 8f * s),
        strokeWidth = 3f * s,
        cap = StrokeCap.Round
    )

    // Head, neck, facial features & optional cricket helmet
    val headCenter = Offset(shoulder.x + dir * 1f * s, shoulderY - 9.5f * s)
    drawLine(appearance.skinTone, Offset(shoulder.x, shoulderY), Offset(headCenter.x, headCenter.y + 5f * s), 4.5f * s, StrokeCap.Round)
    drawCircle(appearance.skinTone, 7.2f * s, headCenter)

    if (appearance.hasHelmet) {
        drawArc(
            color = appearance.jerseyColor,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(headCenter.x - 8.2f * s, headCenter.y - 8.2f * s),
            size = Size(16.4f * s, 16.4f * s)
        )
        // Helmet visor & protective grille
        drawLine(Color(0xFF94A3B8), Offset(headCenter.x + dir * 2f * s, headCenter.y + 1f * s), Offset(headCenter.x + dir * 8.5f * s, headCenter.y + 2f * s), 1.8f * s)
        drawLine(Color(0xFFCBD5E1), Offset(headCenter.x + dir * 3f * s, headCenter.y + 3.5f * s), Offset(headCenter.x + dir * 8f * s, headCenter.y + 4f * s), 1.4f * s)
    } else {
        // Sculpted hair cap
        drawArc(
            color = appearance.hairColor,
            startAngle = 190f,
            sweepAngle = 160f,
            useCenter = true,
            topLeft = Offset(headCenter.x - 7.4f * s, headCenter.y - 7.6f * s),
            size = Size(14.8f * s, 12f * s)
        )
    }
    // Eyes & expression
    drawCircle(Color(0xFF0F172A), 1.2f * s, Offset(headCenter.x + dir * 3f * s, headCenter.y - 0.8f * s))
    if (pose == HumanPose.CELEBRATE) {
        drawArc(
            color = Color.White,
            startAngle = 15f,
            sweepAngle = 150f,
            useCenter = false,
            topLeft = Offset(headCenter.x + dir * 1f * s - 2.5f * s, headCenter.y + 1.5f * s),
            size = Size(5f * s, 3f * s),
            style = Stroke(1.3f * s)
        )
    }

    // Articulated Arms & Sports Equipment (Cricket Bat!)
    val armSwing = sin(animPhase) * 9f * s
    when (pose) {
        HumanPose.CRICKET_STANCE -> {
            val elbow = Offset(shoulder.x + dir * 7f * s, shoulder.y + 9f * s)
            val hands = Offset(shoulder.x + dir * 11f * s, shoulder.y + 14f * s)
            drawLine(appearance.jerseyColor, shoulder, elbow, 4.8f * s, StrokeCap.Round)
            drawLine(appearance.skinTone, elbow, hands, 4.2f * s, StrokeCap.Round)
            // Willow Cricket Bat resting near crease
            val batTip = Offset(hands.x + dir * 7f * s, footCenter.y - 2f * s)
            drawLine(Color(0xFF451A03), hands, Offset(hands.x + dir * 2f * s, hands.y + 6f * s), 3.2f * s, StrokeCap.Round)
            drawLine(Color(0xFFE7C78C), Offset(hands.x + dir * 2f * s, hands.y + 6f * s), batTip, 6.2f * s, StrokeCap.Round)
        }
        HumanPose.CRICKET_SWING -> {
            val swingAngle = (-55f + animPhase * 120f) * PI.toFloat() / 180f
            val hands = Offset(shoulder.x + dir * 12f * s, shoulder.y + 6f * s)
            drawLine(appearance.jerseyColor, shoulder, hands, 4.8f * s, StrokeCap.Round)
            val batEnd = Offset(hands.x + dir * cos(swingAngle) * 24f * s, hands.y + sin(swingAngle) * 24f * s)
            drawLine(Color(0xFFFDE68A), hands, batEnd, 6.6f * s, StrokeCap.Round)
            // Golden bat swing motion arc!
            drawArc(
                color = Color(0xFFFACC15).copy(alpha = 0.55f),
                startAngle = if (facingRight) -85f else 135f,
                sweepAngle = 120f,
                useCenter = false,
                topLeft = Offset(hands.x - 24f * s, hands.y - 24f * s),
                size = Size(48f * s, 48f * s),
                style = Stroke(3.5f * s, cap = StrokeCap.Round)
            )
        }
        HumanPose.CRICKET_BOWL -> {
            val bowlArmEnd = Offset(shoulder.x + dir * cos(animPhase) * 16f * s, shoulder.y - 10f * s + sin(animPhase) * 14f * s)
            drawLine(appearance.jerseyColor, shoulder, bowlArmEnd, 4.6f * s, StrokeCap.Round)
            drawCircle(Color(0xFFDC2626), 3.2f * s, bowlArmEnd)
        }
        HumanPose.CELEBRATE -> {
            drawLine(appearance.jerseyColor, shoulder, Offset(shoulder.x - 10f * s, shoulder.y - 16f * s), 4.6f * s, StrokeCap.Round)
            drawLine(appearance.jerseyColor, shoulder, Offset(shoulder.x + 10f * s, shoulder.y - 16f * s), 4.6f * s, StrokeCap.Round)
        }
        HumanPose.TACKLE_LUNGE -> {
            val reach = Offset(shoulder.x + dir * 18f * s, shoulder.y + 4f * s)
            drawLine(appearance.jerseyColor, shoulder, reach, 4.8f * s, StrokeCap.Round)
            drawCircle(appearance.skinTone, 3f * s, reach)
        }
        else -> {
            // Natural running / idle arm pump
            val backHand = Offset(shoulder.x - armSwing, shoulder.y + 13f * s)
            val frontHand = Offset(shoulder.x + armSwing, shoulder.y + 13f * s)
            drawLine(appearance.jerseyColor, shoulder, backHand, 4.4f * s, StrokeCap.Round)
            drawLine(appearance.skinTone, backHand, Offset(backHand.x + dir * 2f * s, backHand.y + 2f * s), 3.6f * s, StrokeCap.Round)
            drawLine(appearance.jerseyColor, shoulder, frontHand, 4.8f * s, StrokeCap.Round)
            drawLine(appearance.skinTone, frontHand, Offset(frontHand.x + dir * 2f * s, frontHand.y + 2f * s), 3.8f * s, StrokeCap.Round)
        }
    }
}

private fun absSin(x: Float): Float = kotlin.math.abs(sin(x))
