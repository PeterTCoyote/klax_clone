package com.example.klax_clone.ui.start

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.klax_clone.R
import kotlin.math.PI

private val SampleWellBricks = listOf(
    Triple(0, 4, KlaxBlockPalette.CYAN),
    Triple(0, 3, KlaxBlockPalette.CYAN),
    Triple(1, 4, KlaxBlockPalette.YELLOW),
    Triple(1, 3, KlaxBlockPalette.YELLOW),
    Triple(2, 4, KlaxBlockPalette.MAGENTA),
)

private val SamplePaddleStack = listOf(
    KlaxBlockPalette.GREEN,
    KlaxBlockPalette.MAGENTA,
    KlaxBlockPalette.YELLOW,
)

/**
 * Shared layout coordinates and canonical brick sizing derived once per canvas size,
 * keeping static cabinet geometry and dynamic bricks aligned 1:1.
 */
private class PlayfieldGeometry(size: Size, density: Density) {
    val w = size.width
    val h = size.height
    val centerX = w * 0.5f

    val rampTopY = h * 0.02f
    val rampBottomY = h * 0.45f
    val bridgeBottomY = h * 0.61f
    val deckTopY = h * 0.59f
    val wellTopY = h * 0.61f
    val wellBottomY = h * 0.90f
    val footerBottomY = h * 0.985f

    val rampTopHalfW = w * 0.165f
    val wellHalfW = w * 0.33f
    val rampBottomHalfW = wellHalfW
    val bridgeHalfW = rampBottomHalfW * 1.08f
    val deckOuterHalfW = w * 0.49f

    val wellLeft = centerX - wellHalfW
    val wellW = wellHalfW * 2f
    val colW = wellW / 5f
    val wellH = wellBottomY - wellTopY
    val padRowH = wellH * 0.12f
    val gridH = wellH - padRowH
    val rowH = gridH / 5f

    val brickGapPx = with(density) { 2.dp.toPx() }
    val canonicalBrickW = colW - brickGapPx * 2f
    val canonicalBrickH = rowH - brickGapPx
    val paddleBaseY = wellTopY - (h * 0.014f)
    val fallGravityPx = h * 1.65f
    val fallInitialVelPx = with(density) { 45.dp.toPx() }
}

private class CabinetTextLayouts(
    val dropMeter: TextLayoutResult,
    val waveTitle: TextLayoutResult,
    val waveNumber: TextLayoutResult,
    val klaxs: TextLayoutResult,
    val toGo: TextLayoutResult,
    val klaxsCount: TextLayoutResult,
)

/**
 * Renders the 3D-shaded Klax playfield in two performance-separated layers:
 * 1. Cached static cabinet layer (`drawWithCache`) — rebuilt only on size or wave selection changes.
 * 2. Dynamic entity layer (`Canvas`) — reads [rampBricksProvider] inside draw phase so animation
 *    frames never trigger Jetpack Compose recomposition.
 */
@Composable
fun KlaxPlayfieldCanvas(
    rampBricksProvider: () -> List<RampBrick>,
    waveNumber: Int,
    maxDrops: Int,
    klaxsToGo: Int,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val dropMeterText = stringResource(R.string.cabinet_drop_meter)
    val waveTitleText = stringResource(R.string.cabinet_wave)
    val klaxsText = stringResource(R.string.cabinet_klaxs)
    val toGoText = stringResource(R.string.cabinet_to_go)

    val textLayouts = remember(waveNumber, klaxsToGo, dropMeterText, waveTitleText, klaxsText, toGoText, textMeasurer) {
        measureCabinetLabels(
            textMeasurer = textMeasurer,
            dropMeterText = dropMeterText,
            waveTitleText = waveTitleText,
            waveNumber = waveNumber,
            klaxsText = klaxsText,
            toGoText = toGoText,
            klaxsToGo = klaxsToGo,
        )
    }

    val brickScratch = remember { KlaxBrickScratch() }

    Box(modifier = modifier) {
        StaticCabinetLayer(
            waveNumber = waveNumber,
            maxDrops = maxDrops,
            klaxsToGo = klaxsToGo,
            textLayouts = textLayouts,
            modifier = Modifier.fillMaxSize(),
        )

        Canvas(modifier = Modifier.fillMaxSize()) {
            val g = PlayfieldGeometry(size, this)
            val activeCol = 0
            val bricks = rampBricksProvider()

            // 1. Tumbling bricks on the ramp (drawn back-to-front by progress)
            // Keep simple loops to avoid allocating filtered/sorted intermediate lists each frame
            for (i in bricks.indices) {
                val brick = bricks[i]
                if (brick.progress < 1f) {
                    drawRampBrick(brick, g, brickScratch)
                }
            }

            // 2. Well bricks (resting at canonical size)
            for (i in SampleWellBricks.indices) {
                val (col, row, tileColor) = SampleWellBricks[i]
                draw3DCuboidBrick(
                    scratch = brickScratch,
                    centerX = g.wellLeft + (col + 0.5f) * g.colW,
                    bottomY = g.wellTopY + (row + 1) * g.rowH - g.brickGapPx,
                    screenCenterX = g.centerX,
                    width = g.canonicalBrickW,
                    height = g.canonicalBrickH,
                    tileColor = tileColor,
                    tumbleAngleRad = 0f,
                    viewPitchRad = 0.45f,
                )
            }

            // 3. Catcher paddle and stacked bricks
            drawPaddleAndStack(
                g = g,
                scratch = brickScratch,
                paddleCol = activeCol,
                stackedColors = SamplePaddleStack,
            )

            // 4. Bricks falling off the ramp edge under gravity
            for (i in bricks.indices) {
                val brick = bricks[i]
                if (brick.progress >= 1f) {
                    drawFallingBrick(brick, g, brickScratch)
                }
            }
        }
    }
}

@Composable
private fun StaticCabinetLayer(
    waveNumber: Int,
    maxDrops: Int,
    klaxsToGo: Int,
    textLayouts: CabinetTextLayouts,
    modifier: Modifier = Modifier,
) {
    // Recreate drawWithCache modifier when wave settings change so cached paths/brushes stay current
    val cachedModifier = remember(waveNumber, maxDrops, klaxsToGo, textLayouts) {
        Modifier.drawWithCache {
            val g = PlayfieldGeometry(size, this)
            val cache = buildStaticCabinetCache(g, maxDrops)
            onDrawBehind {
                drawStaticCabinet(g, cache, maxDrops, textLayouts)
            }
        }
    }
    Spacer(modifier = modifier.then(cachedModifier))
}

private class StaticCabinetCache(
    val leftFlankPath: Path,
    val rightFlankPath: Path,
    val flankBrush: Brush,
    val rampPath: Path,
    val rampBrush: Brush,
    val lanePaths: List<Path>,
    val bridgeBrush: Brush,
    val consoleBrush: Brush,
    val dropSlotBrush: Brush,
    val leftDeckPath: Path,
    val rightDeckPath: Path,
    val leftPitPath: Path,
    val rightPitPath: Path,
    val deckBrush: Brush,
    val pitBrush: Brush,
    val wellBrush: Brush,
    val floorBrush: Brush,
    val railCapBrush: Brush,
    val footerBrush: Brush,
)

private fun Density.buildStaticCabinetCache(
    g: PlayfieldGeometry,
    maxDrops: Int,
): StaticCabinetCache {
    val stepFlankTop = g.rampTopHalfW * 0.28f
    val stepFlankBot = g.rampBottomHalfW * 0.30f
    val flankTopDrop = 3.dp.toPx()

    fun flankPath(dir: Float) = Path().apply {
        moveTo(g.centerX + dir * g.rampTopHalfW, g.rampTopY)
        lineTo(g.centerX + dir * (g.rampTopHalfW + stepFlankTop), g.rampTopY + flankTopDrop)
        lineTo(g.centerX + dir * (g.rampBottomHalfW + stepFlankBot), g.rampBottomY)
        lineTo(g.centerX + dir * g.rampBottomHalfW, g.rampBottomY)
        close()
    }

    val rampPath = Path().apply {
        moveTo(g.centerX - g.rampTopHalfW, g.rampTopY)
        lineTo(g.centerX + g.rampTopHalfW, g.rampTopY)
        lineTo(g.centerX + g.rampBottomHalfW, g.rampBottomY)
        lineTo(g.centerX - g.rampBottomHalfW, g.rampBottomY)
        close()
    }

    val lanePaths = (0 until 5).map { lane ->
        val t0 = lane / 5f
        val t1 = (lane + 1) / 5f
        Path().apply {
            moveTo((g.centerX - g.rampTopHalfW) + (g.rampTopHalfW * 2f) * t0, g.rampTopY)
            lineTo((g.centerX - g.rampTopHalfW) + (g.rampTopHalfW * 2f) * t1, g.rampTopY)
            lineTo((g.centerX - g.rampBottomHalfW) + (g.rampBottomHalfW * 2f) * t1, g.rampBottomY)
            lineTo((g.centerX - g.rampBottomHalfW) + (g.rampBottomHalfW * 2f) * t0, g.rampBottomY)
            close()
        }
    }

    val deckDrop = 6.dp.toPx()
    fun deckPath(dir: Float) = Path().apply {
        moveTo(g.centerX + dir * g.wellHalfW, g.deckTopY)
        lineTo(g.centerX + dir * (g.deckOuterHalfW * 0.84f), g.deckTopY + deckDrop)
        lineTo(g.centerX + dir * g.deckOuterHalfW, g.wellBottomY)
        lineTo(g.centerX + dir * g.wellHalfW, g.wellBottomY)
        close()
    }

    val pitTopY = g.wellTopY + g.wellH * 0.16f
    val pitBotY = g.wellBottomY - g.wellH * 0.20f
    val pitPad = 4.dp.toPx()
    fun pitPath(dir: Float) = Path().apply {
        moveTo(g.centerX + dir * (g.wellHalfW + pitPad), pitTopY)
        lineTo(g.centerX + dir * (g.deckOuterHalfW * 0.78f), pitTopY)
        lineTo(g.centerX + dir * (g.deckOuterHalfW * 0.88f), pitBotY)
        lineTo(g.centerX + dir * (g.wellHalfW + pitPad), pitBotY)
        close()
    }

    val bridgeH = g.bridgeBottomY - g.rampBottomY
    val consoleTop = g.rampBottomY + 2.dp.toPx()
    val consoleH = bridgeH * 0.52f
    val consoleW = (g.bridgeHalfW * 2f) * 0.60f
    val consoleLeft = g.centerX - consoleW * 0.5f

    return StaticCabinetCache(
        leftFlankPath = flankPath(-1f),
        rightFlankPath = flankPath(1f),
        flankBrush = Brush.verticalGradient(
            colors = listOf(Color(0xFF2B2830), Color(0xFF4F4843), Color(0xFF6B6057)),
            startY = g.rampTopY,
            endY = g.rampBottomY,
        ),
        rampPath = rampPath,
        rampBrush = Brush.verticalGradient(
            colors = listOf(Color(0xFF0D131A), Color(0xFF1A2530), Color(0xFF243240)),
            startY = g.rampTopY,
            endY = g.rampBottomY,
        ),
        lanePaths = lanePaths,
        bridgeBrush = Brush.verticalGradient(
            colors = listOf(Color(0xFF7B6F67), Color(0xFF594F48), Color(0xFF3B332E)),
            startY = g.rampBottomY,
            endY = g.bridgeBottomY,
        ),
        consoleBrush = Brush.verticalGradient(
            colors = listOf(Color(0xFF3E3B42), Color(0xFF1F1D24)),
            startY = consoleTop,
            endY = consoleTop + consoleH,
        ),
        dropSlotBrush = Brush.horizontalGradient(
            colors = listOf(Color(0xFF66101B), Color(0xFFDF223B), Color(0xFF66101B)),
            startX = consoleLeft,
            endX = consoleLeft + consoleW,
        ),
        leftDeckPath = deckPath(-1f),
        rightDeckPath = deckPath(1f),
        leftPitPath = pitPath(-1f),
        rightPitPath = pitPath(1f),
        deckBrush = Brush.verticalGradient(
            colors = listOf(Color(0xFF173654), Color(0xFF0E2136)),
            startY = g.deckTopY,
            endY = g.wellBottomY,
        ),
        pitBrush = Brush.verticalGradient(
            colors = listOf(Color(0xFF3D060A), Color(0xFF120203)),
            startY = pitTopY,
            endY = pitBotY,
        ),
        wellBrush = Brush.verticalGradient(
            colors = listOf(Color(0xFF141118), Color(0xFF08070B)),
            startY = g.wellTopY,
            endY = g.wellBottomY,
        ),
        floorBrush = Brush.verticalGradient(
            colors = listOf(Color(0xFF8C7E75), Color(0xFF5A5049)),
            startY = g.wellTopY + g.gridH,
            endY = g.wellBottomY,
        ),
        railCapBrush = Brush.verticalGradient(
            colors = listOf(Color(0xFFFF384C), Color(0xFF9E0B1A)),
            startY = g.wellTopY - 6.dp.toPx(),
            endY = g.wellTopY + 7.dp.toPx(),
        ),
        footerBrush = Brush.verticalGradient(
            colors = listOf(Color(0xFF7B6F67), Color(0xFF473E38)),
            startY = g.wellBottomY,
            endY = g.footerBottomY,
        ),
    ).also {
        // Keep maxDrops referenced so cache builder contract remains explicit
        check(maxDrops > 0)
    }
}

private fun DrawScope.drawStaticCabinet(
    g: PlayfieldGeometry,
    cache: StaticCabinetCache,
    maxDrops: Int,
    labels: CabinetTextLayouts,
) {
    // 1. Stone ramp flanks + steps
    drawPath(cache.leftFlankPath, cache.flankBrush)
    drawPath(cache.rightFlankPath, cache.flankBrush)
    drawRampFlankSteps(g)

    // 2. Slide ramp & dispenser arches
    drawPath(cache.rampPath, cache.rampBrush)
    for (lane in 0 until 5) {
        val laneColor = if (lane % 2 == 1) Color(0xFF394B5C).copy(alpha = 0.42f) else Color(0xFF0A0F14).copy(alpha = 0.52f)
        drawPath(cache.lanePaths[lane], laneColor)
    }
    for (lane in 1..4) {
        val t = lane / 5f
        val topX = (g.centerX - g.rampTopHalfW) + (g.rampTopHalfW * 2f) * t
        val botX = (g.centerX - g.rampBottomHalfW) + (g.rampBottomHalfW * 2f) * t
        drawLine(Color(0xFF6B859C).copy(alpha = 0.45f), Offset(topX, g.rampTopY), Offset(botX, g.rampBottomY), 0.8.dp.toPx())
    }
    val railStroke = 1.5.dp.toPx()
    drawLine(Color(0xFF9DB5C7), Offset(g.centerX - g.rampTopHalfW, g.rampTopY), Offset(g.centerX - g.rampBottomHalfW, g.rampBottomY), railStroke)
    drawLine(Color(0xFF9DB5C7), Offset(g.centerX + g.rampTopHalfW, g.rampTopY), Offset(g.centerX + g.rampBottomHalfW, g.rampBottomY), railStroke)
    drawLine(Color(0xFF8AA4B8).copy(alpha = 0.7f), Offset(g.centerX - g.rampBottomHalfW, g.rampBottomY), Offset(g.centerX + g.rampBottomHalfW, g.rampBottomY), 1.2.dp.toPx())
    drawDispenserArches(g)

    // 3. Stone bridge console (Drop Meter + Wave displays)
    drawBridgeConsole(g, cache, maxDrops, labels)

    // 4. Flanking blue decks & dark red side pits
    drawPath(cache.leftDeckPath, cache.deckBrush)
    drawPath(cache.rightDeckPath, cache.deckBrush)
    val deckBorderStroke = 1.dp.toPx()
    drawPath(cache.leftDeckPath, Color(0xFF5FA0D6).copy(alpha = 0.7f), style = Stroke(width = deckBorderStroke))
    drawPath(cache.rightDeckPath, Color(0xFF5FA0D6).copy(alpha = 0.7f), style = Stroke(width = deckBorderStroke))
    drawDeckGridLines(g)
    drawPath(cache.leftPitPath, cache.pitBrush)
    drawPath(cache.rightPitPath, cache.pitBrush)
    drawPath(cache.leftPitPath, Color(0xFF7FAFD9).copy(alpha = 0.55f), style = Stroke(width = 0.8.dp.toPx()))
    drawPath(cache.rightPitPath, Color(0xFF7FAFD9).copy(alpha = 0.55f), style = Stroke(width = 0.8.dp.toPx()))

    // 5. 5x5 Well & column pads (active col 0 lit green)
    drawWellGridAndPads(g, cache, activeCol = 0)

    // 6. Striped guardrails
    drawGuardRails(g, cache)

    // 7. Bottom stone footer & "KLAXS TO GO" plaque
    drawBottomStoneFooter(g, cache, labels)
}

private fun DrawScope.drawRampFlankSteps(g: PlayfieldGeometry) {
    val stepFlankTop = g.rampTopHalfW * 0.28f
    val stepFlankBot = g.rampBottomHalfW * 0.30f
    val stepDrop = 1.5.dp.toPx()
    val steps = 14
    listOf(-1f, 1f).forEach { dir ->
        for (i in 1 until steps) {
            val t = i.toFloat() / steps
            val p = t * t * 0.65f + t * 0.35f
            val y = g.rampTopY + (g.rampBottomY - g.rampTopY) * p
            val innerX = g.centerX + dir * (g.rampTopHalfW + (g.rampBottomHalfW - g.rampTopHalfW) * p)
            val outerX = g.centerX + dir * (
                (g.rampTopHalfW + stepFlankTop) +
                    ((g.rampBottomHalfW + stepFlankBot) - (g.rampTopHalfW + stepFlankTop)) * p
                )
            drawLine(Color(0xFF1E1B22).copy(alpha = 0.75f), Offset(innerX, y), Offset(outerX, y + stepDrop), 1.dp.toPx())
            drawLine(Color(0xFF8D8176).copy(alpha = 0.35f), Offset(innerX, y + 1.dp.toPx()), Offset(outerX, y + stepDrop + 1.dp.toPx()), 0.5.dp.toPx())
        }
    }
}

private fun DrawScope.drawDispenserArches(g: PlayfieldGeometry) {
    val topLaneW = (g.rampTopHalfW * 2f) / 5f
    val archH = 6.5.dp.toPx()
    val archTop = g.rampTopY - 5.dp.toPx()
    val archPad = 1.dp.toPx()
    val archCorner = CornerRadius(3.dp.toPx(), 3.dp.toPx())
    val archBrush = Brush.verticalGradient(colors = listOf(Color(0xFF496278), Color(0xFF1A242E)))

    for (lane in 0 until 5) {
        val archLeft = (g.centerX - g.rampTopHalfW) + lane * topLaneW + archPad
        val archW = topLaneW - archPad * 2f
        drawRoundRect(archBrush, Offset(archLeft, archTop), Size(archW, archH), archCorner)
        drawRoundRect(Color(0xFF8CC4E8).copy(alpha = 0.6f), Offset(archLeft, archTop), Size(archW, archH), archCorner, style = Stroke(width = 0.6.dp.toPx()))
    }
}

private fun DrawScope.drawBridgeConsole(
    g: PlayfieldGeometry,
    cache: StaticCabinetCache,
    maxDrops: Int,
    labels: CabinetTextLayouts,
) {
    val bridgeLeft = g.centerX - g.bridgeHalfW
    val bridgeW = g.bridgeHalfW * 2f
    val bridgeH = g.bridgeBottomY - g.rampBottomY
    val radius = CornerRadius(3.dp.toPx(), 3.dp.toPx())

    drawRoundRect(cache.bridgeBrush, Offset(bridgeLeft, g.rampBottomY), Size(bridgeW, bridgeH), radius)

    // Masonry stone courses
    val stoneWallTop = g.rampBottomY + bridgeH * 0.56f
    val stoneRowH = (g.bridgeBottomY - stoneWallTop) / 2f
    val cols = 6
    val blockW = bridgeW / cols
    for (row in 0..1) {
        val y = stoneWallTop + row * stoneRowH
        val offset = if (row % 2 == 1) blockW * 0.5f else 0f
        for (c in 0..cols) {
            val bx = (bridgeLeft + c * blockW - offset).coerceAtLeast(bridgeLeft)
            val bw = (bridgeLeft + (c + 1) * blockW - offset).coerceAtMost(bridgeLeft + bridgeW) - bx
            if (bw > 2.dp.toPx()) {
                drawRect(Color(0xFF28221E).copy(alpha = 0.65f), Offset(bx, y), Size(bw, stoneRowH), style = Stroke(width = 0.8.dp.toPx()))
                drawLine(Color(0xFFA8998E).copy(alpha = 0.45f), Offset(bx + 1.dp.toPx(), y + 1.dp.toPx()), Offset(bx + bw - 1.dp.toPx(), y + 1.dp.toPx()), 0.6.dp.toPx())
            }
        }
    }

    val consoleW = bridgeW * 0.60f
    val consoleLeft = g.centerX - consoleW * 0.5f
    val consoleTop = g.rampBottomY + 2.dp.toPx()
    val consoleH = bridgeH * 0.52f
    val plateRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx())

    drawRoundRect(cache.consoleBrush, Offset(consoleLeft, consoleTop), Size(consoleW, consoleH), plateRadius)
    drawRoundRect(Color(0xFF9C94A6).copy(alpha = 0.6f), Offset(consoleLeft, consoleTop), Size(consoleW, consoleH), plateRadius, style = Stroke(width = 0.75.dp.toPx()))

    val slotGap = 4.dp.toPx()
    val slotsPad = 8.dp.toPx()
    val slotW = (consoleW - slotsPad * 2f - slotGap * (maxDrops - 1)) / maxDrops
    val slotH = (consoleH * 0.28f).coerceAtLeast(6.dp.toPx())
    val slotY = consoleTop + 4.dp.toPx()
    val slotInset = 1.dp.toPx()
    val slotCorner = CornerRadius(slotH * 0.5f, slotH * 0.5f)
    for (i in 0 until maxDrops) {
        val sx = consoleLeft + slotsPad + i * (slotW + slotGap)
        drawRoundRect(Color(0xFF17080B), Offset(sx, slotY), Size(slotW, slotH), slotCorner)
        drawRoundRect(cache.dropSlotBrush, Offset(sx + slotInset, slotY + slotInset), Size(slotW - slotInset * 2f, slotH - slotInset * 2f), slotCorner)
    }

    drawText(
        textLayoutResult = labels.dropMeter,
        topLeft = Offset(g.centerX - labels.dropMeter.size.width * 0.5f, consoleTop + consoleH - labels.dropMeter.size.height - 3.dp.toPx()),
    )

    // Left & Right WAVE digital displays
    val waveBoxW = bridgeW * 0.165f
    val waveBoxH = consoleH * 0.96f
    val boxPad = 3.dp.toPx()
    val waveBoxRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
    val totalTextH = labels.waveTitle.size.height + labels.waveNumber.size.height + 1.dp.toPx()
    val textStartY = consoleTop + (waveBoxH - totalTextH) * 0.5f

    listOf(bridgeLeft + boxPad, bridgeLeft + bridgeW - waveBoxW - boxPad).forEach { wx ->
        drawRoundRect(Color(0xFF0A0C10), Offset(wx, consoleTop), Size(waveBoxW, waveBoxH), waveBoxRadius)
        drawRoundRect(Color(0xFF7D8A96), Offset(wx, consoleTop), Size(waveBoxW, waveBoxH), waveBoxRadius, style = Stroke(width = 0.7.dp.toPx()))
        drawText(labels.waveTitle, topLeft = Offset(wx + (waveBoxW - labels.waveTitle.size.width) * 0.5f, textStartY))
        drawText(labels.waveNumber, topLeft = Offset(wx + (waveBoxW - labels.waveNumber.size.width) * 0.5f, textStartY + labels.waveTitle.size.height + 1.dp.toPx()))
    }
}

private fun DrawScope.drawDeckGridLines(g: PlayfieldGeometry) {
    val deckDrop = 6.dp.toPx()
    listOf(-1f, 1f).forEach { dir ->
        val innerX = g.centerX + dir * g.wellHalfW
        val outerTopX = g.centerX + dir * (g.deckOuterHalfW * 0.84f)
        val outerBotX = g.centerX + dir * g.deckOuterHalfW
        for (r in 1..4) {
            val t = r / 5f
            val y = g.deckTopY + deckDrop + (g.wellBottomY - g.deckTopY - deckDrop) * t
            val outerX = outerTopX + (outerBotX - outerTopX) * t
            drawLine(Color(0xFF3F77A8).copy(alpha = 0.45f), Offset(innerX, y), Offset(outerX, y), 0.6.dp.toPx())
        }
    }
}

private fun DrawScope.drawWellGridAndPads(
    g: PlayfieldGeometry,
    cache: StaticCabinetCache,
    activeCol: Int,
) {
    drawRect(cache.wellBrush, Offset(g.wellLeft, g.wellTopY), Size(g.wellW, g.gridH))

    for (c in 1..4) {
        val x = g.wellLeft + c * g.colW
        drawLine(Color(0xFF425263).copy(alpha = 0.45f), Offset(x, g.wellTopY), Offset(x, g.wellTopY + g.gridH), 0.7.dp.toPx())
    }
    for (r in 1..4) {
        val y = g.wellTopY + r * g.rowH
        drawLine(Color(0xFF425263).copy(alpha = 0.28f), Offset(g.wellLeft, y), Offset(g.wellLeft + g.wellW, y), 0.55.dp.toPx())
    }

    val floorY = g.wellTopY + g.gridH
    drawRect(cache.floorBrush, Offset(g.wellLeft, floorY), Size(g.wellW, g.padRowH))
    for (c in 0 until 5) {
        val colLeft = g.wellLeft + c * g.colW
        drawLine(Color(0xFF2B2420), Offset(colLeft, floorY), Offset(colLeft, g.wellBottomY), 0.75.dp.toPx())

        val isActive = c == activeCol
        val ovalW = g.colW * 0.72f
        val ovalH = g.padRowH * 0.56f
        val ovalLeft = colLeft + (g.colW - ovalW) * 0.5f
        val ovalTop = floorY + (g.padRowH - ovalH) * 0.5f

        drawOval(if (isActive) Color(0xFF39FF6E) else Color(0xFF0A2433), Offset(ovalLeft, ovalTop), Size(ovalW, ovalH))
        drawOval(if (isActive) Color(0xFFD6FFE0) else Color(0xFF2CD8FF), Offset(ovalLeft, ovalTop), Size(ovalW, ovalH), style = Stroke(width = 1.dp.toPx()))
    }
}

private fun DrawScope.drawGuardRails(g: PlayfieldGeometry, cache: StaticCabinetCache) {
    val railW = 6.dp.toPx()
    val capH = 13.dp.toPx()
    val postTop = g.wellTopY - 6.dp.toPx()
    val postH = g.wellBottomY - postTop
    val capRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())

    listOf(-1f, 1f).forEach { dir ->
        val railLeft = if (dir < 0f) g.centerX - g.wellHalfW - railW else g.centerX + g.wellHalfW
        drawRect(Color(0xFFDDE3EA), Offset(railLeft, postTop + capH), Size(railW, postH - capH))

        val stripeCount = 5
        val stripeStep = (postH - capH) / stripeCount
        for (s in 0 until stripeCount) {
            if (s % 2 == 1) {
                drawRect(Color(0xFF2B3038), Offset(railLeft, postTop + capH + s * stripeStep), Size(railW, stripeStep * 0.65f))
            }
        }
        drawRoundRect(cache.railCapBrush, Offset(railLeft - 0.5.dp.toPx(), postTop), Size(railW + 1.dp.toPx(), capH), capRadius)
    }
}

private fun DrawScope.drawBottomStoneFooter(
    g: PlayfieldGeometry,
    cache: StaticCabinetCache,
    labels: CabinetTextLayouts,
) {
    val left = g.centerX - g.deckOuterHalfW
    val width = g.deckOuterHalfW * 2f
    val height = g.footerBottomY - g.wellBottomY
    val outerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
    val plaqueRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())

    drawRoundRect(cache.footerBrush, Offset(left, g.wellBottomY), Size(width, height), outerRadius)

    val plaqueW = width * 0.46f
    val plaqueLeft = g.centerX - plaqueW * 0.5f
    val plaquePad = 1.5.dp.toPx()
    drawRoundRect(Color(0xFF090A0E), Offset(plaqueLeft, g.wellBottomY + plaquePad), Size(plaqueW, height - plaquePad * 2f), plaqueRadius)
    drawRoundRect(Color(0xFF8C97A6), Offset(plaqueLeft, g.wellBottomY + plaquePad), Size(plaqueW, height - plaquePad * 2f), plaqueRadius, style = Stroke(width = 0.75.dp.toPx()))

    val leftCenterX = plaqueLeft + plaqueW * 0.30f
    val stackedH = labels.klaxs.size.height + labels.toGo.size.height + 1.dp.toPx()
    val labelsTopY = g.wellBottomY + (height - stackedH) * 0.5f

    drawText(labels.klaxs, topLeft = Offset(leftCenterX - labels.klaxs.size.width * 0.5f, labelsTopY))
    drawText(labels.toGo, topLeft = Offset(leftCenterX - labels.toGo.size.width * 0.5f, labelsTopY + labels.klaxs.size.height + 1.dp.toPx()))
    drawLine(
        color = Color(0xFF4F5863),
        start = Offset(plaqueLeft + plaqueW * 0.58f, g.wellBottomY + 3.dp.toPx()),
        end = Offset(plaqueLeft + plaqueW * 0.58f, g.footerBottomY - 3.dp.toPx()),
        strokeWidth = 0.75.dp.toPx(),
    )
    drawText(
        textLayoutResult = labels.klaxsCount,
        topLeft = Offset(
            plaqueLeft + plaqueW * 0.79f - labels.klaxsCount.size.width * 0.5f,
            g.wellBottomY + (height - labels.klaxsCount.size.height) * 0.5f,
        ),
    )
}

private fun DrawScope.drawPaddleAndStack(
    g: PlayfieldGeometry,
    scratch: KlaxBrickScratch,
    paddleCol: Int,
    stackedColors: List<KlaxBlockPalette>,
) {
    val paddleLeft = g.wellLeft + paddleCol * g.colW + (g.colW - g.canonicalBrickW) * 0.5f
    val paddleH = 9.dp.toPx()
    val paddlePad = 1.dp.toPx()

    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFFD6DCE5), Color(0xFF6B7482), Color(0xFF323842)),
            startY = g.paddleBaseY - paddleH,
            endY = g.paddleBaseY,
        ),
        topLeft = Offset(paddleLeft - paddlePad, g.paddleBaseY - paddleH),
        size = Size(g.canonicalBrickW + paddlePad * 2f, paddleH),
        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
    )
    drawRoundRect(
        color = Color(0xFF2BFF63),
        topLeft = Offset(paddleLeft + 3.dp.toPx(), g.paddleBaseY - paddleH + 2.5.dp.toPx()),
        size = Size(g.canonicalBrickW - 6.dp.toPx(), 3.5.dp.toPx()),
        cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
    )

    val stackCenterX = paddleLeft + g.canonicalBrickW * 0.5f
    val stackPitch = g.canonicalBrickH * 0.72f
    for (idx in stackedColors.indices) {
        val brickBottomY = (g.paddleBaseY - paddleH - 0.5.dp.toPx()) - (idx * stackPitch)
        draw3DCuboidBrick(
            scratch = scratch,
            centerX = stackCenterX,
            bottomY = brickBottomY,
            screenCenterX = g.centerX,
            width = g.canonicalBrickW,
            height = g.canonicalBrickH,
            tileColor = stackedColors[idx],
            tumbleAngleRad = 0f,
            viewPitchRad = 0.45f,
        )
    }
}

private fun DrawScope.drawRampBrick(
    brick: RampBrick,
    g: PlayfieldGeometry,
    scratch: KlaxBrickScratch,
) {
    val p = brick.progress.coerceIn(0f, 1f)
    val visualP = 0.35f * p + 0.65f * (p * p)
    val y = g.rampTopY + (g.rampBottomY - g.rampTopY) * visualP
    val minScale = g.rampTopHalfW / g.rampBottomHalfW
    val scale = minScale + (1f - minScale) * visualP

    val halfW = g.rampBottomHalfW * scale
    val laneWidth = (halfW * 2f) / 5f
    val brickW = g.canonicalBrickW * scale
    val brickH = g.canonicalBrickH * scale
    val brickCenterX = (g.centerX - halfW) + (brick.lane + 0.5f) * laneWidth
    val alpha = (p / 0.10f).coerceIn(0.25f, 1f)
    val angleRad = (brick.tumblePhase * 2f * PI).toFloat()

    drawOval(
        color = Color.Black.copy(alpha = 0.38f * alpha),
        topLeft = Offset(brickCenterX - brickW * 0.46f, y - brickH * 0.14f),
        size = Size(brickW * 0.92f, brickH * 0.24f),
    )

    draw3DCuboidBrick(
        scratch = scratch,
        centerX = brickCenterX,
        bottomY = y,
        screenCenterX = g.centerX,
        width = brickW,
        height = brickH,
        tileColor = brick.color,
        tumbleAngleRad = angleRad,
        viewPitchRad = 0.48f,
        alpha = alpha,
    )
}

private fun DrawScope.drawFallingBrick(
    brick: RampBrick,
    g: PlayfieldGeometry,
    scratch: KlaxBrickScratch,
) {
    val t = brick.fallTime
    val alpha = (1f - ((t - 0.32f) / 0.38f)).coerceIn(0f, 1f)
    if (alpha <= 0.01f) return

    val laneWidth = (g.rampBottomHalfW * 2f) / 5f
    val brickCenterX = (g.centerX - g.rampBottomHalfW) + (brick.lane + 0.5f) * laneWidth
    val dropOffsetY = (g.fallInitialVelPx * t) + (0.5f * g.fallGravityPx * t * t)
    val angleRad = (brick.tumblePhase * 2f * PI).toFloat()

    draw3DCuboidBrick(
        scratch = scratch,
        centerX = brickCenterX,
        bottomY = g.rampBottomY + dropOffsetY,
        screenCenterX = g.centerX,
        width = g.canonicalBrickW,
        height = g.canonicalBrickH,
        tileColor = brick.color,
        tumbleAngleRad = angleRad,
        viewPitchRad = 0.48f,
        alpha = alpha,
    )
}

private fun measureCabinetLabels(
    textMeasurer: TextMeasurer,
    dropMeterText: String,
    waveTitleText: String,
    waveNumber: Int,
    klaxsText: String,
    toGoText: String,
    klaxsToGo: Int,
): CabinetTextLayouts = CabinetTextLayouts(
    dropMeter = textMeasurer.measure(
        text = dropMeterText,
        style = TextStyle(
            color = Color(0xFFEBE7F5),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.sp,
        ),
    ),
    waveTitle = textMeasurer.measure(
        text = waveTitleText,
        style = TextStyle(
            color = Color(0xFFD7E0E8),
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
        ),
    ),
    waveNumber = textMeasurer.measure(
        text = waveNumber.toString(),
        style = TextStyle(
            color = Color(0xFF3BFF7A),
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace,
        ),
    ),
    klaxs = textMeasurer.measure(
        text = klaxsText,
        style = TextStyle(
            color = Color(0xFF39FF6E),
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace,
        ),
    ),
    toGo = textMeasurer.measure(
        text = toGoText,
        style = TextStyle(
            color = Color(0xFFFF4D4D),
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
        ),
    ),
    klaxsCount = textMeasurer.measure(
        text = klaxsToGo.toString(),
        style = TextStyle(
            color = Color(0xFFFF3636),
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace,
        ),
    ),
)
