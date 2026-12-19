package com.example.taikoban.ui.taiko

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.taikoban.R
import com.example.taikoban.objects.User
import com.example.taikoban.ui.mochi.Mochi

/** A one-line [TaikoLabel] which shrinks to fit the width it's given. */
@OptIn(ExperimentalTextApi::class)
@Composable
fun TaikoFitLabel(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 24.sp,
    color: Color = Color.White,
    outline: Dp = 4.dp,
    textAlign: TextAlign = TextAlign.Center,
) {
    BoxWithConstraints(
        modifier,
        contentAlignment = if (textAlign == TextAlign.Start) Alignment.CenterStart else Alignment.Center,
    ) {
        val measurer = rememberTextMeasurer()
        val natural = measurer.measure(
            AnnotatedString(text),
            style = TextStyle(fontFamily = TaikoFont, fontSize = fontSize),
            maxLines = 1,
            softWrap = false,
        ).size.width
        val available = constraints.maxWidth
        // A little under, as glyph widths don't scale perfectly evenly.
        val fitted = if (natural <= available) fontSize else fontSize * (available * 0.96f / natural)
        TaikoLabel(text, fontSize = fitted, color = color, outline = outline, textAlign = textAlign, maxLines = 1)
    }
}

/** One headline figure. */
@Composable
fun TaikoStatTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier
            .taikoFrame(color, TaikoShapes.Control)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Fixed line heights, so tiles side by side match even when one has to shrink its text.
        val scale = LocalDensity.current.fontScale
        TaikoFitLabel(label, Modifier.fillMaxWidth().height(20.dp * scale), fontSize = 13.sp, outline = 3.dp)
        TaikoFitLabel(value, Modifier.fillMaxWidth().height(36.dp * scale), fontSize = 26.sp, outline = 5.dp)
    }
}

/** The read-only version of [TaikoNumberRow]. */
@Composable
fun TaikoStatRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    labelColor: Color = Color.White,
    striped: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 36.dp)
            .clip(TaikoShapes.Inset)
            .background(if (striped) TaikoColors.Stripe else TaikoColors.StripeLight)
            .padding(horizontal = 12.dp, vertical = 3.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        TaikoLabel(label, color = labelColor, fontSize = 15.sp)
        TaikoLabel(value, fontSize = 18.sp, outline = 4.5.dp)
    }
}

/**
 * A small [TaikoChoice], for filters. One line by default; give long names more [maxLines]. Use
 * [Role.Checkbox] for a list where any number can be picked.
 */
@Composable
fun TaikoChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
    role: Role = Role.RadioButton,
) {
    Box(
        modifier
            .taikoGlow(selected, TaikoShapes.Pill)
            .clip(TaikoShapes.Pill)
            .background(if (selected) color else color.lighter(0.65f))
            .border(3.dp, if (selected) TaikoColors.Ink else TaikoColors.Disabled, TaikoShapes.Pill)
            .selectable(selected = selected, role = role, onClick = onClick)
            .heightIn(min = 40.dp)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        TaikoLabel(text, fontSize = 14.sp, outline = 3.5.dp, maxLines = maxLines)
    }
}

/** A tiny label, like which controller a score was played on. */
@Composable
fun TaikoTag(text: String, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(TaikoShapes.Pill)
            .background(color)
            .border(2.dp, TaikoColors.Ink, TaikoShapes.Pill)
            .padding(horizontal = 8.dp, vertical = 1.dp)
    ) {
        TaikoFitLabel(text, fontSize = 11.sp, outline = 2.5.dp)
    }
}

private val AvatarGrounds = listOf(
    TaikoColors.Orange, TaikoColors.Teal, TaikoColors.Green, TaikoColors.Purple, TaikoColors.Amber, TaikoColors.Gold,
)

/** A player's icon, on a colour that's always the same for that player. */
@Composable
fun TaikoAvatar(user: User, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(AvatarGrounds[user.uid.hashCode().mod(AvatarGrounds.size)].lighter(0.35f))
            .border(2.dp, TaikoColors.Ink, CircleShape)
            // A mochi has room round it already, and needs the pixels at 30dp.
            .padding(if (user.mochi == null) 4.dp else 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (user.mochi != null) Mochi(user.mochi, Modifier.fillMaxSize())
        else if (user.profileIcon != null) Image(painterResource(user.profileIcon), contentDescription = null)
        else TaikoDrumPicture(Modifier.fillMaxSize())
    }
}

@Preview
@Composable
private fun TaikoStatsPreview() {
    Column(Modifier.background(Color.White).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TaikoStatTile("Top Score", "1005750", TaikoColors.Don)
        TaikoStatRow("Good", "745", labelColor = TaikoColors.Good, striped = true)
        TaikoChip("Drum", true, {}, TaikoColors.Don)
        TaikoTag("Touch", TaikoColors.Ka)
        TaikoAvatar(User("preview", "Preview", null))
    }
}
