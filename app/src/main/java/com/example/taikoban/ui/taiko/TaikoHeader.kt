package com.example.taikoban.ui.taiko

import android.app.Activity
import android.view.Window
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.WeakHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val TitleInset = 70.dp

/** A drum seen face on: coloured shell, ring of tacks, pale skin. */
fun Modifier.drumFace(shell: Color = TaikoColors.Ka): Modifier = drawBehind { drawDrum(shell) }

/** A drum seen from the front: ink edge, [shell], a ring of tacks, then the skin. Fills the largest circle that fits. */
internal fun DrawScope.drawDrum(shell: Color) {
    val radius = size.minDimension / 2
    drawCircle(TaikoColors.Ink, radius)
    drawCircle(shell, radius * 0.90f)
    repeat(12) {
        val angle = it * 2 * PI / 12
        val tack = center + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * (radius * 0.79f)
        drawCircle(TaikoColors.Skin, radius * 0.065f, tack)
    }
    drawCircle(TaikoColors.Ink, radius * 0.69f)
    drawCircle(TaikoColors.Skin, radius * 0.60f)
}

/**
 * A page's title banner: dark festival curtain with a drum for a back button. Leave out [onBack] on
 * the first page, which has nowhere to go back to; [leading] can then use that corner instead.
 */
@Composable
fun TaikoHeader(
    title: String,
    backDescription: String? = null,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    val curtain = TaikoColors.Don.darker(0.55f)
    StatusBarColor(curtain)
    Box(
        modifier
            .fillMaxWidth()
            .height(80.dp)
            .seigaihaPattern(curtain, TaikoColors.Don.darker(0.2f))
            .drawBehind {
                // Gold cord along the bottom, between two black lines.
                val line = 3.dp.toPx()
                drawRect(TaikoColors.Ink, Offset(0f, size.height - line * 4))
                drawRect(TaikoColors.Check, Offset(0f, size.height - line * 3))
                drawRect(TaikoColors.Ink, Offset(0f, size.height - line))
            }
            .padding(bottom = 12.dp)
    ) {
        if (onBack != null) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 10.dp)
                    .size(58.dp)
                    .clip(CircleShape)
                    .drumFace()
                    .clickable(role = Role.Button, onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.ArrowBack, contentDescription = backDescription, tint = TaikoColors.Ink)
            }
        }
        if (onBack == null) {
            leading?.let {
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 10.dp)
                ) { it() }
            }
        }
        trailing?.let {
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 10.dp)
            ) { it() }
        }
        TaikoFitLabel(
            title,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = TitleInset),
            fontSize = 30.sp,
            outline = 7.dp,
        )
    }
}

/** Carries the banner's colour up into the status bar, and puts it back when the page goes away. */
@Composable
private fun StatusBarColor(color: Color) {
    val context = LocalContext.current
    DisposableEffect(context, color) {
        // No window in previews.
        val window = (context as? Activity)?.window
        val restore = window?.let { StatusBarTint.apply(it, color.toArgb()) }
        onDispose { restore?.invoke() }
    }
}

/**
 * Two banners overlap while navigating between pages, so the original colour can only be put back
 * when the last one goes, not by whichever one happens to leave first.
 */
private object StatusBarTint {
    private class State(val original: Int) {
        var banners = 0
    }

    private val states = WeakHashMap<Window, State>()

    fun apply(window: Window, color: Int): () -> Unit {
        val state = states.getOrPut(window) { State(window.statusBarColor) }
        state.banners++
        window.statusBarColor = color
        return {
            if (--state.banners == 0) {
                window.statusBarColor = state.original
                states.remove(window)
            }
        }
    }
}

@Preview
@Composable
private fun TaikoHeaderPreview() {
    TaikoHeader("Submit Score", "Back", {})
}
