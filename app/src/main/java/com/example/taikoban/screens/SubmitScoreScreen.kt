package com.example.taikoban.screens

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.example.taikoban.ocr.OcrField
import com.example.taikoban.ocr.OcrResult
import com.example.taikoban.ocr.ScoreImageReader
import com.example.taikoban.objects.ScoreRank
import com.example.taikoban.viewModels.PhotoDetail
import com.example.taikoban.viewModels.PhotoStatus
import com.example.taikoban.viewModels.valueOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.taikoban.R
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.FormProblem
import com.example.taikoban.objects.Genre.Companion.getColor
import com.example.taikoban.objects.Genre.Companion.getName
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.PassStatus.Companion.icon
import com.example.taikoban.objects.PeripheralType
import com.example.taikoban.objects.DifficultyLevel.Companion.name
import com.example.taikoban.objects.Song
import com.example.taikoban.objects.problems
import com.example.taikoban.objects.ratingFor
import com.example.taikoban.objects.toScore
import com.example.taikoban.ui.common.TaikoText
import com.example.taikoban.ui.difficulty.DifficultyButton
import com.example.taikoban.viewModels.LocalScoreBoardViewModel
import com.example.taikoban.viewModels.SubmitScoreViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubmitScoreScreen(
    navController: NavController,
    scoreBoardViewModel: LocalScoreBoardViewModel,
    formViewModel: SubmitScoreViewModel = viewModel()
) {
    val form = formViewModel.form
    val songs = scoreBoardViewModel.scoreBoard.value.map { it.song }
    val problems = form.problems()

    val context = LocalContext.current
    var photoUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var pendingCameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    fun readPhoto(uri: Uri) {
        photoUri = uri
        val reader = ScoreImageReader.get(context)
        val currentSongs = scoreBoardViewModel.scoreBoard.value.map { it.song }
        formViewModel.readPhoto(currentSongs) { reader.read(uri, currentSongs.map { it.jpName }) }
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val uri = pendingCameraUri
        if (saved && uri != null) readPhoto(uri)
    }
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) readPhoto(uri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { navController.popBackStack() }) {
                Icon(Icons.Default.ArrowBack, contentDescription = stringResource(R.string.back))
            }
            TaikoText(stringResource(R.string.submitScore), fontSize = 24.sp, outlineSize = 12f)
        }

        // --- Photo (OCR fills the form below) ---
        PhotoSection(
            status = formViewModel.photoStatus,
            photoUri = photoUri,
            onCamera = {
                val uri = newPhotoUri(context)
                pendingCameraUri = uri
                cameraLauncher.launch(uri)
            },
            onGallery = {
                galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        )

        val details = formViewModel.detailsFromPhoto
        PhotoExtras(form.difficulty.takeIf { form.song == null && PhotoDetail.DIFFICULTY in details },
            form.scoreRank, form.bestScoreIncrease)

        // --- Song ---
        SectionLabel(R.string.song, PhotoDetail.SONG in details)
        val song = form.song
        if (song == null) {
            OutlinedTextField(
                value = formViewModel.query,
                onValueChange = { formViewModel.query = it },
                label = { Text(stringResource(R.string.searchSong)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("songSearch")
            )
            formViewModel.searchResults(songs).forEach { result ->
                SongResult(result) { formViewModel.selectSong(result) }
            }
        } else {
            SelectedSong(song, onChange = { formViewModel.clearSong() })

            // --- Difficulty (only the ones this song has) ---
            SectionLabel(R.string.difficulty, PhotoDetail.DIFFICULTY in details)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DifficultyLevel.values().forEach { level ->
                    song.difficultyRating.ratingFor(level)?.let { stars ->
                        DifficultyButton(
                            modifier = Modifier.testTag("difficulty_$level"),
                            difficulty = stars,
                            difficultyLevel = level,
                            selected = form.difficulty == level,
                            onClick = { formViewModel.selectDifficulty(level) }
                        )
                    }
                }
            }
        }

        // --- Crown ---
        SectionLabel(R.string.crown, PhotoDetail.CROWN in details)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PassStatus.values().reversed().forEach { status ->
                CrownOption(
                    status = status,
                    selected = form.passStatus == status,
                    onClick = { formViewModel.selectCrown(status) }
                )
            }
        }

        // --- Controller ---
        SectionLabel(R.string.controller)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PeripheralType.values().forEach { type ->
                val onClick = { formViewModel.update { it.copy(peripheral = type) } }
                val tag = Modifier.testTag("peripheral_$type")
                if (form.peripheral == type) {
                    Button(onClick = onClick, modifier = tag) { Text(stringResource(type.label())) }
                } else {
                    OutlinedButton(onClick = onClick, modifier = tag) { Text(stringResource(type.label())) }
                }
            }
        }

        // --- Numbers (highlighted while they hold an unedited value read from the photo) ---
        @Composable
        fun Number(field: OcrField, @StringRes label: Int, tag: String, modifier: Modifier) =
            NumberField(label, form.valueOf(field), tag, field in formViewModel.fromPhoto, modifier) { v ->
                formViewModel.setNumber(field, v)
            }
        Number(OcrField.POINTS, R.string.points, "pointsField", Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Number(OcrField.GOOD, R.string.good, "goodField", Modifier.weight(1f))
            Number(OcrField.OK, R.string.ok, "okField", Modifier.weight(1f))
            Number(OcrField.BAD, R.string.bad, "badField", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Number(OcrField.COMBO, R.string.maxCombo, "comboField", Modifier.weight(1f))
            Number(OcrField.DRUM_ROLL, R.string.drumRoll, "drumRollField", Modifier.weight(1f))
        }
        NumberField(R.string.soulGauge, form.gauge, "gaugeField", PhotoDetail.GAUGE in details, Modifier.fillMaxWidth()) {
            formViewModel.setGauge(it)
        }

        // --- Problems + submit ---
        problems.forEach { problem ->
            Text(
                text = stringResource(problem.message()),
                color = MaterialTheme.colorScheme.error,
                fontSize = 13.sp
            )
        }
        Button(
            onClick = {
                val score = form.toScore() ?: return@Button
                scoreBoardViewModel.submitScore(form.song!!.uid, score, form.peripheral)
                navController.popBackStack()
            },
            enabled = problems.isEmpty(),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("submitButton")
        ) {
            Text(stringResource(R.string.submit))
        }
    }
}

@Composable
private fun SectionLabel(@StringRes text: Int, fromPhoto: Boolean = false) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.background(if (fromPhoto) FromPhotoColor else Color.Transparent)
    )
}

/** What was read from the photo that has no input of its own (or not yet, before a song is picked). */
@Composable
private fun PhotoExtras(difficulty: DifficultyLevel?, rank: ScoreRank?, increase: Int?) {
    val lines = listOfNotNull(
        difficulty?.let { stringResource(R.string.photoDifficulty, stringResource(it.name())) },
        rank?.let { stringResource(R.string.photoRank, stringResource(it.label())) },
        increase?.let { stringResource(R.string.photoNewBest, it) },
    )
    if (lines.isEmpty()) return
    Text(
        lines.joinToString("\n"),
        fontSize = 13.sp,
        modifier = Modifier
            .background(FromPhotoColor, RoundedCornerShape(6.dp))
            .padding(6.dp)
            .testTag("photoExtras")
    )
}

@StringRes
private fun ScoreRank.label(): Int = when (this) {
    ScoreRank.IKI_WHITE -> R.string.rankIkiWhite
    ScoreRank.IKI_BRONZE -> R.string.rankIkiBronze
    ScoreRank.IKI_SILVER -> R.string.rankIkiSilver
    ScoreRank.MIYABI_GOLD -> R.string.rankMiyabiGold
    ScoreRank.MIYABI_PINK -> R.string.rankMiyabiPink
    ScoreRank.MIYABI_PURPLE -> R.string.rankMiyabiPurple
    ScoreRank.KIWAMI -> R.string.rankKiwami
}

@Composable
private fun SongResult(song: Song, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .testTag("songResult")
            .padding(vertical = 6.dp)
    ) {
        Box(
            Modifier
                .size(width = 8.dp, height = 36.dp)
                .background(song.genre.getColor(), RoundedCornerShape(4.dp))
        )
        Column(Modifier.padding(start = 12.dp)) {
            Text(song.enName, style = MaterialTheme.typography.bodyLarge)
            Text(song.jpName, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        }
    }
}

/** The chosen song, with its details shown in locked (disabled) fields. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectedSong(song: Song, onChange: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                TaikoText(song.enName, fontSize = 20.sp, outlineSize = 10f, textAlign = null)
                Text(song.jpName, color = Color.Gray)
            }
            TextButton(onClick = onChange, modifier = Modifier.testTag("changeSong")) {
                Text(stringResource(R.string.change))
            }
        }
        LockedField(R.string.artist, song.artist, "artistField")
        LockedField(R.string.series, song.fromSeries.ifBlank { "-" }, "seriesField")
        Row(verticalAlignment = Alignment.CenterVertically) {
            LockedField(R.string.genre, stringResource(song.genre.getName()), "genreField", Modifier.weight(1f))
            Box(
                Modifier
                    .padding(start = 8.dp)
                    .size(40.dp)
                    .background(song.genre.getColor(), RoundedCornerShape(8.dp))
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LockedField(@StringRes label: Int, value: String, tag: String, modifier: Modifier = Modifier.fillMaxWidth()) {
    OutlinedTextField(
        value = value,
        onValueChange = {},
        enabled = false,
        label = { Text(stringResource(label)) },
        singleLine = true,
        modifier = modifier.testTag(tag)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NumberField(
    @StringRes label: Int,
    value: String,
    tag: String,
    fromPhoto: Boolean,
    modifier: Modifier,
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = { typed -> onChange(typed.filter(Char::isDigit).take(9)) },
        label = { Text(stringResource(label), maxLines = 1) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        colors = TextFieldDefaults.outlinedTextFieldColors(
            containerColor = if (fromPhoto) FromPhotoColor else Color.Transparent
        ),
        modifier = modifier.testTag(if (fromPhoto) "${tag}_fromPhoto" else tag)
    )
}

private val FromPhotoColor = Color(0xFFFFF3C4)

/** Camera / gallery buttons, thumbnail and what the OCR found. */
@Composable
private fun PhotoSection(status: PhotoStatus, photoUri: Uri?, onCamera: () -> Unit, onGallery: () -> Unit) {
    val context = LocalContext.current
    val thumbnail by produceState<ImageBitmap?>(null, photoUri) {
        value = photoUri?.let { uri -> withContext(Dispatchers.IO) { loadThumbnail(context, uri) } }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel(R.string.photo)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onCamera, modifier = Modifier.testTag("takePhoto")) { Text(stringResource(R.string.takePhoto)) }
            OutlinedButton(onClick = onGallery, modifier = Modifier.testTag("pickPhoto")) { Text(stringResource(R.string.pickPhoto)) }
            thumbnail?.let {
                Image(it, contentDescription = null, modifier = Modifier
                    .size(width = 96.dp, height = 54.dp)
                    .clip(RoundedCornerShape(6.dp)))
            }
        }
        val message = when (status) {
            PhotoStatus.None -> stringResource(R.string.photoHint)
            PhotoStatus.Reading -> stringResource(R.string.photoReading)
            is PhotoStatus.Done -> when (val r = status.result) {
                is OcrResult.Recognised -> stringResource(R.string.photoRecognised, r.gameName, status.filled, r.readings.size)
                is OcrResult.NotRecognised -> stringResource(R.string.photoNotRecognised)
                is OcrResult.Failed -> stringResource(R.string.photoFailed, r.message)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (status == PhotoStatus.Reading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Text(message, fontSize = 13.sp, color = Color.DarkGray, modifier = Modifier.testTag("photoStatus"))
        }
    }
}

private fun loadThumbnail(context: Context, uri: Uri): ImageBitmap? = runCatching {
    val opts = BitmapFactory.Options().apply { inSampleSize = 8 }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }?.asImageBitmap()
}.getOrNull()

/** A fresh cache file + FileProvider URI for the camera app to write into. */
private fun newPhotoUri(context: Context): Uri {
    val dir = File(context.cacheDir, "photos").apply { mkdirs() }
    val file = File(dir, "results_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}

@Composable
private fun CrownOption(status: PassStatus, selected: Boolean, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(76.dp)
            .clip(RoundedCornerShape(8.dp))
            .border(
                if (selected) BorderStroke(3.dp, Color.Black) else BorderStroke(1.dp, Color.LightGray),
                RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .testTag("crown_$status")
            .padding(6.dp)
    ) {
        Image(painterResource(status.icon()), contentDescription = null, modifier = Modifier.size(32.dp))
        Text(stringResource(status.label()), fontSize = 11.sp, maxLines = 1)
    }
}

@StringRes
private fun PeripheralType.label(): Int = when (this) {
    PeripheralType.DRUM -> R.string.drum
    PeripheralType.TOUCH_SCREEN -> R.string.touchScreen
    PeripheralType.CONTROLLER_KEYBOARD -> R.string.controllerKeyboard
    PeripheralType.UNKNOWN -> R.string.unknown
}

@StringRes
private fun PassStatus.label(): Int = when (this) {
    PassStatus.FAIL -> R.string.passFail
    PassStatus.PASS -> R.string.passPass
    PassStatus.FULL_COMBO -> R.string.passFullCombo
    PassStatus.DONDER_FULL_COMBO -> R.string.passDonderFullCombo
}

@StringRes
private fun FormProblem.message(): Int = when (this) {
    FormProblem.NO_SONG -> R.string.problemNoSong
    FormProblem.NO_DIFFICULTY -> R.string.problemNoDifficulty
    FormProblem.NO_CROWN -> R.string.problemNoCrown
    FormProblem.MISSING_NUMBERS -> R.string.problemMissingNumbers
    FormProblem.DONDER_FULL_COMBO_WITH_OK_OR_BAD -> R.string.problemDfc
    FormProblem.FULL_COMBO_WITH_BAD -> R.string.problemFc
    FormProblem.COMBO_TOO_HIGH -> R.string.problemCombo
}
