package app.meel.core.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.meel.core.design.LocalIsDark
import app.meel.core.design.Note
import app.meel.core.map.R as MapR
import app.meel.core.model.MapLook
import app.meel.core.model.MapSource

/** Picks the map type, with a small drawing of each. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LookSheet(choice: MapChoice, onClose: () -> Unit) {
    ModalBottomSheet(onClose, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) { Looks(choice, onClose) }
}

@Composable
internal fun Looks(choice: MapChoice, onClose: () -> Unit) {
    Column(
        Modifier.verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
        Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(MapR.string.map_type), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(12.dp)) {
            MapLook.entries.forEach { look ->
                LookTile(look, look == choice.look, Modifier.weight(1f)) {
                    choice.onLook?.invoke(look)
                    onClose()
                }
            }
        }
        if (choice.source == MapSource.OPEN) SharpSatellite(choice)
    }
}

@Composable
private fun LookTile(look: MapLook, isSelected: Boolean, modifier: Modifier, onSelect: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val isDark = LocalIsDark.current
    val shape = MaterialTheme.shapes.large
    Column(modifier.selectable(isSelected, role = Role.RadioButton, onClick = onSelect), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        Canvas(
            Modifier.fillMaxWidth().height(84.dp).clip(shape).background(colors.surfaceContainer)
                .border(if (isSelected) 2.5.dp else 1.dp, if (isSelected) colors.secondary else colors.outlineVariant, shape),
        ) {
            when (look) {
                MapLook.STANDARD -> streets(isDark)
                MapLook.SATELLITE -> fields()
                MapLook.TERRAIN -> hills(isDark)
            }
        }
        Text(look.label, color = if (isSelected) colors.onSurface else colors.onSurfaceVariant, style = MaterialTheme.typography.titleSmall)
    }
}

private fun DrawScope.road(color: Color, width: Float, vararg spots: Pair<Float, Float>) {
    val path = Path()
    spots.forEachIndexed { i, (x, y) -> if (i == 0) path.moveTo(x * size.width, y * size.height) else path.lineTo(x * size.width, y * size.height) }
    drawPath(path, color, style = Stroke(width * density, cap = StrokeCap.Round))
}

private fun DrawScope.streets(isDark: Boolean) {
    drawRect(if (isDark) Color(0xFF1A1D26) else Color(0xFFF8F4F0))
    drawRect(if (isDark) Color(0xFF1C3029) else Color(0xFFD8E8C8), Offset(size.width * 0.55f, 0f))
    val road = if (isDark) Color(0xFF3D4456) else Color.White
    for (y in listOf(0.25f, 0.55f, 0.85f)) road(road, 3f, 0f to y, 1f to y - 0.18f)
    for (x in listOf(0.25f, 0.8f)) road(road, 3f, x to 0f, x + 0.12f to 1f)
    road(if (isDark) Color(0xFF626D88) else Color(0xFFFFD98A), 6f, 0.42f to 0f, 0.55f to 1f)
}

private fun DrawScope.fields() {
    drawRect(Brush.linearGradient(listOf(Color(0xFF4F6B3A), Color(0xFF2F4A2C))))
    drawRect(Color(0xFF8A7A52), Offset(0f, 0f), size.copy(width = size.width * 0.36f, height = size.height * 0.42f))
    drawRect(Color(0xFF6E8446), Offset(size.width * 0.4f, 0f), size.copy(width = size.width * 0.3f, height = size.height * 0.55f))
    drawRect(Color(0xFF9A8558), Offset(size.width * 0.62f, size.height * 0.62f))
    road(Color(0xFFD8D2C4), 3f, 0f to 0.62f, 0.5f to 0.56f, 1f to 0.3f)
}

private fun DrawScope.hills(isDark: Boolean) {
    drawRect(if (isDark) Color(0xFF1A1D26) else Color(0xFFF1EEE8))
    val light = if (isDark) Color(0xFF3A435A) else Color(0xFFFFFFFF)
    val shade = if (isDark) Color(0xFF0B0D13) else Color(0xFFB9B6B0)
    for ((x, top) in listOf(0.18f to 0.45f, 0.75f to 0.38f, 0.46f to 0.2f)) {
        val peak = Offset(size.width * x, size.height * top)
        val left = Path().apply { moveTo(peak.x, peak.y); lineTo(peak.x - size.width * 0.32f, size.height); lineTo(peak.x + size.width * 0.05f, size.height); close() }
        val right = Path().apply { moveTo(peak.x, peak.y); lineTo(peak.x + size.width * 0.32f, size.height); lineTo(peak.x + size.width * 0.05f, size.height); close() }
        drawPath(left, light)
        drawPath(right, shade)
    }
}
