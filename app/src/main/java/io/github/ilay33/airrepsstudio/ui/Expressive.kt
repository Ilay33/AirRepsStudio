package io.github.ilay33.airrepsstudio.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button as MaterialButton
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonShapes
import androidx.compose.material3.FilledTonalButton as MaterialFilledTonalButton
import androidx.compose.material3.FilledTonalIconButton as MaterialFilledTonalIconButton
import androidx.compose.material3.IconButton as MaterialIconButton
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconButtonShapes
import androidx.compose.material3.OutlinedButton as MaterialOutlinedButton
import androidx.compose.material3.TextButton as MaterialTextButton
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MenuAnchorPosition
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp


// MARK: Buttons

/**
 * Material 3 Expressive buttons: same names and call shape as the Material ones, but every button passes
 * [ButtonDefaults.shapes] / [IconButtonDefaults.shapes], so the container morphs while pressed (the plain
 * shape overload never does). Liquid Glass controls are separate composables and keep their own look.
 * A caller passing an explicit [shape] keeps exactly that shape, with no morph.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape? = null,
    shapes: ButtonShapes = ButtonDefaults.shapes(),
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) {
    if (shape != null) MaterialButton(
        onClick = onClick, modifier = modifier, enabled = enabled, shape = shape, colors = colors,
        contentPadding = contentPadding, interactionSource = interactionSource, content = content,
    ) else MaterialButton(
        onClick = onClick, modifier = modifier, enabled = enabled, shapes = shapes, colors = colors,
        contentPadding = contentPadding, interactionSource = interactionSource, content = content,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FilledTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shapes: ButtonShapes = ButtonDefaults.shapes(),
    colors: ButtonColors = ButtonDefaults.filledTonalButtonColors(),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) = MaterialFilledTonalButton(
    onClick = onClick, modifier = modifier, enabled = enabled, shapes = shapes, colors = colors,
    contentPadding = contentPadding, interactionSource = interactionSource, content = content,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shapes: ButtonShapes = ButtonDefaults.shapes(),
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) = MaterialOutlinedButton(
    onClick = onClick, modifier = modifier, enabled = enabled, shapes = shapes, colors = colors,
    contentPadding = contentPadding, interactionSource = interactionSource, content = content,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shapes: ButtonShapes = ButtonDefaults.shapes(),
    colors: ButtonColors = ButtonDefaults.textButtonColors(),
    contentPadding: PaddingValues = ButtonDefaults.contentPaddingFor(ButtonDefaults.MinHeight),
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) = MaterialTextButton(
    onClick = onClick, modifier = modifier, enabled = enabled, shapes = shapes, colors = colors,
    contentPadding = contentPadding, interactionSource = interactionSource, content = content,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun IconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shapes: IconButtonShapes = IconButtonDefaults.shapes(),
    colors: IconButtonColors = IconButtonDefaults.iconButtonColors(),
    interactionSource: MutableInteractionSource? = null,
    content: @Composable () -> Unit,
) = MaterialIconButton(
    onClick = onClick, modifier = modifier, enabled = enabled, shapes = shapes, colors = colors,
    interactionSource = interactionSource, content = content,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FilledTonalIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shapes: IconButtonShapes = IconButtonDefaults.shapes(),
    colors: IconButtonColors = IconButtonDefaults.filledTonalIconButtonColors(),
    interactionSource: MutableInteractionSource? = null,
    content: @Composable () -> Unit,
) = MaterialFilledTonalIconButton(
    onClick = onClick, modifier = modifier, enabled = enabled, shapes = shapes, colors = colors,
    interactionSource = interactionSource, content = content,
)

// MARK: Menus

/** One entry of an [ExpressiveMenu]. In a picker, [selected] is true or false and marks the current choice; null is a plain action. */
class MenuAction(
    val label: String,
    val icon: ImageVector? = null,
    val enabled: Boolean = true,
    val selected: Boolean? = null,
    val onClick: () -> Unit,
)

/**
 * Material 3 Expressive dropdown menu: each list in [groups] is a rounded group (gaps between groups instead of
 * dividers), items get the segmented shapes and morph when pressed or selected. Choosing an entry closes the menu.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    groups: List<List<MenuAction>>,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 0.dp),
) {
    val shown = groups.filter { it.isNotEmpty() }
    DropdownMenuPopup(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        popupPositionProvider = MenuDefaults.rememberDropdownMenuPopupPositionProvider(MenuAnchorPosition.Below, offset),
    ) {
        shown.forEachIndexed { g, group ->
            if (g > 0) Spacer(Modifier.height(MenuDefaults.GroupSpacing))
            DropdownMenuGroup(shapes = MenuDefaults.groupShape(g, shown.size)) {
                group.forEachIndexed { i, action ->
                    val shapes = MenuDefaults.itemShape(i, group.size)
                    val onClick = { onDismissRequest(); action.onClick() }
                    val text: @Composable () -> Unit = { Text(action.label) }
                    val icon: (@Composable () -> Unit)? = action.icon?.let { icon -> { Icon(icon, null) } }
                    if (action.selected != null) SelectableDropdownMenuItem(
                        selected = action.selected, onClick = onClick, text = text, shapes = shapes,
                        leadingIcon = icon, enabled = action.enabled,
                    ) else DropdownMenuItem(
                        onClick = onClick, text = text, shape = shapes.shape, leadingIcon = icon, enabled = action.enabled,
                    )
                }
            }
        }
    }
}

// MARK: Slider

/**
 * Slider on the [SliderState] API with the value owned by the caller (as the app's sliders are): the state follows
 * [value] on every composition, and the user's drags arrive in [onValueChange].
 */
@Composable
fun ValueSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
) {
StudioLiquidSlider(value, onValueChange, modifier, enabled = enabled, valueRange = valueRange, onValueChangeFinished = onValueChangeFinished)
}
