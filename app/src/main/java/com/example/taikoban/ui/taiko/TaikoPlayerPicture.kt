package com.example.taikoban.ui.taiko

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.taikoban.objects.MochiLook
import com.example.taikoban.ui.mochi.Mochi

/** A player's picture with nothing around it: their [mochi] if they go by one, otherwise the drum. */
@Composable
fun TaikoPlayerPicture(mochi: MochiLook?, modifier: Modifier = Modifier) {
    if (mochi == null) TaikoDrumPicture(modifier)
    else Mochi(mochi, modifier)
}
