package com.example.taikoban.ui.taiko

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.taikoban.R
import com.example.taikoban.ui.common.loadThumbnail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A results photo: camera / gallery buttons, the photo once there is one, and [message] about it in
 * a bubble (with a spinner while [reading]). [extras] goes underneath.
 */
@Composable
fun TaikoPhotoPanel(
    photoUri: Uri?,
    message: String,
    reading: Boolean,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
    title: String = stringResource(R.string.photo),
    extras: @Composable ColumnScope.() -> Unit = {},
) {
    val context = LocalContext.current
    val thumbnail by produceState<ImageBitmap?>(null, photoUri) {
        value = photoUri?.let { uri -> withContext(Dispatchers.IO) { loadThumbnail(context, uri) } }
    }
    TaikoPanel(title = title, color = TaikoColors.Orange) {
        thumbnail?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .clip(TaikoShapes.Control)
                    .border(4.dp, TaikoColors.Ink, TaikoShapes.Control),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TaikoButton(
                stringResource(R.string.takePhoto), onCamera,
                color = TaikoColors.Don,
                modifier = Modifier
                    .weight(1f)
                    .testTag("takePhoto"),
            )
            TaikoButton(
                stringResource(R.string.pickPhoto), onGallery,
                color = TaikoColors.Ka,
                modifier = Modifier
                    .weight(1f)
                    .testTag("pickPhoto"),
            )
        }
        TaikoBubble {
            if (reading) {
                CircularProgressIndicator(Modifier.size(20.dp), color = TaikoColors.Don, strokeWidth = 3.dp)
            }
            TaikoBody(message, modifier = Modifier.testTag("photoStatus"), textAlign = TextAlign.Center)
        }
        extras()
    }
}
