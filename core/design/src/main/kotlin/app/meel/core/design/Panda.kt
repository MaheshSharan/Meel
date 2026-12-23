package app.meel.core.design

import android.graphics.Paint
import android.graphics.Typeface
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** What Meelo, the mascot, is doing. */
enum class PandaPose { RUN, WAVE, CHEER, SLEEP, STAND }

private const val WIDTH = 250f
private const val HEIGHT = 262f
private const val LINE = 4f

/** Cartoon speed, about 30 drawings a second, so the screen need not run at full rate. */
private const val FRAME_MILLIS = 33L
private val Ink = Color(0xFF0E0F12)
private val Fur = Color(0xFF33343B)
private val FurLight = Color(0xFF4B4D57)
private val FurDark = Color(0xFF26272C)
private val Shade = Color(0xFFD5D8E0)
private val Blue = Color(0xFF1E88F5)
private val BlueDark = Color(0xFF1463BE)
private val BlueLight = Color(0xFF7CC0FF)
private val Tongue = Color(0xFFF0697A)
private val Gold = Color(0xFFF6B73C)
private val GoldDark = Color(0xFFD98E1B)
private val GoldLight = Color(0xFFFFD774)
private val Party = listOf(Color(0xFF4FB8A8), Gold, Tongue, Color(0xFF6DAAFB))

private fun svg(data: String) = PathParser().parsePathString(data).toPath()

private val Head = ovalPath(124f, 80f, 60f, 50f)
private val Band = svg("M54,64Q124,32 194,62L194,42Q124,8 54,44Z")
private val BandShine = svg("M62,52Q124,20 186,50")
private val Nose = svg("M118,95Q127,91 136,95Q134,103 127,104Q120,103 118,95Z")
private val Laugh = svg("M112,107Q127,112 142,106Q141,125 128,126Q114,125 112,107Z")
private val Smile = svg("M127,104L127,108M115,108Q121,116 127,108Q133,116 139,108")
private val Waist = svg("M60,186Q122,202 186,182")
private val BelowWaist = svg("M40,184Q122,204 206,180L206,270L40,270Z")
private val Crease = svg("M121,208Q122,200 126,196")
private val Ribbons = svg("M136,192L128,214L137,210L142,218L148,196ZM152,192L160,214L151,210L146,218L140,196Z")
private val Streamer = svg("M-7,0Q-3,-6 0,0Q3,6 7,0")
private val Scroll = svg("M26,14Q124,-10 222,14L222,46Q124,22 26,46Z")
private val ScrollTails = svg("M30,22L6,26L16,42L4,58L38,52ZM218,22L242,26L232,42L244,58L210,52Z")
private val ScrollLine = svg("M34,40Q124,17 214,40")
private val Confetti = listOf(
    Triple(24f, 60f, 20f), Triple(60f, 20f, -30f), Triple(100f, 6f, 40f), Triple(150f, 6f, 10f), Triple(196f, 22f, 50f),
    Triple(226f, 66f, -20f), Triple(16f, 112f, 60f), Triple(232f, 116f, 30f), Triple(30f, 168f, -40f), Triple(218f, 176f, 20f),
)

/** Limb angles in degrees: 0 points down, 90 points forward. Pairs are upper and lower part. */
private class Joints(
    val armNear: Pair<Float, Float>,
    val armFar: Pair<Float, Float>,
    val legNear: Pair<Float, Float> = -4f to -2f,
    val legFar: Pair<Float, Float> = 8f to 2f,
    val bob: Float = 0f,
    val tilt: Float = 0f,
    val head: Float = 0f,
    val eyes: Eyes = Eyes.OPEN,
    val isLaughing: Boolean = false,
    val isRunner: Boolean = false,
    val hasBand: Boolean = true,
    /** Bare fur, medal and confetti. */
    val isParty: Boolean = false,
)

private enum class Eyes { OPEN, SHUT, HAPPY }

/**
 * Drawn from shapes, so it stays sharp at any size and costs no image memory. It only moves when [isMoving].
 * With [banner] a cheering panda holds up a golden sign with that text.
 */
@Composable
fun Panda(pose: PandaPose, modifier: Modifier = Modifier, isMoving: Boolean = true, banner: String? = null) {
    val context = LocalContext.current
    var phase by remember(pose) { mutableFloatStateOf(if (pose == PandaPose.RUN) 4.4f else 1.3f) }
    LaunchedEffect(pose, isMoving) {
        val isMotionOff = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        if (!isMoving || isMotionOff) return@LaunchedEffect
        val cycle = if (pose == PandaPose.RUN) 620 else 2_400
        while (true) {
            phase = (SystemClock.uptimeMillis() % cycle) / cycle.toFloat() * (2 * PI).toFloat()
            delay(FRAME_MILLIS)
        }
    }
    val top = if (banner == null) 0f else 44f
    Canvas(modifier.aspectRatio(WIDTH / (HEIGHT + top))) {
        val joints = joints(pose, phase, banner != null)
        scale(size.width / WIDTH, Offset.Zero) {
            translate(0f, top) { panda(joints) }
            if (banner != null) sign(banner)
        }
    }
}

private fun joints(pose: PandaPose, t: Float, hasSign: Boolean): Joints {
    val s = sin(t)
    return when (pose) {
        PandaPose.RUN -> {
            fun knee(angle: Float) = max(0f, -cos(angle)) * 70 + 14
            Joints(
                armNear = -52 * s - 14 to -52 * s + 62, armFar = 52 * s + 14 to 52 * s + 96,
                legNear = 54 * s + 8 to 54 * s + 8 - knee(t), legFar = -52 * s + 8 to -52 * s + 8 - knee(t + PI.toFloat()),
                bob = -6 * abs(cos(t)), tilt = 8f, head = -5f, isLaughing = true, isRunner = true,
            )
        }
        PandaPose.WAVE -> Joints(
            -34f to -10f, 112f to 156 + 14 * sin(2 * t), 26f to 14f, -24f to -44f, tilt = 2f, head = 2 + 2 * s, isLaughing = true, hasBand = false,
        )
        PandaPose.CHEER -> {
            val hop = if (hasSign) 0f else abs(sin(t * 2))
            Joints(
                -118 - 5 * s to -168 - 6 * s, 118 + 5 * s to 168 + 6 * s, -6f to -2f, 8f to 2f, bob = -10 * hop,
                eyes = if (hasSign) Eyes.OPEN else Eyes.HAPPY, isLaughing = true, isParty = true, hasBand = hasSign,
            )
        }
        PandaPose.SLEEP -> Joints(-20f to 14f, 20f to -10f, bob = 1.5f * s, head = -8 + 2 * s, eyes = Eyes.SHUT)
        PandaPose.STAND -> Joints(-26f to -2f, 24f to -4f, head = 2 * s, eyes = if (t > 6.05f) Eyes.SHUT else Eyes.OPEN)
    }
}

private fun DrawScope.panda(j: Joints) {
    oval(120f, 252f, if (j.isRunner) 44f else 56f, 6f, Color.Black.copy(alpha = 0.22f))
    if (j.isRunner) {
        for ((x, y, length) in listOf(Triple(10f, 156f, 26f), Triple(2f, 172f, 36f), Triple(2f, 218f, 32f), Triple(10f, 234f, 22f))) {
            drawLine(Color(0x99A9B4C4), Offset(x, y), Offset(x + length, y), 3f, StrokeCap.Round)
        }
    }
    translate(0f, j.bob) {
        rotate(j.tilt, Offset(120f, 170f)) {
            val hasShorts = !j.isParty
            val near = Offset(101f, 204f)
            val rx = if (hasShorts) 48f else 51f
            val ry = if (hasShorts) 46f else 50f
            val torso = ovalPath(120f, 166f, rx, ry)
            arm(Offset(158f, 150f), j.armFar, j.isParty)
            leg(Offset(139f, 204f), j.legFar, j, isFar = true)
            if (hasShorts) oval(74f, 190f, 9f, 9f, Color.White, isOutlined = true)
            oval(120f, 166f, rx, ry, Fur, isOutlined = true)
            leg(near, j.legNear, j, isFar = false)
            oval(120f, 166f, rx, ry, Fur)
            if (!hasShorts) thigh(near, j.legNear.first, hasShorts = false, isFar = false)
            clipPath(torso) {
                oval(124f, 190f, 48f, 42f, Shade)
                oval(129f, 186f, 46f, 42f, Color.White)
                if (hasShorts) drawPath(BelowWaist, Blue)
            }
            if (hasShorts) {
                clipPath(BelowWaist) { thigh(near, j.legNear.first, hasShorts = true, isFar = false) }
                clipPath(ovalPath(120f, 166f, rx + LINE, ry)) { line(Waist, LINE, Ink) }
                line(Crease, 3f, BlueDark)
            }
            rotate(j.head, Offset(124f, 128f)) { head(j) }
            if (j.isParty && !j.hasBand) medal()
            arm(Offset(84f, 150f), j.armNear, j.isParty)
        }
    }
    if (j.isParty && !j.hasBand) {
        Confetti.forEachIndexed { i, (x, y, turn) ->
            translate(x, y) {
                rotate(turn, Offset.Zero) {
                    val color = Party[i % Party.size]
                    if (i % 2 == 0) drawLine(color, Offset(-5f, 0f), Offset(5f, 0f), 4f, StrokeCap.Round) else line(Streamer, 4f, color)
                }
            }
        }
    }
}

private fun DrawScope.head(j: Joints) {
    for (x in listOf(84f, 164f)) {
        oval(x, 38f, 17f, 17f, Fur, isOutlined = true)
        oval(x, 40f, 9f, 9f, FurDark)
    }
    oval(124f, 80f, 60f, 50f, Shade, isOutlined = true)
    clipPath(Head) {
        oval(128f, 74f, 60f, 50f, Color.White)
        if (j.hasBand) {
            drawPath(Band, Blue)
            line(Band, LINE, Ink)
            line(BandShine, 3f, BlueLight)
        }
    }
    rotate(28f, Offset(99f, 84f)) { oval(99f, 84f, 18f, 21f, Fur) }
    rotate(-28f, Offset(152f, 84f)) { oval(152f, 84f, 18f, 21f, Fur) }
    if (j.eyes == Eyes.OPEN) {
        for (x in listOf(103f, 149f)) {
            oval(x, 83f, 10f, 10.5f, Color.White)
            oval(x + 1, 83f, 7.6f, 8.2f, Ink)
            oval(x + 3.5f, 79.5f, 3f, 3f, Color.White)
            oval(x - 2, 87f, 1.6f, 1.6f, Color.White)
        }
    } else {
        for (x in listOf(102f, 150f)) {
            val (ends, middle) = if (j.eyes == Eyes.HAPPY) 86f to 74f else 82f to 91f
            bend(Offset(x - 9, ends), Offset(x, middle), Offset(x + 9, ends), 4f, Color.White)
        }
    }
    drawPath(Nose, Ink)
    if (j.isLaughing) {
        drawPath(Laugh, Ink)
        clipPath(Laugh) { oval(128f, 124f, 9f, 7f, Tongue) }
        line(Laugh, 2.5f, Ink)
    } else {
        line(Smile, 3.2f, Ink)
    }
}

private fun DrawScope.arm(shoulder: Offset, angles: Pair<Float, Float>, isOpen: Boolean) {
    val elbow = shoulder.reach(angles.first, 34f)
    val hand = elbow.reach(angles.second, 32f)
    bend(shoulder, elbow, hand, 28f + LINE * 2, Ink)
    oval(hand.x, hand.y, 16f, 16f, Fur, isOutlined = true)
    bend(shoulder, elbow, hand, 28f, Fur)
    oval(hand.x, hand.y, 16f, 16f, Fur)
    if (isOpen) {
        oval(hand.x, hand.y + 3, 6f, 5f, FurLight)
        for (shift in listOf(-7f, 0f, 7f)) oval(hand.x + shift, hand.y - if (shift == 0f) 8f else 6f, 2.6f, 2.6f, FurLight)
    } else {
        bend(shoulder - Offset(6f, 4f), elbow - Offset(7f, 5f), hand - Offset(7f, 3f), 4f, FurLight)
    }
}

private fun DrawScope.leg(hip: Offset, angles: Pair<Float, Float>, j: Joints, isFar: Boolean) {
    val knee = hip.reach(angles.first, 27f)
    val heel = knee.reach(angles.second, 25f)
    val toe = heel.reach(angles.second + 80, 13f)
    val foot = if (j.isRunner) 21f else 23f
    val fur = if (isFar) FurDark else Fur
    bend(knee, knee, heel, 27f + LINE * 2, Ink)
    bend(heel, heel, toe, foot + LINE * 2, Ink)
    bend(knee, knee, heel, 27f, fur)
    bend(heel, heel, toe, foot, if (j.isRunner) Blue else fur)
    if (j.isRunner) {
        val sole = heel.reach(angles.second, 8f)
        bend(sole, sole, toe.reach(angles.second, 8f), 6f, Color.White)
        val lace = heel.reach(angles.second + 80, 7f)
        bend(lace.reach(angles.second, -6f), lace, lace.reach(angles.second + 80, 6f), 3f, Color.White)
    }
    val hasShorts = !j.isParty
    bend(hip, hip, hip.reach(angles.first, if (hasShorts) 15f else 10f), (if (hasShorts) 38f else 34f) + LINE * 2, Ink)
    if (isFar) thigh(hip, angles.first, hasShorts, isFar = true)
}

private fun DrawScope.thigh(hip: Offset, angle: Float, hasShorts: Boolean, isFar: Boolean) {
    if (!hasShorts) {
        bend(hip, hip, hip.reach(angle, 24f), 34f, if (isFar) FurDark else Fur)
        return
    }
    val hem = hip.reach(angle, 15f)
    bend(hip, hip, hem, 38f, if (isFar) BlueDark else Blue)
    if (!isFar) drawLine(Color.White, hip.reach(angle - 90, 12f), hem.reach(angle - 90, 12f), 4.5f, StrokeCap.Round)
}

private fun DrawScope.medal() {
    drawPath(Ribbons, GoldDark)
    line(Ribbons, 2f, Ink)
    drawPath(Ribbons, GoldDark)
    val center = Offset(144f, 184f)
    oval(center.x, center.y, 15f, 15f, Gold)
    repeat(10) { center.reach(it * 36f, 14f).let { spot -> oval(spot.x, spot.y, 4.6f, 4.6f, Gold) } }
    oval(center.x, center.y, 10f, 10f, GoldLight)
}

private val signPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = 0xFF2A1B05.toInt()
    textSize = 21f
    textAlign = Paint.Align.CENTER
    typeface = Typeface.DEFAULT_BOLD
    letterSpacing = 0.04f
}

private fun DrawScope.sign(text: String) {
    for (x in listOf(58f, 192f)) drawLine(GoldDark, Offset(x, 40f), Offset(x, 96f), 3f)
    drawPath(ScrollTails, GoldDark)
    line(ScrollTails, 3f, Ink)
    drawPath(Scroll, Gold)
    line(Scroll, 3f, Ink)
    drawContext.canvas.nativeCanvas.drawTextOnPath(text, ScrollLine.asAndroidPath(), 0f, 2f, signPaint)
}

private fun Offset.reach(degrees: Float, length: Float): Offset {
    val angle = degrees * PI.toFloat() / 180
    return Offset(x + sin(angle) * length, y + cos(angle) * length)
}

private fun DrawScope.bend(from: Offset, through: Offset, to: Offset, width: Float, color: Color) {
    val path = Path().apply {
        moveTo(from.x, from.y)
        quadraticTo(through.x, through.y, to.x, to.y)
    }
    line(path, width, color)
}

private fun DrawScope.line(path: Path, width: Float, color: Color) =
    drawPath(path, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))

private fun DrawScope.oval(x: Float, y: Float, rx: Float, ry: Float, color: Color, isOutlined: Boolean = false) {
    val corner = Offset(x - rx, y - ry)
    val box = Size(rx * 2, ry * 2)
    if (isOutlined) drawOval(Ink, corner, box, style = Stroke(LINE * 2))
    drawOval(color, corner, box)
}

private fun ovalPath(x: Float, y: Float, rx: Float, ry: Float) = Path().apply { addOval(Rect(x - rx, y - ry, x + rx, y + ry)) }
