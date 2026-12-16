package com.example.taikoban.ui.taiko

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A heavy black frame around solid colour. */
fun Modifier.taikoFrame(color: Color, shape: Shape = TaikoShapes.Panel): Modifier = this
    .clip(shape)
    .background(color)
    .border(4.dp, TaikoColors.Ink, shape)

/** The white middle of a frame, with the song list card's wide coloured sides. */
fun Modifier.taikoInset(color: Color = Color.White): Modifier = this
    .padding(horizontal = 12.dp, vertical = 8.dp)
    .clip(TaikoShapes.Inset)
    .background(color)

/** A framed section with its title on a tab. [needsCheck] tags it as filled in from a photo. */
@Composable
fun TaikoPanel(
    title: String,
    color: Color,
    modifier: Modifier = Modifier,
    needsCheck: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PanelTab(title, color)
            if (needsCheck) TaikoCheckTag(Modifier.padding(end = 4.dp))
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .taikoFrame(color, TaikoShapes.TabbedPanel)
                .padding(4.dp)
                .taikoInset()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

/** A panel's tab by itself, to title content that can't live inside a panel, like a lazy list's rows. */
@Composable
fun TaikoTab(title: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        PanelTab(title, color)
        Box(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .background(TaikoColors.Ink)
        )
    }
}

@Composable
private fun PanelTab(title: String, color: Color) {
    Box(
        Modifier
            .clip(TaikoShapes.Tab)
            .background(TaikoColors.Ink)
            .padding(start = 4.dp, top = 4.dp, end = 4.dp)
            .clip(TaikoShapes.Tab)
            .background(Brush.verticalGradient(listOf(color.lighter(0.3f), color)))
            .padding(start = 14.dp, end = 22.dp, top = 4.dp, bottom = 3.dp)
    ) {
        TaikoLabel(title, fontSize = 20.sp, outline = 5.dp)
    }
}

@Preview
@Composable
private fun TaikoPanelPreview() {
    Column(
        Modifier
            .urokoPattern(TaikoColors.Orange, TaikoColors.Orange.darker(0.07f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TaikoPanel("Crown", TaikoColors.Amber, needsCheck = true) { TaikoBody("Panel content") }
        TaikoPanel("Song", TaikoColors.Teal) { TaikoBody("Panel content") }
    }
}
