package app.meel.core.design

import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.spring
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.retain.retain
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.editableText
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val LEAST_SHARE = 0.5f

enum class ButtonKind { PRIMARY, SECONDARY, DANGER }

@Composable
fun MeelButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.PRIMARY,
    @DrawableRes icon: Int? = null,
    isEnabled: Boolean = true,
    isBusy: Boolean = false,
    /** When set, [onClick] needs a long press, and this names it for screen readers. */
    holdLabel: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val (fill, content) = when (kind) {
        ButtonKind.PRIMARY -> Fades.action to colors.onPrimary
        ButtonKind.SECONDARY -> SolidColor(colors.surfaceContainerHigh) to colors.onSurface
        ButtonKind.DANGER -> SolidColor(colors.error) to colors.onError
    }
    val isActive = isEnabled && !isBusy
    Row(
        modifier
            .fillMaxWidth()
            .then(if (holdLabel == null) Modifier.pressable(isActive, onClick) else Modifier.holdable(holdLabel, isActive, onClick))
            .clip(MaterialTheme.shapes.large)
            .background(if (isEnabled) fill else SolidColor(colors.surfaceContainerHigh))
            .heightIn(min = 56.dp)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        Arrangement.Center,
        Alignment.CenterVertically,
    ) {
        val tint = if (isEnabled) content else colors.outline
        if (isBusy) {
            CircularProgressIndicator(Modifier.size(22.dp), tint, strokeWidth = 2.5.dp)
        } else {
            if (icon != null) {
                Icon(painterResource(icon), null, Modifier.size(22.dp), tint)
                Spacer(Modifier.width(10.dp))
            }
            Text(text, color = tint, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}

/** Click with a slight press-in. */
@Composable
fun Modifier.pressable(isEnabled: Boolean = true, onClick: () -> Unit): Modifier {
    val interactions = remember { MutableInteractionSource() }
    val isPressed by interactions.collectIsPressedAsState()
    val scale by animateFloatAsState(if (isPressed) 0.975f else 1f, label = "press")
    return scale(scale).clickable(interactions, null, isEnabled, role = Role.Button, onClick = onClick)
}

/** Acts on a long press only, for what a stray tap must not do. A tap does nothing. */
@Composable
fun Modifier.holdable(label: String, isEnabled: Boolean = true, onHold: () -> Unit): Modifier {
    val interactions = remember { MutableInteractionSource() }
    val isPressed by interactions.collectIsPressedAsState()
    val scale by animateFloatAsState(if (isPressed) 0.975f else 1f, label = "hold")
    return scale(scale).combinedClickable(
        interactions, null, isEnabled, role = Role.Button, onLongClickLabel = label, onLongClick = onHold, onClick = {},
    )
}

@Composable
fun RoundIcon(
    @DrawableRes icon: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fill: Color = MaterialTheme.colorScheme.surfaceContainer,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    size: Int = 48,
) {
    Box(
        modifier.pressable(onClick = onClick).size(size.dp).clip(CircleShape).background(fill)
            .semantics { contentDescription = description },
        Alignment.Center,
    ) { Icon(painterResource(icon), null, Modifier.size((size * 0.46f).dp), tint) }
}

private val MAX_PAGE_WIDTH = 640.dp

/** A page with a back arrow, a large title and scrolling content. [bottom] stays in reach above the keyboard. */
@Composable
fun Page(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    bottom: @Composable (ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        // Clear of a camera cutout in landscape, and no wider than comfortable to read on a tablet.
        Box(
            modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
            Alignment.TopCenter,
        ) {
            Column(Modifier.widthIn(max = MAX_PAGE_WIDTH).fillMaxSize().statusBarsPadding().imePadding()) {
                if (onBack != null) {
                    RoundIcon(R.drawable.ic_arrow_left, stringResource(R.string.design_back), onBack, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), fill = Color.Transparent)
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                    Text(
                        title,
                        Modifier.semantics { heading() }.padding(top = if (onBack == null) 24.dp else 0.dp, bottom = 20.dp),
                        style = MaterialTheme.typography.headlineLarge,
                    )
                    content()
                    Spacer(Modifier.height(24.dp).then(if (bottom == null) Modifier.navigationBarsPadding() else Modifier))
                }
                if (bottom != null) {
                    Column(
                        Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
                        Arrangement.spacedBy(10.dp),
                        content = bottom,
                    )
                }
            }
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) = Text(
    text,
    modifier.semantics { heading() }.padding(top = 32.dp, bottom = 12.dp),
    style = MaterialTheme.typography.titleLarge,
)

@Composable
fun Note(text: String, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Start) = Text(
    text, modifier, MaterialTheme.colorScheme.onSurfaceVariant, textAlign = align, style = MaterialTheme.typography.bodyMedium,
)

/**
 * Holds what is typed into a password, recovery code or key field. It survives turning the screen but, unlike
 * `rememberTextFieldState`, is never written to saved instance state.
 */
@Composable
fun rememberSecretState(initial: String = ""): TextFieldState = retain { TextFieldState(initial) }

@Composable
fun Field(
    state: TextFieldState,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    hint: String? = null,
    isPassword: Boolean = false,
    isSingleLine: Boolean = true,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    autofill: ContentType? = null,
    /** Shown inside the box until something is typed. Keep it short enough for one line. */
    placeholder: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val interactions = remember { MutableInteractionSource() }
    val isFocused by interactions.collectIsFocusedAsState()
    var isHidden by rememberSaveable { mutableStateOf(true) }
    val edge by animateColorAsState(
        when {
            error != null -> colors.error
            isFocused -> colors.primary
            else -> Color.Transparent
        },
        label = "edge",
    )
    val style = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface)
    val cursor = SolidColor(colors.secondary)
    // Compose hands the unmasked text of a password field to accessibility services, so dots replace it here.
    val mask = if (isPassword && isHidden) AnnotatedString("\u2022".repeat(state.text.length)) else null
    // Label, box and note are the decoration of the field, so a screen reader reads them with it. A content
    // description would be read instead of what has been typed.
    val decorator = TextFieldDecorator { text ->
        Column {
            Text(label, Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.titleSmall)
            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(colors.surfaceContainer)
                    .border(2.dp, edge, MaterialTheme.shapes.small).heightIn(min = 54.dp).padding(start = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f).padding(vertical = 14.dp)) {
                    if (state.text.isEmpty() && placeholder != null) {
                        Text(placeholder, color = colors.onSurfaceVariant.copy(alpha = 0.7f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    text()
                }
                if (isPassword) {
                    RoundIcon(
                        if (isHidden) R.drawable.ic_eye else R.drawable.ic_eye_slash,
                        stringResource(if (isHidden) R.string.design_show_password else R.string.design_hide_password),
                        { isHidden = !isHidden }, fill = Color.Transparent,
                    )
                } else {
                    Spacer(Modifier.width(16.dp))
                }
            }
            val below = error ?: hint
            if (below != null) {
                Text(
                    below, Modifier.padding(top = 6.dp),
                    if (error != null) colors.error else colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
    val input = modifier.fillMaxWidth().padding(bottom = 16.dp).semantics {
        if (error != null) error(error)
        if (autofill != null) contentType = autofill
        if (mask != null) editableText = mask
    }
    if (isPassword) {
        BasicSecureTextField(
            state, input, textStyle = style, interactionSource = interactions, cursorBrush = cursor, decorator = decorator,
            textObfuscationMode = if (isHidden) TextObfuscationMode.System else TextObfuscationMode.Visible,
        )
    } else {
        BasicTextField(
            state, input, textStyle = style, interactionSource = interactions, cursorBrush = cursor, keyboardOptions = keyboard,
            lineLimits = if (isSingleLine) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(3, 8),
            decorator = decorator,
        )
    }
}

/** One choice out of a few. */
/** One line to search in, with its own words inside it until something is typed. */
@Composable
fun SearchBox(state: TextFieldState, hint: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    BasicTextField(
        state, modifier.fillMaxWidth().semantics { contentDescription = hint }, lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface), cursorBrush = SolidColor(colors.onSurface),
        decorator = { typed ->
            Row(
                Modifier.clip(CircleShape).background(colors.surfaceContainer).border(1.dp, colors.outlineVariant, CircleShape)
                    .heightIn(min = 48.dp).padding(horizontal = 16.dp),
                Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.ic_magnifying_glass), null, Modifier.size(20.dp), colors.onSurfaceVariant)
                Box(Modifier.weight(1f)) {
                    if (state.text.isEmpty()) Text(hint, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                    typed()
                }
            }
        },
    )
}

@Composable
fun <T> Choice(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val index = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val place by animateFloatAsState(index.toFloat(), spring(dampingRatio = 0.8f, stiffness = 420f), label = "choice")
    Row(
        modifier.fillMaxWidth().clip(CircleShape).background(colors.surfaceContainer).border(1.dp, colors.outlineVariant, CircleShape).padding(4.dp)
            .drawBehind {
                if (options.isEmpty()) return@drawBehind
                val slot = size.width / options.size
                // Counted from the right where the page reads that way.
                val at = if (layoutDirection == LayoutDirection.Rtl) options.size - 1 - place else place
                drawRoundRect(colors.surfaceContainerHighest, Offset(slot * at, 0f), Size(slot, size.height), CornerRadius(size.height / 2))
            }
            .selectableGroup(),
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            Box(
                Modifier.weight(1f).clip(CircleShape)
                    .selectable(isSelected, role = Role.RadioButton) { onSelect(value) }
                    .heightIn(min = 44.dp).padding(horizontal = 4.dp, vertical = 8.dp),
                Alignment.Center,
            ) {
                Text(
                    label, color = if (isSelected) colors.onSurface else colors.onSurfaceVariant, textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** A value with minus and plus. A null action is switched off, for the end of the range. */
@Composable
fun Stepper(value: String, name: String, onLess: (() -> Unit)?, onMore: (() -> Unit)?, modifier: Modifier = Modifier, isSmall: Boolean = false) {
    Row(if (isSmall) modifier else modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        StepButton(R.drawable.ic_minus, stringResource(R.string.design_less, name), isSmall, onLess)
        Text(
            value, if (isSmall) Modifier.widthIn(min = 64.dp) else Modifier.weight(1f), textAlign = TextAlign.Center, maxLines = 1,
            style = if (isSmall) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineMedium,
        )
        StepButton(R.drawable.ic_plus, stringResource(R.string.design_more, name), isSmall, onMore)
    }
}

@Composable
private fun StepButton(@DrawableRes icon: Int, label: String, isPlain: Boolean, onClick: (() -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.pressable(onClick != null) { onClick?.invoke() }.size(48.dp).clip(CircleShape)
            .background(if (isPlain) Color.Transparent else colors.surfaceContainerHigh).semantics { contentDescription = label },
        Alignment.Center,
    ) { Icon(painterResource(icon), null, Modifier.size(20.dp), if (onClick != null) colors.onSurface else colors.outline.copy(alpha = 0.5f)) }
}

@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    @DrawableRes icon: Int? = null,
    onClick: (() -> Unit)? = null,
    color: Color = MaterialTheme.colorScheme.onSurface,
    /** [Color.Unspecified] keeps the icon's own colours. */
    iconColor: Color = color,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 64.dp).padding(vertical = 12.dp),
        Arrangement.spacedBy(16.dp),
        Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(24.dp), iconColor)
        Column(Modifier.weight(1f)) {
            Text(title, color = color, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) Note(subtitle)
        }
        when {
            trailing != null -> trailing()
            onClick != null -> Icon(painterResource(R.drawable.ic_caret_right), null, Modifier.size(18.dp), MaterialTheme.colorScheme.outline)
        }
    }
}

@Composable
fun SwitchRow(title: String, subtitle: String?, isOn: Boolean, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    ListRow(title, Modifier.toggleable(isOn, role = Role.Switch, onValueChange = onChange), subtitle) {
        Switch(
            isOn, null,
            colors = SwitchDefaults.colors(
                checkedTrackColor = colors.primary, checkedThumbColor = colors.onPrimary,
                uncheckedTrackColor = colors.surfaceContainerHigh, uncheckedThumbColor = colors.outline, uncheckedBorderColor = Color.Transparent,
            ),
        )
    }
}

/** A number with its unit and name. */
@Composable
fun Metric(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    unit: String? = null,
    style: TextStyle = MaterialTheme.typography.headlineMedium,
    align: Alignment.Horizontal = Alignment.Start,
) {
    Column(modifier.semantics(mergeDescendants = true) {}, horizontalAlignment = align) {
        Row {
            // Shrinks before it would lose a digit. The unit is measured first and keeps its room.
            val sizes = TextAutoSize.StepBased(style.fontSize * LEAST_SHARE, style.fontSize, 1.sp)
            Text(value, Modifier.weight(1f, fill = false).alignByBaseline(), style = style, maxLines = 1, softWrap = false, autoSize = sizes)
            if (unit != null) {
                Text(
                    unit, Modifier.alignByBaseline().padding(start = 4.dp), MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.titleSmall, maxLines = 1, softWrap = false,
                )
            }
        }
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
    }
}

/** Grey banner with Meelo on the right. */
@Composable
fun PandaBanner(title: String, text: String, pose: PandaPose, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().then(if (onClick != null) Modifier.pressable(onClick = onClick) else Modifier)
            .card().padding(start = 18.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Note(text)
        }
        Panda(pose, Modifier.width(108.dp).glow())
    }
}

@Composable
fun EmptyState(
    pose: PandaPose,
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    Column(modifier.fillMaxWidth().padding(vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Panda(pose, Modifier.width(180.dp).glow())
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Note(text, Modifier.padding(horizontal = 16.dp), TextAlign.Center)
        if (action != null) MeelButton(action, onAction, Modifier.padding(top = 24.dp))
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismiss: String = stringResource(R.string.design_cancel),
    onDeny: () -> Unit = {},
    isDanger: Boolean = true,
    /** Also run when the dialog is closed with Back or a tap outside. */
    onLeave: () -> Unit = {},
) {
    AlertDialog(
        onDismissRequest = { onDismiss(); onLeave() },
        confirmButton = {
            TextButton(onClick = { onDismiss(); onConfirm() }) { Text(confirm, color = if (isDanger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) }
        },
        dismissButton = { TextButton(onClick = { onDismiss(); onDeny() }) { Text(dismiss) } },
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(text, style = MaterialTheme.typography.bodyMedium) },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.large,
    )
}
