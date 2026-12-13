package com.example.klax_clone.ui.start

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 21st-century 3D-shaded brick palette faithful to classic Klax colors.
 */
enum class KlaxBlockPalette(
    val frontTop: Color,
    val frontBottom: Color,
    val topFace: Color,
    val trayInner: Color,
    val sideFace: Color,
    val specular: Color,
) {
    MAGENTA(
        frontTop = Color(0xFFFF4EC6),
        frontBottom = Color(0xFFB3147E),
        topFace = Color(0xFFFF82D8),
        trayInner = Color(0xFF9C0E6B),
        sideFace = Color(0xFF870B5B),
        specular = Color(0xFFFFC9EE),
    ),
    CYAN(
        frontTop = Color(0xFF2AF0FF),
        frontBottom = Color(0xFF0A85A8),
        topFace = Color(0xFF7BF7FF),
        trayInner = Color(0xFF09708F),
        sideFace = Color(0xFF075973),
        specular = Color(0xFFD6FCFF),
    ),
    YELLOW(
        frontTop = Color(0xFFFFE53B),
        frontBottom = Color(0xFFC28E00),
        topFace = Color(0xFFFFF176),
        trayInner = Color(0xFFA87800),
        sideFace = Color(0xFF8C6200),
        specular = Color(0xFFFFFBE0),
    ),
    GREEN(
        frontTop = Color(0xFF4BFF6F),
        frontBottom = Color(0xFF109133),
        topFace = Color(0xFF8CFFA3),
        trayInner = Color(0xFF0D7528),
        sideFace = Color(0xFF09591E),
        specular = Color(0xFFD9FFE1),
    ),
    ORANGE(
        frontTop = Color(0xFFFF8833),
        frontBottom = Color(0xFFB84200),
        topFace = Color(0xFFFFAC6E),
        trayInner = Color(0xFF993500),
        sideFace = Color(0xFF7A2800),
        specular = Color(0xFFFFDEC7),
    ),
}

/**
 * Represents a brick sliding and tumbling down the 5-lane ramp and falling off the end.
 */
data class RampBrick(
    val id: Int,
    val lane: Int,
    val color: KlaxBlockPalette,
    val progress: Float,
    val fallTime: Float = 0f,
    val tumblePhase: Float = 0f,
    val speed: Float = 0.28f,
)

/**
 * Reusable scratch buffers for [draw3DCuboidBrick] to avoid per-frame GC allocations
 * during 60-120 Hz canvas rendering.
 */
class KlaxBrickScratch {
    val camZ = FloatArray(8)
    val projX = FloatArray(8)
    val projY = FloatArray(8)
    val visibleFaces = IntArray(6)
    val visibleDepths = FloatArray(6)
    val visibleBrightness = FloatArray(6)
    val facePath = Path()
    val trayPath = Path()
}

private val VertXSigns = floatArrayOf(-1f, 1f, 1f, -1f, -1f, 1f, 1f, -1f)
private val VertYSigns = floatArrayOf(-1f, -1f, 1f, 1f, -1f, -1f, 1f, 1f)
private val VertZSigns = floatArrayOf(1f, 1f, 1f, 1f, -1f, -1f, -1f, -1f)

private val CuboidFaces = arrayOf(
    intArrayOf(0, 1, 2, 3), // 0: Front (+Z)
    intArrayOf(5, 4, 7, 6), // 1: Back (-Z)
    intArrayOf(3, 2, 6, 7), // 2: Top (+Y, recessed Klax tray)
    intArrayOf(4, 5, 1, 0), // 3: Bottom (-Y, recessed Klax tray)
    intArrayOf(1, 5, 6, 2), // 4: Right (+X)
    intArrayOf(4, 0, 3, 7), // 5: Left (-X)
)

private val FaceNormalsX = floatArrayOf(0f, 0f, 0f, 0f, 1f, -1f)
private val FaceNormalsY = floatArrayOf(0f, 0f, 1f, -1f, 0f, 0f)
private val FaceNormalsZ = floatArrayOf(1f, -1f, 0f, 0f, 0f, 0f)

private const val LIGHT_X = -0.24f
private const val LIGHT_Y = 0.78f
private const val LIGHT_Z = 0.58f
private val LIGHT_LEN = sqrt((LIGHT_X * LIGHT_X) + (LIGHT_Y * LIGHT_Y) + (LIGHT_Z * LIGHT_Z))

/**
 * Renders a true 3D cuboid Klax brick rotated around its horizontal X-axis (end-over-end tumble),
 * anchored so its lowest corner rests cleanly on [bottomY], with screen-space backface culling,
 * one-point perspective toward [screenCenterX], directional lighting, and 3D recessed tray faces.
 */
fun DrawScope.draw3DCuboidBrick(
    scratch: KlaxBrickScratch,
    centerX: Float,
    bottomY: Float,
    screenCenterX: Float,
    width: Float,
    height: Float,
    tileColor: KlaxBlockPalette,
    tumbleAngleRad: Float,
    viewPitchRad: Float,
    alpha: Float = 1f,
) {
    val hx = width * 0.46f
    val hy = height * 0.36f
    val hz = height * 0.31f

    val cosT = cos(tumbleAngleRad)
    val sinT = sin(tumbleAngleRad)
    val cosV = cos(viewPitchRad)
    val sinV = sin(viewPitchRad)

    // Shift center up so the lowest rolling corner stays planted on bottomY
    val supportHeight = (hy * abs(cosT)) + (hz * abs(sinT))
    val focal = (width * 9.5f).coerceAtLeast(120.dp.toPx())
    val xOffsetFromScreenCenter = centerX - screenCenterX

    for (i in 0 until 8) {
        val vx = VertXSigns[i] * hx
        val vy = VertYSigns[i] * hy
        val vz = VertZSigns[i] * hz

        val yT = (vy * cosT - vz * sinT) + supportHeight
        val zT = vy * sinT + vz * cosT

        val yC = yT * cosV - zT * sinV
        val zC = yT * sinV + zT * cosV
        scratch.camZ[i] = zC

        val persp = focal / (focal - zC)
        scratch.projX[i] = centerX + (vx * persp) + (xOffsetFromScreenCenter * (persp - 1f))
        scratch.projY[i] = bottomY - (yC * persp)
    }

    val totalRot = tumbleAngleRad + viewPitchRad
    val cosR = cos(totalRot)
    val sinR = sin(totalRot)

    // Collect front-facing quads via 2D screen-space cross product (negative = front-facing)
    var visibleCount = 0
    for (f in 0 until 6) {
        val idx = CuboidFaces[f]
        val i0 = idx[0]
        val i1 = idx[1]
        val i2 = idx[2]
        val i3 = idx[3]

        val cross = ((scratch.projX[i1] - scratch.projX[i0]) * (scratch.projY[i2] - scratch.projY[i0])) -
            ((scratch.projY[i1] - scratch.projY[i0]) * (scratch.projX[i2] - scratch.projX[i0]))
        if (cross < -0.5f) {
            val nxC = FaceNormalsX[f]
            val nyC = FaceNormalsY[f] * cosR - FaceNormalsZ[f] * sinR
            val nzC = FaceNormalsY[f] * sinR + FaceNormalsZ[f] * cosR

            val avgZ = (scratch.camZ[i0] + scratch.camZ[i1] + scratch.camZ[i2] + scratch.camZ[i3]) * 0.25f
            val ndotl = ((nxC * LIGHT_X + nyC * LIGHT_Y + nzC * LIGHT_Z) / LIGHT_LEN).coerceIn(0f, 1f)

            scratch.visibleFaces[visibleCount] = f
            scratch.visibleDepths[visibleCount] = avgZ
            scratch.visibleBrightness[visibleCount] = 0.34f + 0.66f * ndotl
            visibleCount++
        }
    }

    // Insertion sort up to 3-4 visible faces back-to-front (zero allocations)
    for (i in 1 until visibleCount) {
        val keyFace = scratch.visibleFaces[i]
        val keyDepth = scratch.visibleDepths[i]
        val keyBright = scratch.visibleBrightness[i]
        var j = i - 1
        while (j >= 0 && scratch.visibleDepths[j] > keyDepth) {
            scratch.visibleFaces[j + 1] = scratch.visibleFaces[j]
            scratch.visibleDepths[j + 1] = scratch.visibleDepths[j]
            scratch.visibleBrightness[j + 1] = scratch.visibleBrightness[j]
            j--
        }
        scratch.visibleFaces[j + 1] = keyFace
        scratch.visibleDepths[j + 1] = keyDepth
        scratch.visibleBrightness[j + 1] = keyBright
    }

    val strokeWidthPx = 0.6.dp.toPx()
    for (k in 0 until visibleCount) {
        val faceIndex = scratch.visibleFaces[k]
        val brightness = scratch.visibleBrightness[k]
        val idx = CuboidFaces[faceIndex]
        val i0 = idx[0]
        val i1 = idx[1]
        val i2 = idx[2]
        val i3 = idx[3]

        val baseColor = when (faceIndex) {
            2, 3 -> lerp(tileColor.frontBottom, tileColor.topFace, brightness)
            4, 5 -> lerp(tileColor.sideFace, tileColor.frontTop, brightness * 0.7f)
            else -> lerp(tileColor.sideFace, tileColor.frontTop, brightness)
        }

        val x0 = scratch.projX[i0]
        val y0 = scratch.projY[i0]
        val x1 = scratch.projX[i1]
        val y1 = scratch.projY[i1]
        val x2 = scratch.projX[i2]
        val y2 = scratch.projY[i2]
        val x3 = scratch.projX[i3]
        val y3 = scratch.projY[i3]

        scratch.facePath.reset()
        scratch.facePath.moveTo(x0, y0)
        scratch.facePath.lineTo(x1, y1)
        scratch.facePath.lineTo(x2, y2)
        scratch.facePath.lineTo(x3, y3)
        scratch.facePath.close()
        drawPath(path = scratch.facePath, color = baseColor.copy(alpha = alpha))

        // Project recessed Klax tray onto Top (+Y) and Bottom (-Y) faces
        if (faceIndex == 2 || faceIndex == 3) {
            drawProjectedTray(
                path = scratch.trayPath,
                x0 = x0, y0 = y0,
                x1 = x1, y1 = y1,
                x2 = x2, y2 = y2,
                x3 = x3, y3 = y3,
                color = lerp(tileColor.sideFace, tileColor.trayInner, brightness).copy(alpha = alpha),
            )
        }

        drawPath(
            path = scratch.facePath,
            color = tileColor.specular.copy(alpha = (0.35f + 0.30f * brightness) * alpha),
            style = Stroke(width = strokeWidthPx),
        )
    }
}

private fun DrawScope.drawProjectedTray(
    path: Path,
    x0: Float, y0: Float,
    x1: Float, y1: Float,
    x2: Float, y2: Float,
    x3: Float, y3: Float,
    color: Color,
) {
    val u0 = 0.16f
    val u1 = 0.84f
    val v0 = 0.20f
    val v1 = 0.80f

    path.reset()
    path.moveTo(bilerp(x0, x1, x3, x2, u0, v0), bilerp(y0, y1, y3, y2, u0, v0))
    path.lineTo(bilerp(x0, x1, x3, x2, u1, v0), bilerp(y0, y1, y3, y2, u1, v0))
    path.lineTo(bilerp(x0, x1, x3, x2, u1, v1), bilerp(y0, y1, y3, y2, u1, v1))
    path.lineTo(bilerp(x0, x1, x3, x2, u0, v1), bilerp(y0, y1, y3, y2, u0, v1))
    path.close()
    drawPath(path = path, color = color)
}

private fun bilerp(p00: Float, p10: Float, p01: Float, p11: Float, u: Float, v: Float): Float {
    val top = p00 + (p10 - p00) * u
    val bot = p01 + (p11 - p01) * u
    return top + (bot - top) * v
}
