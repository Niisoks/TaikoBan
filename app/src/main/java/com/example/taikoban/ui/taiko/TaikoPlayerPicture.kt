package com.example.taikoban.ui.taiko

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.example.taikoban.R
import com.example.taikoban.objects.MochiLook
import com.example.taikoban.ui.mochi.Mochi

/** A player's picture with nothing around it: their [mochi] if they go by one, otherwise Don-chan. */
@Composable
fun TaikoPlayerPicture(mochi: MochiLook?, modifier: Modifier = Modifier) {
    if (mochi == null) Image(painterResource(R.drawable.donchan), contentDescription = null, modifier = modifier)
    else Mochi(mochi, modifier)
}
