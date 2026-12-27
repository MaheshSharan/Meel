package app.meel.core.design

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val LINE = 4f

/** Light edge around the whole figure, so dark fur stands out on a dark screen. */
private const val RIM = 2.5f

private val Ink = SolidColor(Color(0xFF0B0C0F))
private val White = SolidColor(Color.White)
private val FurLight = Color(0xFF6A6E7D)
private val FurDark = SolidColor(Color(0xFF24252B))
private val Blue = Color(0xFF1E88F5)
private val BlueDark = SolidColor(Color(0xFF1463BE))
private val BlueLight = Color(0xFF7CC0FF)
private val Tongue = Color(0xFFF0697A)
private val Gold = Color(0xFFF6B73C)
private val GoldDark = Color(0xFFD98E1B)
private val GoldLight = Color(0xFFFFE08A)
private val Party = listOf(Color(0xFF4FB8A8), Gold, Tongue, Color(0xFF6DAAFB))

// Gradients in drawing units, light from the top. Made once, because the figure is redrawn 30 times a second.
private val Fur = Brush.verticalGradient(listOf(Color(0xFF555864), Color(0xFF2B2C33)), 20f, 240f)
private val Ear = Brush.verticalGradient(listOf(Color(0xFF5C5F6C), Color(0xFF33353D)), 20f, 56f)
private val Face = Brush.verticalGradient(listOf(Color.White, Color(0xFFDDE1EA)), 70f, 134f)
private val Belly = Brush.verticalGradient(listOf(Color.White, Color(0xFFD3D8E3)), 140f, 196f)
private val Shorts = Brush.verticalGradient(listOf(Color(0xFF3B9DFF), Color(0xFF1670DB)), 180f, 232f)
private val BandFill = Brush.horizontalGradient(listOf(Color(0xFF1670DB), Color(0xFF3FA0FF), Color(0xFF1C7CEA)), 60f, 190f)
private val ShoeFill = Brush.verticalGradient(listOf(Color(0xFF4AA6FF), Blue), -14f, 10f)
private val MedalFill = Brush.verticalGradient(listOf(GoldLight, GoldDark), 172f, 206f)
private val SignFill = Brush.verticalGradient(listOf(GoldLight, Gold), 0f, 44f)

private fun svg(data: String) = PathParser().parsePathString(data).toPath()

private val Head = ovalPath(124f, 80f, 60f, 50f)
private val Band = svg("M54,64Q124,32 194,62L194,42Q124,8 54,44Z")
private val BandShine = svg("M66,50Q124,21 182,49")
private val Knot = svg("M66,52Q44,40 34,50Q46,54 50,60Q38,60 34,72Q52,74 67,60Z")
private val Nose = svg("M118,95Q127,91 136,95Q134,103 127,104Q120,103 118,95Z")
private val Laugh = svg("M111,107Q127,113 143,106Q142,126 128,127Q113,126 111,107Z")
private val Smile = svg("M127,104L127,108M115,108Q121,116 127,108Q133,116 139,108")
private val Waist = svg("M60,186Q122,202 186,182")
private val BelowWaist = svg("M40,184Q122,204 206,180L206,270L40,270Z")
private val Crease = svg("M121,208Q122,200 126,196")

/** Heel at the origin, toes to the right. */
private val Shoe = svg("M-11,-13Q-15,2 -12,9L23,9Q28,1 17,-3Q9,-6 6,-14Z")
private val Sole = svg("M-10,9L22,9")
private val Laces = svg("M6,-7L12,-10M10,-4L16,-7")
private val MedalBand = svg("M96,130Q118,168 134,176Q146,164 152,128")
private val Streamer = svg("M-7,0Q-3,-6 0,0Q3,6 7,0")
private val Scroll = svg("M26,14Q124,-10 222,14L222,46Q124,22 26,46Z")
private val ScrollTails = svg("M30,22L6,26L16,42L4,58L38,52ZM218,22L242,26L232,42L244,58L210,52Z")
private val ScrollLine = svg("M34,40Q124,17 214,40")
private val Confetti = listOf(
    Triple(24f, 60f, 20f), Triple(60f, 20f, -30f), Triple(100f, 6f, 40f), Triple(150f, 6f, 10f), Triple(196f, 22f, 50f),
    Triple(226f, 66f, -20f), Triple(16f, 112f, 60f), Triple(232f, 116f, 30f), Triple(30f, 168f, -40f), Triple(218f, 176f, 20f),
)
private val SpeedLines = listOf(Triple(10f, 156f, 26f), Triple(2f, 172f, 36f), Triple(2f, 218f, 32f), Triple(10f, 234f, 22f))

private val ShoulderNear = Offset(84f, 152f)
private val ShoulderFar = Offset(158f, 150f)
private val HipNear = Offset(101f, 204f)
private val HipFar = Offset(139f, 204f)

internal fun DrawScope.panda(j: Joints, rim: Color) {
    drawOval(Color.Black.copy(alpha = 0.24f), Offset(if (j.isFast) 76f else 64f, 248f), Size(if (j.isFast) 88f else 112f, 12f))
    if (j.isFast) SpeedLines.forEach { (x, y, length) -> drawLine(Color(0x99A9B4C4), Offset(x, y), Offset(x + length, y), 3f, StrokeCap.Round) }
    translate(0f, j.bob) {
        rotate(j.tilt, Offset(120f, 170f)) {
            silhouette(j, SolidColor(rim))
            arm(ShoulderFar, j.armFar, j.hasOpenHands)
            leg(HipFar, j.legFar, isFar = true)
            leg(HipNear, j.legNear, isFar = false)
            torso(j)
            rotate(j.head, Offset(124f, 128f)) { head(j) }
            if (j.hasMedal) medal()
            arm(ShoulderNear, j.armNear, j.hasOpenHands)
        }
    }
    if (j.hasMedal) confetti()
}

/** The whole figure in one colour, a little larger than what is drawn over it. */
private fun DrawScope.silhouette(j: Joints, rim: Brush) {
    val extra = (LINE + RIM) * 2
    for ((shoulder, angles) in listOf(ShoulderFar to j.armFar, ShoulderNear to j.armNear)) {
        val elbow = shoulder.reach(angles.first, 32f)
        val hand = elbow.reach(angles.second, 30f)
        bend(shoulder, elbow, hand, 26f + extra, rim)
        circle(hand, 15f + LINE + RIM, rim)
    }
    for ((hip, angles) in listOf(HipFar to j.legFar, HipNear to j.legNear)) {
        val knee = hip.reach(angles.first, 27f)
        val heel = knee.reach(angles.second, 23f)
        bend(hip, hip, hip.reach(angles.first, 15f), 38f + extra, rim)
        bend(knee, knee, heel, 25f + extra, rim)
        shoe(heel, angles.second) { line(Shoe, extra, rim) }
    }
    oval(120f, 166f, 48f + LINE + RIM, 46f + LINE + RIM, rim)
    rotate(j.head, Offset(124f, 128f)) {
        for (x in listOf(84f, 164f)) circle(Offset(x, 38f), 17f + LINE + RIM, rim)
        oval(124f, 80f, 60f + LINE + RIM, 50f + LINE + RIM, rim)
        line(Knot, extra, rim)
    }
}

private fun DrawScope.torso(j: Joints) {
    val body = ovalPath(120f, 166f, 48f, 46f)
    oval(120f, 166f, 48f, 46f, Fur, isOutlined = true)
    drawPath(body, Fur)
    clipPath(body) {
        oval(127f, 188f, 46f, 44f, Belly)
        drawPath(BelowWaist, Shorts)
    }
    clipPath(BelowWaist) { thigh(HipNear, j.legNear.first, isFar = false) }
    clipPath(ovalPath(120f, 166f, 48f + LINE, 46f)) { line(Waist, LINE, Ink) }
    line(Crease, 3f, BlueDark)
}

private fun DrawScope.head(j: Joints) {
    line(Knot, LINE * 2, Ink)
    drawPath(Knot, BandFill)
    for (x in listOf(84f, 164f)) {
        oval(x, 38f, 17f, 17f, Ear, isOutlined = true)
        oval(x, 40f, 9f, 9f, FurDark)
    }
    oval(124f, 80f, 60f, 50f, Face, isOutlined = true)
    clipPath(Head) {
        drawPath(Band, BandFill)
        line(Band, LINE, Ink)
        line(BandShine, 3f, SolidColor(BlueLight))
        for (x in listOf(82f, 170f)) drawOval(Tongue.copy(alpha = 0.28f), Offset(x - 10, 98f), Size(20f, 12f))
    }
    rotate(28f, Offset(99f, 84f)) { oval(99f, 84f, 18f, 21f, Fur) }
    rotate(-28f, Offset(152f, 84f)) { oval(152f, 84f, 18f, 21f, Fur) }
    eyes(j.eyes)
    drawPath(Nose, Ink)
    drawLine(Color.White.copy(alpha = 0.5f), Offset(123f, 96f), Offset(129f, 95.5f), 2f, StrokeCap.Round)
    if (j.isLaughing) {
        drawPath(Laugh, Ink)
        clipPath(Laugh) { oval(128f, 125f, 10f, 8f, SolidColor(Tongue)) }
        line(Laugh, 2.5f, Ink)
    } else {
        line(Smile, 3.2f, Ink)
    }
}

private fun DrawScope.eyes(eyes: Eyes) {
    if (eyes == Eyes.OPEN) {
        for (x in listOf(103f, 149f)) {
            oval(x, 83f, 10.5f, 11f, White)
            oval(x + 1, 83.5f, 8f, 8.8f, Ink)
            oval(x + 3.8f, 79.5f, 3.2f, 3.2f, White)
            oval(x - 2, 87.5f, 1.7f, 1.7f, White)
        }
        return
    }
    val (ends, middle) = if (eyes == Eyes.HAPPY) 87f to 74f else 82f to 91f
    for (x in listOf(102f, 150f)) bend(Offset(x - 9, ends), Offset(x, middle), Offset(x + 9, ends), 4.5f, White)
}

private fun DrawScope.arm(shoulder: Offset, angles: Pair<Float, Float>, isOpen: Boolean) {
    val elbow = shoulder.reach(angles.first, 32f)
    val hand = elbow.reach(angles.second, 30f)
    bend(shoulder, elbow, hand, 26f + LINE * 2, Ink)
    circle(hand, 15f + LINE, Ink)
    bend(shoulder, elbow, hand, 26f, Fur)
    circle(hand, 15f, Fur)
    val shine = SolidColor(FurLight)
    if (isOpen) {
        oval(hand.x, hand.y + 3, 6f, 5f, shine)
        for (shift in listOf(-7f, 0f, 7f)) circle(hand + Offset(shift, if (shift == 0f) -8f else -6f), 2.6f, shine)
    } else {
        val side = angles.first + 90
        bend(shoulder.reach(side, -5f), elbow.reach(side, -6f), hand.reach(side, -5f), 3.5f, shine)
        // Two finger lines make a fist of the round hand.
        for (shift in listOf(2f, 8f)) {
            val from = hand.reach(angles.second, shift)
            drawLine(FurLight, from, from.reach(angles.second + 90, 8f), 2f, StrokeCap.Round)
        }
    }
}

private fun DrawScope.leg(hip: Offset, angles: Pair<Float, Float>, isFar: Boolean) {
    val knee = hip.reach(angles.first, 27f)
    val heel = knee.reach(angles.second, 23f)
    bend(knee, knee, heel, 25f + LINE * 2, Ink)
    shoe(heel, angles.second) { line(Shoe, LINE * 2, Ink) }
    bend(knee, knee, heel, 25f, if (isFar) FurDark else Fur)
    shoe(heel, angles.second) {
        drawPath(Shoe, if (isFar) BlueDark else ShoeFill)
        line(Sole, 6f, White)
        line(Laces, 2.5f, White)
    }
    bend(hip, hip, hip.reach(angles.first, 15f), 38f + LINE * 2, Ink)
    thigh(hip, angles.first, isFar)
}

private fun DrawScope.shoe(heel: Offset, shin: Float, draw: DrawScope.() -> Unit) =
    translate(heel.x, heel.y) { rotate(-shin, Offset.Zero, draw) }

private fun DrawScope.thigh(hip: Offset, angle: Float, isFar: Boolean) {
    val hem = hip.reach(angle, 15f)
    bend(hip, hip, hem, 38f, if (isFar) BlueDark else Shorts)
    if (!isFar) drawLine(Color.White, hip.reach(angle - 90, 12f), hem.reach(angle - 90, 12f), 4.5f, StrokeCap.Round)
}

private fun DrawScope.medal() {
    line(MedalBand, 8f, Ink)
    line(MedalBand, 5f, SolidColor(Tongue))
    val center = Offset(134f, 188f)
    circle(center, 17f, Ink)
    circle(center, 14.5f, MedalFill)
    circle(center, 10f, SolidColor(GoldLight))
    val star = Path()
    repeat(10) { i ->
        val tip = center.reach(180f + i * 36f, if (i % 2 == 0) 8f else 3.6f)
        if (i == 0) star.moveTo(tip.x, tip.y) else star.lineTo(tip.x, tip.y)
    }
    drawPath(star.apply { close() }, GoldDark)
}

private fun DrawScope.confetti() = Confetti.forEachIndexed { i, (x, y, turn) ->
    translate(x, y) {
        rotate(turn, Offset.Zero) {
            val color = Party[i % Party.size]
            if (i % 2 == 0) drawLine(color, Offset(-5f, 0f), Offset(5f, 0f), 4f, StrokeCap.Round) else line(Streamer, 4f, SolidColor(color))
        }
    }
}

private val signPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = 0xFF2A1B05.toInt()
    textSize = 21f
    textAlign = Paint.Align.CENTER
    typeface = Typeface.DEFAULT_BOLD
    letterSpacing = 0.04f
}

internal fun DrawScope.sign(text: String) {
    for (x in listOf(58f, 192f)) drawLine(GoldDark, Offset(x, 40f), Offset(x, 96f), 3f)
    drawPath(ScrollTails, GoldDark)
    line(ScrollTails, 3f, Ink)
    drawPath(Scroll, SignFill)
    line(Scroll, 3f, Ink)
    drawContext.canvas.nativeCanvas.drawTextOnPath(text, ScrollLine.asAndroidPath(), 0f, 2f, signPaint)
}

private fun Offset.reach(degrees: Float, length: Float): Offset {
    val angle = degrees * PI.toFloat() / 180
    return Offset(x + sin(angle) * length, y + cos(angle) * length)
}

private fun DrawScope.bend(from: Offset, through: Offset, to: Offset, width: Float, brush: Brush) {
    val path = Path().apply {
        moveTo(from.x, from.y)
        quadraticTo(through.x, through.y, to.x, to.y)
    }
    line(path, width, brush)
}

private fun DrawScope.line(path: Path, width: Float, brush: Brush) =
    drawPath(path, brush, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))

private fun DrawScope.circle(center: Offset, radius: Float, brush: Brush) = drawCircle(brush, radius, center)

private fun DrawScope.oval(x: Float, y: Float, rx: Float, ry: Float, brush: Brush, isOutlined: Boolean = false) {
    val corner = Offset(x - rx, y - ry)
    val box = Size(rx * 2, ry * 2)
    if (isOutlined) drawOval(Ink, corner, box, style = Stroke(LINE * 2))
    drawOval(brush, corner, box)
}

private fun ovalPath(x: Float, y: Float, rx: Float, ry: Float) = Path().apply { addOval(Rect(x - rx, y - ry, x + rx, y + ry)) }
