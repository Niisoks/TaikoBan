package com.example.taikoban.ui.common

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.File

/** Opens the camera or the gallery; whichever photo comes back goes to the `onPhoto` it was made with. */
class PhotoPicker internal constructor(val camera: () -> Unit, val gallery: () -> Unit)

/** A [PhotoPicker] for a results screen photo. Camera shots go to `cache/photos`. */
@Composable
fun rememberPhotoPicker(onPhoto: (Uri) -> Unit): PhotoPicker {
    val context = LocalContext.current
    var pendingCameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val uri = pendingCameraUri
        if (saved && uri != null) onPhoto(uri)
    }
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPhoto(uri)
    }
    return PhotoPicker(
        camera = {
            val uri = newPhotoUri(context)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        },
        gallery = {
            galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
    )
}

/** A small copy of the photo at [uri] for showing on screen. Call off the main thread. */
fun loadThumbnail(context: Context, uri: Uri): ImageBitmap? = runCatching {
    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }?.asImageBitmap()
}.getOrNull()

/** A fresh cache file + FileProvider URI for the camera app to write into. */
private fun newPhotoUri(context: Context): Uri {
    val dir = File(context.cacheDir, "photos").apply { mkdirs() }
    val file = File(dir, "results_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}
