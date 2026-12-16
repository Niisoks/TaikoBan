package com.example.taikoban.ui.taiko

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** How wide this font's digits are, in ems. */
private const val DigitEms = 0.69f

/**
 * A framed pill for free text, like searching. With a [label] it's titled above, for forms.
 * [needsCheck] tints it like the other fields filled from a photo.
 */
@Composable
fun TaikoTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    needsCheck: Boolean = false,
) {
    if (label == null) {
        TaikoTextPill(value, onValueChange, placeholder, modifier, needsCheck)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.padding(start = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TaikoBody(label, fontSize = 13.sp, color = TaikoColors.Muted)
            if (needsCheck) TaikoCheckDot()
        }
        TaikoTextPill(value, onValueChange, placeholder, modifier, needsCheck)
    }
}

@Composable
private fun TaikoTextPill(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier,
    needsCheck: Boolean,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        textStyle = TextStyle(fontFamily = TaikoFont, fontSize = 17.sp, color = TaikoColors.Ink),
        cursorBrush = SolidColor(TaikoColors.Ink),
        interactionSource = interaction,
        decorationBox = { input ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .taikoGlow(focused, TaikoShapes.Pill)
                    .clip(TaikoShapes.Pill)
                    .background(if (needsCheck) TaikoColors.CheckStripeLight else TaikoColors.Skin)
                    .border(3.dp, TaikoColors.Ink, TaikoShapes.Pill)
                    .heightIn(min = 50.dp)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) TaikoBody(placeholder, fontSize = 17.sp, color = TaikoColors.Muted)
                input()
            }
        },
    )
}

/**
 * A tally row: coloured label on the left, fat outlined digits on the right. Stack them with
 * [striped] alternating. Tapping anywhere on the row edits it.
 */
@Composable
fun TaikoNumberRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    labelColor: Color = Color.White,
    striped: Boolean = false,
    background: Color? = null,
    fontSize: TextUnit = 25.sp,
    suffix: String? = null,
    needsCheck: Boolean = false,
    maxDigits: Int = 9,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    var digitsWidth by remember { mutableStateOf(0) }
    val fittedSize = with(LocalDensity.current) {
        // Long scores shrink rather than scroll out from under their outline.
        if (digitsWidth == 0 || value.isEmpty()) fontSize
        else minOf(fontSize.toPx(), digitsWidth / (value.length * DigitEms)).toSp()
    }
    val style = TextStyle(fontFamily = TaikoFont, fontSize = fittedSize, color = Color.White, textAlign = TextAlign.End)
    val outlinePx = with(LocalDensity.current) { 5.dp.toPx() }
    val fill = background ?: when {
        needsCheck && striped -> TaikoColors.CheckStripe
        needsCheck -> TaikoColors.CheckStripeLight
        striped -> TaikoColors.Stripe
        else -> TaikoColors.StripeLight
    }
    BasicTextField(
        value = value,
        onValueChange = { typed -> onValueChange(typed.filter(Char::isDigit).take(maxDigits)) },
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        textStyle = style,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        cursorBrush = SolidColor(TaikoColors.Ink),
        interactionSource = interaction,
        decorationBox = { input ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(TaikoShapes.Inset)
                    .background(fill)
                    .border(3.dp, if (focused) TaikoColors.Ink else Color.Transparent, TaikoShapes.Inset)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TaikoLabel(label, color = labelColor, fontSize = 18.sp, maxLines = 1)
                if (needsCheck) TaikoCheckDot()
                // Both layers fill the same width, so the right-aligned digits sit exactly on top of each other.
                Box(
                    Modifier
                        .weight(1f)
                        .onSizeChanged { digitsWidth = it.width },
                    propagateMinConstraints = true,
                ) {
                    if (value.isEmpty()) {
                        Text(
                            "-",
                            style = style.copy(color = TaikoColors.Disabled),
                            modifier = Modifier.clearAndSetSemantics {},
                        )
                    } else {
                        // A text field can't outline its own text, so the outline is a copy behind it.
                        Text(
                            value,
                            style = style.copy(
                                color = TaikoColors.Ink,
                                drawStyle = Stroke(width = outlinePx, join = StrokeJoin.Round),
                            ),
                            maxLines = 1,
                            modifier = Modifier.clearAndSetSemantics {},
                        )
                    }
                    input()
                }
                suffix?.let { TaikoLabel(it, fontSize = 18.sp) }
            }
        },
    )
}

@Preview
@Composable
private fun TaikoFieldsPreview() {
    Column(Modifier.background(Color.White).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TaikoTextField("", {}, "Search for a song")
        TaikoNumberRow("Score", "1005750", {}, background = TaikoColors.Don, fontSize = 34.sp)
        TaikoNumberRow("Good", "745", {}, labelColor = TaikoColors.Good, striped = true, needsCheck = true)
        TaikoNumberRow("Bad", "", {}, labelColor = TaikoColors.Bad)
    }
}
