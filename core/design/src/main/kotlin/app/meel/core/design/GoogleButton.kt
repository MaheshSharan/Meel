package app.meel.core.design

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The button that signs in with Google. Google's branding rules fix its colours, mark, spacing and type,
 * so it does not follow the app's own.
 */
@Composable
fun GoogleButton(onClick: () -> Unit, modifier: Modifier = Modifier, isEnabled: Boolean = true) {
    val isDark = LocalIsDark.current
    val fill = if (isDark) Color(0xFF131314) else Color.White
    val edge = if (isDark) Color(0xFF8E918F) else Color(0xFF747775)
    val words = if (isDark) Color(0xFFE3E3E3) else Color(0xFF1F1F1F)
    Row(
        modifier.fillMaxWidth().pressable(isEnabled, onClick).alpha(if (isEnabled) 1f else 0.38f)
            .clip(CircleShape).background(fill).border(1.dp, edge, CircleShape)
            .heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 14.dp),
        Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically,
    ) {
        Image(painterResource(R.drawable.ic_google_logo), null, Modifier.size(20.dp))
        // The phone's own type, which is Roboto unless the maker changed it.
        Text(
            stringResource(R.string.design_continue_with_google),
            style = TextStyle(color = words, fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
            textAlign = TextAlign.Center,
        )
    }
}
