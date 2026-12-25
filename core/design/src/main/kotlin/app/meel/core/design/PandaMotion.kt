package app.meel.core.design

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** What Meelo, the mascot, is doing. */
enum class PandaPose(internal val cycleMillis: Int, internal val stillPhase: Float) {
    RUN(620, 4.4f), WALK(1_100, 4.2f), WAVE(2_400, 1.3f), CHEER(2_400, 1.3f), SLEEP(2_400, 1.3f), STAND(2_400, 1.3f)
}

internal enum class Eyes { OPEN, SHUT, HAPPY }

/** Limb angles in degrees: 0 points down, 90 points forward. Pairs are upper and lower part. */
internal class Joints(
    val armNear: Pair<Float, Float>,
    val armFar: Pair<Float, Float>,
    val legNear: Pair<Float, Float> = -4f to -2f,
    val legFar: Pair<Float, Float> = 8f to 2f,
    val bob: Float = 0f,
    val tilt: Float = 0f,
    val head: Float = 0f,
    val eyes: Eyes = Eyes.OPEN,
    val isLaughing: Boolean = false,
    /** Speed lines behind and a smaller shadow. */
    val isFast: Boolean = false,
    val hasOpenHands: Boolean = false,
    val hasMedal: Boolean = false,
)

/** The pose at moment [t] of its cycle, from 0 to 2π. */
internal fun joints(pose: PandaPose, t: Float, hasSign: Boolean): Joints = when (pose) {
    PandaPose.RUN -> run(t)
    PandaPose.WALK -> walk(t)
    PandaPose.WAVE -> Joints(
        -34f to -10f, 112f to 156 + 14 * sin(2 * t), 10f to 4f, -10f to -14f, tilt = 2f, head = 2 + 2 * sin(t), isLaughing = true, hasOpenHands = true,
    )
    PandaPose.CHEER -> cheer(t, hasSign)
    PandaPose.SLEEP -> Joints(-20f to 14f, 20f to -10f, bob = 1.5f * sin(t), head = -8 + 2 * sin(t), eyes = Eyes.SHUT)
    PandaPose.STAND -> Joints(-26f to -2f, 24f to -4f, head = 2 * sin(t), eyes = if (t > 6.05f) Eyes.SHUT else Eyes.OPEN)
}

private fun run(t: Float): Joints {
    val s = sin(t)
    fun knee(angle: Float) = max(0f, -cos(angle)) * 74 + 14
    return Joints(
        armNear = -56 * s - 8 to -56 * s + 78, armFar = 56 * s + 14 to 56 * s + 100,
        legNear = 56 * s + 8 to 56 * s + 8 - knee(t), legFar = -54 * s + 8 to -54 * s + 8 - knee(t + PI.toFloat()),
        bob = -7 * abs(cos(t)), tilt = 9f, head = -6f, isLaughing = true, isFast = true,
    )
}

/** One foot always on the ground, arms loose, body upright. */
private fun walk(t: Float): Joints {
    val s = sin(t)
    fun knee(angle: Float) = max(0f, -cos(angle)) * 34 + 3
    return Joints(
        armNear = -32 * s - 4 to -32 * s + 18, armFar = 32 * s + 6 to 32 * s + 28,
        legNear = 29 * s + 3 to 29 * s + 3 - knee(t), legFar = -29 * s + 3 to -29 * s + 3 - knee(t + PI.toFloat()),
        bob = -3 * abs(cos(t)), tilt = 3f, head = -2 + 2 * s,
    )
}

private fun cheer(t: Float, hasSign: Boolean): Joints {
    val s = sin(t)
    val hop = if (hasSign) 0f else abs(sin(t * 2))
    return Joints(
        -122 - 5 * s to -168 - 6 * s, 122 + 5 * s to 168 + 6 * s, -8 - 10 * hop to -8 - 26 * hop, 12 + 10 * hop to 4 - 16 * hop, bob = -12 * hop,
        eyes = if (hasSign) Eyes.OPEN else Eyes.HAPPY, isLaughing = true, hasOpenHands = true, hasMedal = true,
    )
}
