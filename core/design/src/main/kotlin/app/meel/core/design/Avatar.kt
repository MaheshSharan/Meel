package app.meel.core.design

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The pictures to choose from. A profile keeps the number of one, counted from 1, so the order must not change. */
private val avatars = intArrayOf(
    R.drawable.avatar_01, R.drawable.avatar_02, R.drawable.avatar_03, R.drawable.avatar_04, R.drawable.avatar_05,
    R.drawable.avatar_06, R.drawable.avatar_07, R.drawable.avatar_08, R.drawable.avatar_09, R.drawable.avatar_10,
    R.drawable.avatar_11, R.drawable.avatar_12, R.drawable.avatar_13, R.drawable.avatar_14, R.drawable.avatar_15,
    R.drawable.avatar_16, R.drawable.avatar_17, R.drawable.avatar_18, R.drawable.avatar_19, R.drawable.avatar_20,
)

/** The chosen picture in a circle, or the first letter of the name while none is chosen. */
@Composable
fun Avatar(avatar: Int, name: String, size: Dp, modifier: Modifier = Modifier) {
    val picture = avatars.getOrNull(avatar - 1)
    if (picture != null) {
        Image(painterResource(picture), null, modifier.size(size).clip(CircleShape))
        return
    }
    Box(modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.primary), Alignment.Center) {
        val style = if (size < 40.dp) MaterialTheme.typography.labelMedium else MaterialTheme.typography.headlineMedium
        Text(name.take(1).uppercase(), color = MaterialTheme.colorScheme.onPrimary, style = style)
    }
}

/** Every picture, four to a row, with a ring around the chosen one. */
@Composable
fun AvatarPicker(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(10.dp)) {
        avatars.indices.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { index ->
                    val number = index + 1
                    val isChosen = number == selected
                    val name = stringResource(R.string.design_avatar, number)
                    Image(
                        painterResource(avatars[index]), null,
                        Modifier.weight(1f).aspectRatio(1f)
                            .border(2.dp, if (isChosen) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surface.copy(alpha = 0f), CircleShape)
                            .padding(4.dp).clip(CircleShape)
                            .selectable(isChosen, role = Role.RadioButton) { onSelect(number) }
                            .semantics { contentDescription = name },
                    )
                }
            }
        }
    }
}
