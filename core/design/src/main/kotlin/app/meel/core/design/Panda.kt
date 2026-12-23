package app.meel.core.design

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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** What Meelo, the mascot, is doing. */
enum class PandaPose { RUN, WAVE, CHEER, SLEEP, STAND }

private const val WIDTH = 240f
private const val HEIGHT = 252f
private const val LINE = 5f

/** Cartoon speed, about 30 drawings a second, so the screen need not run at full rate. */
private const val FRAME_MILLIS = 33L
private val Ink = Color(0xFF0B0B0B)
private val Fur = Color(0xFF3D3D42)
private val FurLight = Color(0xFF56565D)
private val Shade = Color(0xFFDCDCE3)
private val Shorts = Color(0xFF276EF1)
private val ShortsDark = Color(0xFF1A4FB8)
private val Blush = Color(0xBFF2A7A0)

/** Limb angles in degrees: 0 points down, 90 points forward. Pairs are upper and lower part. */
private class Joints(
    val armNear: Pair<Float, Float>,
    val armFar: Pair<Float, Float>,
    val legNear: Pair<Float, Float> = -4f to -2f,
    val legFar: Pair<Float, Float> = 6f to 2f,
    val bob: Float = 0f,
    val tilt: Float = 0f,
    val head: Float = 0f,
    val eyes: Eyes = Eyes.OPEN,
    val isMouthOpen: Boolean = false,
    val isInAir: Boolean = false,
)

private enum class Eyes { OPEN, SHUT, HAPPY }

/** Drawn from shapes, so it stays sharp at any size and costs no image memory. It only moves when [isMoving]. */
@Composable
fun Panda(pose: PandaPose, modifier: Modifier = Modifier, isMoving: Boolean = true) {
    val context = LocalContext.current
    var phase by remember(pose) { mutableFloatStateOf(1.3f) }
    LaunchedEffect(pose, isMoving) {
        val isMotionOff = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        if (!isMoving || isMotionOff) return@LaunchedEffect
        val cycle = if (pose == PandaPose.RUN) 620 else 2_400
        while (true) {
            phase = (SystemClock.uptimeMillis() % cycle) / cycle.toFloat() * (2 * PI).toFloat()
            delay(FRAME_MILLIS)
        }
    }
    Canvas(modifier.aspectRatio(WIDTH / HEIGHT)) {
        val joints = joints(pose, phase)
        scale(size.width / WIDTH, Offset.Zero) { panda(joints) }
    }
}

private fun joints(pose: PandaPose, t: Float): Joints {
    val s = sin(t)
    return when (pose) {
        PandaPose.RUN -> {
            fun knee(angle: Float) = max(0f, -cos(angle)) * 75 + 12
            Joints(
                armNear = -48 * s - 8 to -48 * s + 72,
                armFar = 48 * s + 8 to 48 * s + 88,
                legNear = 50 * s + 6 to 50 * s + 6 - knee(t),
                legFar = -50 * s + 6 to -50 * s + 6 - knee(t + PI.toFloat()),
                bob = -6 * abs(cos(t)), tilt = 7f, head = -4f, isMouthOpen = true, isInAir = true,
            )
        }
        PandaPose.WAVE -> Joints(-22f to -6f, 118f to 165 + 18 * sin(2 * t), head = 4 + 2 * s, isMouthOpen = true)
        PandaPose.CHEER -> {
            val hop = abs(sin(t * 2))
            Joints(
                -125 - 6 * s to -172 - 8 * s, 128 + 6 * s to 172 + 8 * s, -16f to -4f, 18f to 6f,
                bob = -16 * hop, eyes = Eyes.HAPPY, isMouthOpen = true, isInAir = true,
            )
        }
        PandaPose.SLEEP -> Joints(-16f to 10f, 16f to -8f, bob = 1.5f * s, head = -10 + 2 * s, eyes = Eyes.SHUT)
        PandaPose.STAND -> Joints(-22f to -2f, 20f to -4f, head = 2 * s, eyes = if (t > 6.05f) Eyes.SHUT else Eyes.OPEN)
    }
}

private fun DrawScope.panda(j: Joints) {
    oval(120f, 236f, if (j.isInAir) 40f else 52f, 6f, Color.Black.copy(alpha = 0.12f))
    translate(0f, j.bob) {
        rotate(j.tilt, Offset(120f, 150f)) {
            arm(Offset(158f, 134f), j.armFar)
            leg(Offset(138f, 184f), j.legFar, isFar = true)
            shaded(118f, 148f, 54f, 49f)
            waist()
            leg(Offset(102f, 184f), j.legNear, isFar = false)
            joinShorts()
            rotate(j.head, Offset(124f, 112f)) { head(j) }
            arm(Offset(80f, 134f), j.armNear)
        }
    }
}

private fun DrawScope.waist() = clipPath(ovalPath(118f, 148f, 54f, 49f)) {
    val shorts = Path().apply {
        moveTo(55f, 164f)
        quadraticTo(118f, 180f, 185f, 162f)
        lineTo(180f, 210f)
        lineTo(60f, 210f)
        close()
    }
    drawPath(shorts, Shorts)
    drawPath(shorts, Ink, style = Stroke(LINE))
}

/** Hides the outline where the near leg meets the body. */
private fun DrawScope.joinShorts() = clipPath(ovalPath(118f, 148f, 54f - LINE / 2, 49f - LINE / 2)) {
    val patch = Path().apply {
        moveTo(60f, 170f)
        quadraticTo(118f, 184f, 180f, 168f)
        lineTo(160f, 192f)
        lineTo(76f, 192f)
        close()
    }
    drawPath(patch, Shorts)
}

private fun DrawScope.head(j: Joints) {
    for (x in listOf(86f, 160f)) {
        oval(x, 41f, 15f, 15f, Fur, isOutlined = true)
        oval(x, 42f, 7f, 7f, FurLight)
    }
    shaded(124f, 78f, 54f, 45f)
    clipPath(ovalPath(124f, 78f, 54f, 45f)) {
        val band = Path().apply {
            moveTo(60f, 60f)
            quadraticTo(124f, 34f, 190f, 58f)
            lineTo(190f, 44f)
            quadraticTo(124f, 20f, 60f, 46f)
            close()
        }
        drawPath(band, Shorts)
        drawPath(band, Ink, style = Stroke(LINE))
    }
    rotate(32f, Offset(104f, 82f)) { oval(104f, 82f, 15f, 18f, Fur) }
    rotate(-32f, Offset(150f, 80f)) { oval(150f, 80f, 14f, 17f, Fur) }
    for ((x, y) in listOf(107f to 81f, 151f to 79f)) {
        if (j.eyes == Eyes.OPEN) {
            oval(x, y, 8.3f, 8.3f, Color.White)
            oval(x + 2, y, 5.3f, 5.3f, Ink)
            oval(x + 4, y - 2, 2f, 2f, Color.White)
        } else {
            val curve = if (j.eyes == Eyes.HAPPY) -9f else 7f
            val lid = Path().apply {
                moveTo(x - 9, y + 2)
                quadraticTo(x - 2, y + 2 + curve, x + 5, y + 2)
            }
            drawPath(lid, Color.White, style = Stroke(3.5f, cap = StrokeCap.Round))
        }
    }
    oval(91f, 100f, 6f, 3.5f, Blush)
    oval(164f, 97f, 5f, 3.5f, Blush)
    oval(130f, 94f, 7f, 4.8f, Ink)
    if (j.isMouthOpen) {
        val mouth = Path().apply {
            moveTo(119f, 102f)
            quadraticTo(130f, 107f, 142f, 101f)
            quadraticTo(139f, 118f, 130f, 118f)
            quadraticTo(121f, 118f, 119f, 102f)
            close()
        }
        drawPath(mouth, Ink)
        oval(130f, 114f, 5f, 3f, Blush.copy(alpha = 1f))
    } else {
        val mouth = Path().apply {
            moveTo(130f, 97f)
            lineTo(130f, 102f)
            moveTo(120f, 102f)
            quadraticTo(124f, 109f, 130f, 102f)
            quadraticTo(136f, 109f, 141f, 101f)
        }
        drawPath(mouth, Ink, style = Stroke(3f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.arm(shoulder: Offset, angles: Pair<Float, Float>) {
    val elbow = shoulder.reach(angles.first, 27f)
    val hand = elbow.reach(angles.second, 23f)
    limb(24f + LINE * 2, Ink, listOf(shoulder, elbow, hand))
    limb(24f, Fur, listOf(shoulder, elbow, hand))
    limb(5f, FurLight, listOf(shoulder - Offset(4f, 0f), elbow - Offset(4f, 2f)))
}

private fun DrawScope.leg(hip: Offset, angles: Pair<Float, Float>, isFar: Boolean) {
    val knee = hip.reach(angles.first, 26f)
    val heel = knee.reach(angles.second, 25f)
    val toe = heel.reach(angles.second + 78, 12f)
    limb(26f + LINE * 2, Ink, listOf(knee, heel))
    limb(22f + LINE * 2, Ink, listOf(heel, toe))
    limb(26f, Fur, listOf(knee, heel))
    limb(22f, Fur, listOf(heel, toe))
    val hem = hip.reach(angles.first, 16f)
    limb(36f + LINE * 2, Ink, listOf(hip, hem))
    limb(36f, if (isFar) ShortsDark else Shorts, listOf(hip, hem))
    if (!isFar) limb(4f, Color.White, listOf(hip.reach(angles.first - 90, 11f), hem.reach(angles.first - 90, 11f)))
}

private fun Offset.reach(degrees: Float, length: Float): Offset {
    val angle = degrees * PI.toFloat() / 180
    return Offset(x + sin(angle) * length, y + cos(angle) * length)
}

private fun DrawScope.limb(width: Float, color: Color, joints: List<Offset>) {
    val path = Path().apply {
        moveTo(joints[0].x, joints[0].y)
        joints.drop(1).forEach { lineTo(it.x, it.y) }
    }
    drawPath(path, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.shaded(x: Float, y: Float, rx: Float, ry: Float) {
    oval(x, y, rx, ry, Shade, isOutlined = true)
    clipPath(ovalPath(x, y, rx, ry)) { oval(x - 5, y - 7, rx, ry, Color.White) }
}

private fun DrawScope.oval(x: Float, y: Float, rx: Float, ry: Float, color: Color, isOutlined: Boolean = false) {
    val corner = Offset(x - rx, y - ry)
    val box = Size(rx * 2, ry * 2)
    if (isOutlined) drawOval(Ink, corner, box, style = Stroke(LINE * 2))
    drawOval(color, corner, box, style = Fill)
}

private fun ovalPath(x: Float, y: Float, rx: Float, ry: Float) = Path().apply { addOval(Rect(x - rx, y - ry, x + rx, y + ry)) }
