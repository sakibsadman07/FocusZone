package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.ZoneTransform
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright

@Composable
fun FocusZone3dBox(
    transform: ZoneTransform,
    sensorPitchDeg: Float,
    sensorRollDeg: Float,
    isFaceDownReady: Boolean,
    onTransformGesture: (panX: Float, panY: Float, zoom: Float, rotation: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "zonePulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )
    val scanProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "scanLine"
    )

    val parallaxX = (sensorPitchDeg * 0.25f).coerceIn(-12f, 12f)
    val parallaxY = (sensorRollDeg * 0.25f).coerceIn(-12f, 12f)

    Box(
        modifier = modifier
            .size(280.dp)
            .graphicsLayer {
                translationX = transform.offsetX
                translationY = transform.offsetY
                scaleX = transform.scale
                scaleY = transform.scale
                rotationZ = transform.rotationDeg
                rotationX = 24f + parallaxX
                rotationY = parallaxY
                cameraDistance = 14f * density
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, rotation ->
                    onTransformGesture(pan.x, pan.y, zoom, rotation)
                }
            }
            .testTag("ar_focus_zone_box"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height

            // Perspective desk grid around the base
            val baseLeft = w * 0.14f
            val baseRight = w * 0.86f
            val baseTop = h * 0.34f
            val baseBottom = h * 0.86f
            val perspectiveInset = w * 0.10f

            val bTL = Offset(baseLeft + perspectiveInset, baseTop)
            val bTR = Offset(baseRight - perspectiveInset, baseTop)
            val bBL = Offset(baseLeft, baseBottom)
            val bBR = Offset(baseRight, baseBottom)

            val baseFill = Path().apply {
                moveTo(bTL.x, bTL.y)
                lineTo(bTR.x, bTR.y)
                lineTo(bBR.x, bBR.y)
                lineTo(bBL.x, bBL.y)
                close()
            }

            drawPath(
                path = baseFill,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        ElectricBlue.copy(alpha = 0.20f * pulse),
                        CyanAccent.copy(alpha = 0.32f * pulse)
                    )
                )
            )

            // Perspective grid lines inside base quad
            val gridSteps = 5
            for (i in 0..gridSteps) {
                val t = i.toFloat() / gridSteps
                val topPt = Offset(
                    bTL.x + (bTR.x - bTL.x) * t,
                    bTL.y + (bTR.y - bTL.y) * t
                )
                val botPt = Offset(
                    bBL.x + (bBR.x - bBL.x) * t,
                    bBL.y + (bBR.y - bBL.y) * t
                )
                drawLine(
                    color = ElectricBlueBright.copy(alpha = 0.35f),
                    start = topPt,
                    end = botPt,
                    strokeWidth = 1.5f
                )

                val leftPt = Offset(
                    bTL.x + (bBL.x - bTL.x) * t,
                    bTL.y + (bBL.y - bTL.y) * t
                )
                val rightPt = Offset(
                    bTR.x + (bBR.x - bTR.x) * t,
                    bTR.y + (bBR.y - bTR.y) * t
                )
                drawLine(
                    color = ElectricBlueBright.copy(alpha = 0.35f),
                    start = leftPt,
                    end = rightPt,
                    strokeWidth = 1.5f
                )
            }

            // Top face of the 3D translucent box
            val boxHeight = h * 0.24f
            val tTL = Offset(bTL.x - w * 0.02f, bTL.y - boxHeight)
            val tTR = Offset(bTR.x + w * 0.02f, bTR.y - boxHeight)
            val tBL = Offset(bBL.x - w * 0.02f, bBL.y - boxHeight * 0.88f)
            val tBR = Offset(bBR.x + w * 0.02f, bBR.y - boxHeight * 0.88f)

            val topFill = Path().apply {
                moveTo(tTL.x, tTL.y)
                lineTo(tTR.x, tTR.y)
                lineTo(tBR.x, tBR.y)
                lineTo(tBL.x, tBL.y)
                close()
            }

            drawPath(
                path = topFill,
                color = ElectricBlue.copy(alpha = 0.14f)
            )

            // Front translucent wall
            val frontFace = Path().apply {
                moveTo(tBL.x, tBL.y)
                lineTo(tBR.x, tBR.y)
                lineTo(bBR.x, bBR.y)
                lineTo(bBL.x, bBL.y)
                close()
            }
            drawPath(
                path = frontFace,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        ElectricBlue.copy(alpha = 0.10f),
                        ElectricBlue.copy(alpha = 0.28f)
                    )
                )
            )

            val edgeColor = if (isFaceDownReady) CyanAccent else ElectricBlueBright.copy(alpha = 0.92f)
            val edgeStroke = Stroke(width = 4.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)

            // Wireframe base & top & vertical pillars
            drawPath(baseFill, color = edgeColor.copy(alpha = 0.78f), style = edgeStroke)
            drawPath(topFill, color = edgeColor, style = edgeStroke)

            val pillars = listOf(tTL to bTL, tTR to bTR, tBL to bBL, tBR to bBR)
            pillars.forEach { (top, bot) ->
                drawLine(
                    color = edgeColor.copy(alpha = 0.85f),
                    start = top,
                    end = bot,
                    strokeWidth = 3.5f,
                    cap = StrokeCap.Round
                )
            }

            // Animated horizontal scanline sweeping across the box
            val scanY = tTL.y + (bBL.y - tTL.y) * scanProgress
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        CyanAccent.copy(alpha = 0.8f),
                        Color.Transparent
                    )
                ),
                start = Offset(baseLeft, scanY),
                end = Offset(baseRight, scanY),
                strokeWidth = 3f
            )
        }

        // Centered white lock icon inside translucent blue badge
        Box(
            modifier = Modifier
                .size(62.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            ElectricBlue.copy(alpha = 0.82f),
                            ElectricBlue.copy(alpha = 0.25f)
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = "Focus zone lock",
                tint = Color.White,
                modifier = Modifier.size(30.dp)
            )
        }
    }
}
