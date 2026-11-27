package com.example.ui.focus

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.data.model.TreeSpecies
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.WitheredAsh
import com.example.ui.theme.WitheredBark
import com.example.ui.theme.parseHexColorSafe
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Frosted Glass Dome Botanical Terrarium Canvas.
 * Dynamically animates a virtual tree across 5 living growth stages as `progress` goes 0f -> 1f,
 * with species-specific canopies and floating bioluminescent fireflies,
 * OR dramatically withers into cracked dry ash-brown branches when `isWithered == true`.
 */
@Composable
fun VirtualTreeTerrariumCanvas(
    progress: Float,
    species: TreeSpecies,
    isRunning: Boolean,
    isWithered: Boolean,
    isCompleted: Boolean,
    modifier: Modifier = Modifier
) {
    val smoothProgress by animateFloatAsState(
        targetValue = when {
            isCompleted -> 1f
            isWithered -> progress.coerceAtLeast(0.35f)
            isRunning -> progress.coerceIn(0.06f, 1f)
            else -> 0.55f // Preview sapling state while idle
        },
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "tree_growth"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "terrarium_pulse")
    val ambientPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "firefly_phase"
    )
    val glowPulse by infiniteTransition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_pulse"
    )

    val canopyPrimary = if (isWithered) WitheredAsh else parseHexColorSafe(species.canopyPrimaryHex, EmeraldMint)
    val canopyHighlight = if (isWithered) WitheredBark else parseHexColorSafe(species.canopyHighlightHex, AmberGlow)
    val trunkColor = if (isWithered) WitheredBark else parseHexColorSafe(species.trunkHex, Color(0xFF6D4C41))

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas
        val cx = w * 0.5f
        val cy = h * 0.5f
        val radius = minOf(w, h) * 0.45f

        // 1. Outer progress glass ring track
        val ringStroke = radius * 0.055f
        val ringTopLeft = Offset(cx - radius, cy - radius)
        val ringSize = Size(radius * 2f, radius * 2f)

        drawArc(
            color = Color.White.copy(alpha = 0.10f),
            startAngle = -90f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = ringTopLeft,
            size = ringSize,
            style = Stroke(width = ringStroke, cap = StrokeCap.Round)
        )

        val arcColorStart = when {
            isWithered -> CoralAlert
            isCompleted -> AmberGlow
            else -> canopyPrimary
        }
        val arcColorEnd = when {
            isWithered -> WitheredAsh
            isCompleted -> EmeraldMint
            else -> canopyHighlight
        }
        val sweep = when {
            isCompleted -> 360f
            isWithered -> (progress.coerceIn(0.05f, 0.95f) * 360f)
            isRunning -> (progress.coerceIn(0.01f, 1f) * 360f)
            else -> 0f
        }
        if (sweep > 0f) {
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(arcColorStart, arcColorEnd, arcColorStart),
                    center = Offset(cx, cy)
                ),
                startAngle = -90f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = ringTopLeft,
                size = ringSize,
                style = Stroke(width = ringStroke, cap = StrokeCap.Round)
            )
        }

        // 2. Inner Frosted Glass Dome Sphere
        val domeRadius = radius * 0.87f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    (if (isWithered) CoralAlert else canopyPrimary).copy(alpha = 0.19f * glowPulse),
                    Color(0xFF0A1F19).copy(alpha = 0.72f),
                    Color(0xFF06130F).copy(alpha = 0.90f)
                ),
                center = Offset(cx, cy - domeRadius * 0.1f),
                radius = domeRadius
            ),
            radius = domeRadius,
            center = Offset(cx, cy)
        )

        // Specular glass dome rim
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.42f),
                    canopyPrimary.copy(alpha = 0.20f),
                    Color.White.copy(alpha = 0.08f)
                ),
                start = Offset(cx - domeRadius, cy - domeRadius),
                end = Offset(cx + domeRadius, cy + domeRadius)
            ),
            radius = domeRadius,
            center = Offset(cx, cy),
            style = Stroke(width = 2.2f)
        )

        // Glass specular crescent highlight on top-left
        drawArc(
            color = Color.White.copy(alpha = 0.22f),
            startAngle = 205f,
            sweepAngle = 55f,
            useCenter = false,
            topLeft = Offset(cx - domeRadius * 0.84f, cy - domeRadius * 0.84f),
            size = Size(domeRadius * 1.68f, domeRadius * 1.68f),
            style = Stroke(width = domeRadius * 0.04f, cap = StrokeCap.Round)
        )

        // 3. Soil & Moss Island Base inside the glass dome
        val groundY = cy + domeRadius * 0.48f
        val islandWidth = domeRadius * 1.28f
        val islandHeight = domeRadius * 0.34f
        drawOval(
            brush = Brush.verticalGradient(
                colors = if (isWithered) {
                    listOf(Color(0xFF5D4D44), Color(0xFF2D2420))
                } else {
                    listOf(canopyPrimary.copy(alpha = 0.55f), Color(0xFF19352A), Color(0xFF0D2019))
                }
            ),
            topLeft = Offset(cx - islandWidth / 2f, groundY - islandHeight * 0.45f),
            size = Size(islandWidth, islandHeight)
        )

        // 4. Draw either Withered Tree OR Growing Living Tree
        if (isWithered) {
            drawWitheredTree(
                cx = cx,
                groundY = groundY,
                scale = domeRadius * 0.88f,
                barkColor = trunkColor,
                ashColor = canopyPrimary
            )
        } else {
            drawLivingTree(
                cx = cx,
                groundY = groundY,
                maxHeight = domeRadius * 1.05f,
                growth = smoothProgress,
                species = species,
                canopyPrimary = canopyPrimary,
                canopyHighlight = canopyHighlight,
                trunkColor = trunkColor,
                sway = sin(ambientPhase.toDouble()).toFloat() * 0.04f
            )

            // 5. Bioluminescent Fireflies floating inside glass dome
            val fireflyCount = if (isCompleted) 14 else if (isRunning) 9 else 5
            for (i in 0 until fireflyCount) {
                val angle = ambientPhase * (0.6f + (i % 3) * 0.25f) + i * 1.15f
                val dist = domeRadius * (0.28f + (i % 4) * 0.14f)
                val fx = cx + cos(angle.toDouble()).toFloat() * dist
                val fy = cy - domeRadius * 0.12f + sin((angle * 1.3f).toDouble()).toFloat() * (domeRadius * 0.42f)
                val dotAlpha = (0.35f + 0.55f * ((sin((ambientPhase + i).toDouble()).toFloat() + 1f) * 0.5f))
                drawCircle(
                    color = (if (i % 2 == 0) canopyHighlight else AmberGlow).copy(alpha = dotAlpha),
                    radius = if (isCompleted) 4.2f else 3.2f,
                    center = Offset(fx, fy)
                )
            }
        }
    }
}

private fun DrawScope.drawLivingTree(
    cx: Float,
    groundY: Float,
    maxHeight: Float,
    growth: Float,
    species: TreeSpecies,
    canopyPrimary: Color,
    canopyHighlight: Color,
    trunkColor: Color,
    sway: Float
) {
    // Stage 1: Glowing Seed (< 0.20)
    if (growth < 0.20f) {
        val seedScale = 0.65f + (growth / 0.20f) * 0.45f
        val seedRadius = maxHeight * 0.11f * seedScale
        drawCircle(
            brush = Brush.radialGradient(
                listOf(canopyHighlight.copy(alpha = 0.65f), Color.Transparent),
                center = Offset(cx, groundY - seedRadius),
                radius = seedRadius * 2.5f
            ),
            radius = seedRadius * 2.5f,
            center = Offset(cx, groundY - seedRadius)
        )
        drawOval(
            brush = Brush.verticalGradient(listOf(canopyHighlight, canopyPrimary)),
            topLeft = Offset(cx - seedRadius * 0.78f, groundY - seedRadius * 1.8f),
            size = Size(seedRadius * 1.56f, seedRadius * 1.9f)
        )
        return
    }

    // Smooth height factor from 0.20 -> 1.0
    val stageNorm = ((growth - 0.18f) / 0.82f).coerceIn(0.08f, 1f)
    val trunkHeight = maxHeight * (0.28f + 0.56f * stageNorm)
    val trunkWidth = maxHeight * (0.045f + 0.055f * stageNorm)
    val topX = cx + maxHeight * sway * stageNorm
    val topY = groundY - trunkHeight

    // Soft tree aura behind canopy
    drawCircle(
        brush = Brush.radialGradient(
            listOf(canopyPrimary.copy(alpha = 0.30f * stageNorm), Color.Transparent),
            center = Offset(topX, topY + trunkHeight * 0.1f),
            radius = maxHeight * 0.62f * stageNorm
        ),
        radius = maxHeight * 0.62f * stageNorm,
        center = Offset(topX, topY + trunkHeight * 0.1f)
    )

    // Draw tapered organic trunk
    val trunkPath = Path().apply {
        moveTo(cx - trunkWidth * 0.85f, groundY + 4f)
        quadraticTo(
            cx - trunkWidth * 0.35f,
            groundY - trunkHeight * 0.5f,
            topX - trunkWidth * 0.28f,
            topY
        )
        lineTo(topX + trunkWidth * 0.28f, topY)
        quadraticTo(
            cx + trunkWidth * 0.35f,
            groundY - trunkHeight * 0.5f,
            cx + trunkWidth * 0.85f,
            groundY + 4f
        )
        close()
    }
    drawPath(
        path = trunkPath,
        brush = Brush.verticalGradient(listOf(trunkColor.copy(alpha = 0.92f), Color(0xFF3E2723)))
    )

    // Branches appear above growth 0.42
    if (growth >= 0.42f) {
        val branchProgress = ((growth - 0.42f) / 0.58f).coerceIn(0f, 1f)
        val bStartY = groundY - trunkHeight * 0.55f
        val bLen = maxHeight * 0.28f * branchProgress
        drawLine(
            color = trunkColor,
            start = Offset(cx, bStartY),
            end = Offset(topX - bLen, bStartY - bLen * 0.65f),
            strokeWidth = trunkWidth * 0.42f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = trunkColor,
            start = Offset(cx, bStartY - trunkHeight * 0.1f),
            end = Offset(topX + bLen, bStartY - bLen * 0.72f),
            strokeWidth = trunkWidth * 0.40f,
            cap = StrokeCap.Round
        )
    }

    // Species-specific lush canopy clusters
    val canopyR = maxHeight * (0.15f + 0.28f * stageNorm)
    when (species) {
        TreeSpecies.EMERALD_PINE -> {
            // Layered crystalline evergreen pine tiers
            val tiers = if (growth < 0.45f) 1 else if (growth < 0.72f) 2 else 3
            for (t in 0 until tiers) {
                val tierY = topY + t * (canopyR * 0.52f)
                val tierW = canopyR * (0.95f + t * 0.38f)
                val tierH = canopyR * (1.05f + t * 0.12f)
                val pinePath = Path().apply {
                    moveTo(topX, tierY - tierH * 0.75f)
                    lineTo(topX - tierW, tierY + tierH * 0.45f)
                    quadraticTo(topX, tierY + tierH * 0.65f, topX + tierW, tierY + tierH * 0.45f)
                    close()
                }
                drawPath(
                    path = pinePath,
                    brush = Brush.verticalGradient(
                        listOf(canopyHighlight, canopyPrimary, canopyPrimary.copy(alpha = 0.72f))
                    )
                )
            }
        }

        TreeSpecies.MOONLIGHT_WILLOW -> {
            // Graceful glowing weeping canopy arcs
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(canopyHighlight, canopyPrimary),
                    center = Offset(topX, topY - canopyR * 0.2f),
                    radius = canopyR * 1.15f
                ),
                radius = canopyR * 0.92f,
                center = Offset(topX, topY - canopyR * 0.1f)
            )
            if (growth > 0.45f) {
                for (i in -3..3) {
                    val sx = topX + i * (canopyR * 0.28f)
                    val vineLen = canopyR * (1.25f - kotlin.math.abs(i) * 0.15f)
                    drawLine(
                        brush = Brush.verticalGradient(listOf(canopyHighlight, canopyPrimary.copy(alpha = 0.25f))),
                        start = Offset(sx, topY),
                        end = Offset(sx + sway * 16f, topY + vineLen),
                        strokeWidth = 5f,
                        cap = StrokeCap.Round
                    )
                }
            }
        }

        else -> {
            // Layered botanical cloud canopy (Golden Ginkgo, Crystal Sakura, Solar Banyan)
            val offsets = if (growth < 0.45f) {
                listOf(Offset(0f, -0.15f) to 0.78f)
            } else {
                listOf(
                    Offset(-0.62f, 0.18f) to 0.76f,
                    Offset(0.62f, 0.16f) to 0.78f,
                    Offset(-0.32f, -0.35f) to 0.85f,
                    Offset(0.35f, -0.30f) to 0.82f,
                    Offset(0f, -0.58f) to 0.90f
                )
            }
            offsets.forEach { (rel, radScale) ->
                val center = Offset(topX + rel.x * canopyR, topY + rel.y * canopyR)
                val r = canopyR * radScale
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(canopyHighlight, canopyPrimary, canopyPrimary.copy(alpha = 0.78f)),
                        center = Offset(center.x - r * 0.25f, center.y - r * 0.25f),
                        radius = r * 1.25f
                    ),
                    radius = r,
                    center = center
                )
            }
        }
    }
}

private fun DrawScope.drawWitheredTree(
    cx: Float,
    groundY: Float,
    scale: Float,
    barkColor: Color,
    ashColor: Color
) {
    val trunkH = scale * 0.72f
    val topY = groundY - trunkH
    val strokeW = scale * 0.085f

    // Crooked bare trunk
    val trunk = Path().apply {
        moveTo(cx, groundY)
        lineTo(cx - scale * 0.04f, groundY - trunkH * 0.45f)
        lineTo(cx + scale * 0.05f, topY)
    }
    drawPath(
        path = trunk,
        color = barkColor,
        style = Stroke(width = strokeW, cap = StrokeCap.Round)
    )

    // Jagged dead twigs
    val twigs = listOf(
        Offset(cx - scale * 0.03f, groundY - trunkH * 0.48f) to Offset(cx - scale * 0.34f, topY + scale * 0.10f),
        Offset(cx - scale * 0.20f, topY + scale * 0.20f) to Offset(cx - scale * 0.30f, topY - scale * 0.04f),
        Offset(cx + scale * 0.01f, groundY - trunkH * 0.68f) to Offset(cx + scale * 0.34f, topY + scale * 0.02f),
        Offset(cx + scale * 0.18f, topY + scale * 0.14f) to Offset(cx + scale * 0.32f, topY + scale * 0.26f),
        Offset(cx + scale * 0.05f, topY) to Offset(cx - scale * 0.12f, topY - scale * 0.16f)
    )
    twigs.forEach { (start, end) ->
        drawLine(
            color = ashColor,
            start = start,
            end = end,
            strokeWidth = strokeW * 0.45f,
            cap = StrokeCap.Round
        )
    }

    // Fallen withered dry leaves on the soil
    val fallenOffsets = listOf(-0.32f, -0.15f, 0.14f, 0.28f, 0.04f)
    fallenOffsets.forEachIndexed { idx, xRel ->
        drawOval(
            color = if (idx % 2 == 0) ashColor.copy(alpha = 0.85f) else barkColor.copy(alpha = 0.85f),
            topLeft = Offset(cx + scale * xRel, groundY - 4f + (idx % 3) * 5f),
            size = Size(scale * 0.10f, scale * 0.045f)
        )
    }
}

/**
 * Compact tree badge used in the Forest Grove grid & species picker.
 */
@Composable
fun MiniTreeIconCanvas(
    species: TreeSpecies,
    isWithered: Boolean,
    modifier: Modifier = Modifier
) {
    val canopyPrimary = if (isWithered) WitheredAsh else parseHexColorSafe(species.canopyPrimaryHex, EmeraldMint)
    val canopyHighlight = if (isWithered) WitheredBark else parseHexColorSafe(species.canopyHighlightHex, AmberGlow)
    val trunkColor = if (isWithered) WitheredBark else parseHexColorSafe(species.trunkHex, Color(0xFF6D4C41))

    Canvas(modifier = modifier) {
        val cx = size.width * 0.5f
        val groundY = size.height * 0.84f
        val maxH = size.height * 0.72f
        if (isWithered) {
            drawWitheredTree(cx, groundY, maxH, trunkColor, canopyPrimary)
        } else {
            drawLivingTree(
                cx = cx,
                groundY = groundY,
                maxHeight = maxH,
                growth = 1f,
                species = species,
                canopyPrimary = canopyPrimary,
                canopyHighlight = canopyHighlight,
                trunkColor = trunkColor,
                sway = 0f
            )
        }
    }
}
