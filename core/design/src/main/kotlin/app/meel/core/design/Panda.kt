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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlin.math.PI

private const val WIDTH = 250f
private const val HEIGHT = 262f

/** Cartoon speed, about 30 drawings a second, so the screen need not run at full rate. */
private const val FRAME_MILLIS = 33L

/**
 * Drawn from shapes, so it stays sharp at any size and costs no image memory. It only moves when [isMoving].
 * With [banner] a cheering panda holds up a golden sign with that text.
 */
@Composable
fun Panda(pose: PandaPose, modifier: Modifier = Modifier, isMoving: Boolean = true, banner: String? = null) {
    val context = LocalContext.current
    var phase by remember(pose) { mutableFloatStateOf(pose.stillPhase) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(pose, isMoving, lifecycle) {
        val isMotionOff = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        if (!isMoving || isMotionOff) return@LaunchedEffect
        // Nobody sees it with the screen off, which is most of a run.
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                phase = (SystemClock.uptimeMillis() % pose.cycleMillis) / pose.cycleMillis.toFloat() * (2 * PI).toFloat()
                delay(FRAME_MILLIS)
            }
        }
    }
    val rim = if (LocalIsDark.current) Color(0xFF6B7385) else Color.White
    val top = if (banner == null) 0f else 44f
    Canvas(modifier.aspectRatio(WIDTH / (HEIGHT + top))) {
        val joints = joints(pose, phase, banner != null)
        scale(size.width / WIDTH, Offset.Zero) {
            translate(0f, top) { panda(joints, rim) }
            if (banner != null) sign(banner)
        }
    }
}
