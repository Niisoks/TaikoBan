package com.example.taikoban.ui.taiko

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val LipHeight = 4.dp

/** The yellow ring around whatever is selected. Always takes the same space, so nothing jumps. */
fun Modifier.taikoGlow(selected: Boolean, shape: Shape = TaikoShapes.ControlGlow): Modifier = this
    .background(if (selected) TaikoColors.Glow else Color.Transparent, shape)
    .padding(4.dp)

/**
 * A chunky framed button on a dark lip, which drops and bounces when hit.
 * [studded] adds drum tacks down both ends, for a page's main action.
 */
@Composable
fun TaikoButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = TaikoColors.Don,
    enabled: Boolean = true,
    studded: Boolean = false,
    fontSize: TextUnit = 18.sp,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "hit",
    )
    val fill = if (enabled) color else TaikoColors.Disabled
    Box(
        modifier
            .defaultMinSize(minHeight = 54.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(TaikoShapes.Control)
            .background(TaikoColors.Ink)
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        propagateMinConstraints = true,
    ) {
        Row(
            modifier = Modifier
                .padding(bottom = LipHeight)
                .offset(y = if (pressed) LipHeight else 0.dp)
                .padding(3.dp) // the frame is the ink underneath showing through
                .clip(TaikoShapes.Inset)
                .background(Brush.verticalGradient(listOf(fill.lighter(0.35f), fill)))
                .drawBehind {
                    if (!studded) return@drawBehind
                    val inset = 18.dp.toPx()
                    for (x in listOf(inset, size.width - inset)) {
                        for (i in 1..3) {
                            val at = Offset(x, size.height * i / 4)
                            drawCircle(TaikoColors.Ink, 5.dp.toPx(), at)
                            drawCircle(TaikoColors.Check, 3.dp.toPx(), at)
                        }
                    }
                }
                .padding(horizontal = if (studded) 32.dp else 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TaikoLabel(text, fontSize = fontSize, outline = 4.5.dp, maxLines = 1)
        }
    }
}

/** A round drum to hit, for a page's floating action. */
@Composable
fun TaikoDrumButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shell: Color = TaikoColors.Don,
    size: Dp = 80.dp,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "drumHit",
    )
    Box(
        modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .drumFace(shell)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = TaikoColors.Ink, modifier = Modifier.size(size * 0.42f))
    }
}

/** One option out of several. The chosen one glows; once there is one, the others step back. */
@Composable
fun TaikoChoice(
    selected: Boolean,
    anySelected: Boolean,
    onClick: () -> Unit,
    color: Color,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val fill = if (anySelected && !selected) color.lighter(0.65f) else color
    Box(
        modifier
            .taikoGlow(selected)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        propagateMinConstraints = true,
    ) {
        Column(
            modifier = Modifier
                .clip(TaikoShapes.Control)
                .background(Brush.verticalGradient(listOf(fill.lighter(0.6f), fill)))
                .border(3.dp, if (anySelected && !selected) TaikoColors.Disabled else TaikoColors.Ink, TaikoShapes.Control)
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}

@Preview
@Composable
private fun TaikoButtonsPreview() {
    Column(Modifier.background(Color.White).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TaikoButton("Submit", {}, studded = true)
        TaikoButton("Submit", {}, enabled = false, studded = true)
        TaikoChoice(true, true, {}, TaikoColors.Don) { TaikoLabel("Drum") }
        TaikoChoice(false, true, {}, TaikoColors.Ka) { TaikoLabel("Touch") }
    }
}
