package com.example.taikoban.screens

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.taikoban.R
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.DifficultyLevel.Companion.name
import com.example.taikoban.objects.FormProblem
import com.example.taikoban.objects.Genre.Companion.getColor
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.PeripheralType
import com.example.taikoban.objects.ScoreRank
import com.example.taikoban.objects.Song
import com.example.taikoban.objects.problems
import com.example.taikoban.objects.toScore
import com.example.taikoban.ocr.OcrField
import com.example.taikoban.ocr.OcrResult
import com.example.taikoban.ocr.ScoreImageReader
import com.example.taikoban.ui.taiko.TaikoBody
import com.example.taikoban.ui.taiko.TaikoBubble
import com.example.taikoban.ui.taiko.TaikoButton
import com.example.taikoban.ui.taiko.TaikoChoice
import com.example.taikoban.ui.taiko.TaikoColors
import com.example.taikoban.ui.taiko.TaikoCrown
import com.example.taikoban.ui.taiko.TaikoGauge
import com.example.taikoban.ui.taiko.TaikoHeader
import com.example.taikoban.ui.taiko.TaikoLabel
import com.example.taikoban.ui.taiko.TaikoNumberRow
import com.example.taikoban.ui.taiko.TaikoPanel
import com.example.taikoban.ui.taiko.TaikoRankBadge
import com.example.taikoban.ui.taiko.TaikoShapes
import com.example.taikoban.ui.taiko.TaikoTextField
import com.example.taikoban.ui.taiko.taikoFrame
import com.example.taikoban.ui.taiko.taikoInset
import com.example.taikoban.ui.NavLocation
import com.example.taikoban.ui.taiko.TaikoDifficultyPicker
import com.example.taikoban.ui.taiko.TaikoSongInfo
import com.example.taikoban.ui.taiko.festivalGround
import com.example.taikoban.ui.taiko.label
import com.example.taikoban.ui.taiko.tileColor
import com.example.taikoban.viewModels.LocalScoreBoardViewModel
import com.example.taikoban.viewModels.PhotoDetail
import com.example.taikoban.viewModels.PhotoStatus
import com.example.taikoban.viewModels.SubmitScoreViewModel
import com.example.taikoban.viewModels.valueOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SubmitScoreScreen(
    navController: NavController,
    scoreBoardViewModel: LocalScoreBoardViewModel,
    initialSongUid: String? = null,
    initialDifficulty: DifficultyLevel? = null,
    formViewModel: SubmitScoreViewModel = viewModel()
) {
    LaunchedEffect(initialSongUid, initialDifficulty) {
        val initialSong = scoreBoardViewModel.scoreBoard.value.firstOrNull { it.song.uid == initialSongUid }?.song
        if (initialSong != null) formViewModel.prefill(initialSong, initialDifficulty)
    }
    val form = formViewModel.form
    val songs = scoreBoardViewModel.scoreBoard.value.map { it.song }
    val problems = form.problems()
    val details = formViewModel.detailsFromPhoto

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
        Modifier
            .fillMaxSize()
            .festivalGround()
    ) {
        TaikoHeader(
            title = stringResource(R.string.submitScore),
            backDescription = stringResource(R.string.back),
            onBack = { navController.popBackStack(NavLocation.SUBMIT_SCORE.route, inclusive = true) },
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // --- Photo (OCR fills the form below) ---
            PhotoPanel(
                status = formViewModel.photoStatus,
                photoUri = photoUri,
                difficulty = form.difficulty.takeIf { form.song == null && PhotoDetail.DIFFICULTY in details },
                rank = form.scoreRank,
                increase = form.bestScoreIncrease,
                onCamera = {
                    val uri = newPhotoUri(context)
                    pendingCameraUri = uri
                    cameraLauncher.launch(uri)
                },
                onGallery = {
                    galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
            )

            // --- Song ---
            val song = form.song
            val songPanel = remember { BringIntoViewRequester() }
            val query = formViewModel.query
            LaunchedEffect(query) {
                if (query.isNotBlank() && formViewModel.form.song == null) {
                    withFrameNanos { } // let the results lay out first
                    songPanel.bringIntoView()
                }
            }
            TaikoPanel(
                title = stringResource(R.string.song),
                color = song?.genre?.getColor() ?: TaikoColors.Teal,
                needsCheck = PhotoDetail.SONG in details,
                modifier = Modifier.bringIntoViewRequester(songPanel),
            ) {
                if (song == null) {
                    TaikoTextField(
                        value = formViewModel.query,
                        onValueChange = { formViewModel.query = it },
                        placeholder = stringResource(R.string.searchSong),
                        modifier = Modifier.testTag("songSearch"),
                    )
                    formViewModel.searchResults(songs).forEach { result ->
                        SongResult(result) { formViewModel.selectSong(result) }
                    }
                } else {
                    TaikoSongInfo(song) {
                        TaikoButton(
                            stringResource(R.string.change),
                            onClick = { formViewModel.clearSong() },
                            color = TaikoColors.Ka,
                            modifier = Modifier.testTag("changeSong"),
                        )
                    }
                }
            }

            // --- Difficulty (only the ones this song has) ---
            if (song != null) {
                TaikoPanel(
                    title = stringResource(R.string.difficulty),
                    color = TaikoColors.Purple,
                    needsCheck = PhotoDetail.DIFFICULTY in details,
                ) {
                    TaikoDifficultyPicker(song, form.difficulty, formViewModel::selectDifficulty)
                }
            }

            // --- Crown ---
            TaikoPanel(
                title = stringResource(R.string.crown),
                color = TaikoColors.Amber,
                needsCheck = PhotoDetail.CROWN in details,
            ) {
                CrownPicker(form.passStatus, formViewModel::selectCrown)
            }

            // --- Controller ---
            TaikoPanel(title = stringResource(R.string.controller), color = TaikoColors.Green) {
                ControllerPicker(form.peripheral) { type -> formViewModel.update { it.copy(peripheral = type) } }
            }

            // --- Results (tinted while they hold an unedited value read from the photo) ---
            ResultsPanel(formViewModel)

            // --- Problems + submit ---
            if (problems.isNotEmpty()) {
                TaikoBubble {
                    problems.forEach { problem ->
                        TaikoBody(stringResource(problem.message()), color = TaikoColors.Error, textAlign = TextAlign.Center)
                    }
                }
            }
            TaikoButton(
                text = stringResource(R.string.submit),
                onClick = {
                    val score = form.toScore() ?: return@TaikoButton
                    // Only the tap that actually closes the form submits, so a double tap can't post twice.
                    if (navController.popBackStack(NavLocation.SUBMIT_SCORE.route, inclusive = true)) {
                        scoreBoardViewModel.submitScore(form.song!!.uid, score, form.peripheral)
                    }
                },
                enabled = problems.isEmpty(),
                studded = true,
                fontSize = 28.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 72.dp)
                    .testTag("submitButton"),
            )
        }
    }
}

/** Camera / gallery buttons, the photo, and what the OCR found that has no input of its own. */
@Composable
private fun PhotoPanel(
    status: PhotoStatus,
    photoUri: Uri?,
    difficulty: DifficultyLevel?,
    rank: ScoreRank?,
    increase: Int?,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
) {
    val context = LocalContext.current
    val thumbnail by produceState<ImageBitmap?>(null, photoUri) {
        value = photoUri?.let { uri -> withContext(Dispatchers.IO) { loadThumbnail(context, uri) } }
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
    TaikoPanel(title = stringResource(R.string.photo), color = TaikoColors.Orange) {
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
            if (status == PhotoStatus.Reading) {
                CircularProgressIndicator(Modifier.size(20.dp), color = TaikoColors.Don, strokeWidth = 3.dp)
            }
            TaikoBody(message, modifier = Modifier.testTag("photoStatus"), textAlign = TextAlign.Center)
        }
        PhotoExtras(difficulty, rank, increase)
    }
}

/** What was read from the photo that has no input of its own (or not yet, before a song is picked). */
@Composable
private fun PhotoExtras(difficulty: DifficultyLevel?, rank: ScoreRank?, increase: Int?) {
    if (difficulty == null && rank == null && increase == null) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .taikoFrame(TaikoColors.Check, TaikoShapes.Control)
            .padding(10.dp)
            .testTag("photoExtras"),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        rank?.let { TaikoRankBadge(it) }
        Column(Modifier.weight(1f)) {
            increase?.let { TaikoLabel(stringResource(R.string.photoNewBest, it), fontSize = 18.sp) }
            rank?.let { TaikoBody(stringResource(R.string.photoRank, stringResource(it.label()))) }
            difficulty?.let { TaikoBody(stringResource(R.string.photoDifficulty, stringResource(it.name()))) }
        }
    }
}

/** A search hit, as a small version of the song list's card. */
@Composable
private fun SongResult(song: Song, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .taikoFrame(song.genre.getColor(), TaikoShapes.Control)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("songResult")
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .taikoInset()
                .padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TaikoLabel(song.enName, fontSize = 18.sp)
            TaikoBody(song.jpName, fontSize = 12.sp, color = TaikoColors.Muted, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun CrownPicker(selected: PassStatus?, onSelect: (PassStatus) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Four across only while "Donderful" fits on one line, allowing for large system text.
        val columns = if (maxWidth < CrownsInOneRow * LocalDensity.current.fontScale) 2 else 4
        Column {
            PassStatus.values().reversed().chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { status -> CrownTile(status, selected, Modifier.weight(1f), onSelect) }
                }
            }
        }
    }
}

private val CrownsInOneRow = 296.dp

@Composable
private fun CrownTile(status: PassStatus, selected: PassStatus?, modifier: Modifier, onSelect: (PassStatus) -> Unit) {
    TaikoChoice(
        selected = status == selected,
        anySelected = selected != null,
        onClick = { onSelect(status) },
        color = status.tileColor(),
        modifier = modifier
            .heightIn(min = 106.dp)
            .testTag("crown_$status"),
    ) {
        TaikoCrown(status, Modifier.width(44.dp))
        TaikoLabel(stringResource(status.label()), fontSize = 11.sp, outline = 3.dp, maxLines = 2)
    }
}

@Composable
private fun ControllerPicker(selected: PeripheralType, onSelect: (PeripheralType) -> Unit) {
    Column {
        PeripheralType.values().toList().chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth()) {
                pair.forEach { type ->
                    TaikoChoice(
                        selected = type == selected,
                        anySelected = true,
                        onClick = { onSelect(type) },
                        color = type.tileColor(),
                        modifier = Modifier
                            .weight(1f)
                            .height(64.dp)
                            .testTag("peripheral_$type"),
                    ) {
                        TaikoLabel(stringResource(type.label()), fontSize = 17.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** The numbers, stacked as tallies under the score. */
@Composable
private fun ResultsPanel(viewModel: SubmitScoreViewModel) {
    val form = viewModel.form
    val gaugeFromPhoto = PhotoDetail.GAUGE in viewModel.detailsFromPhoto

    @Composable
    fun Tally(
        field: OcrField,
        @StringRes label: Int,
        tag: String,
        color: Color,
        striped: Boolean = false,
        hero: Boolean = false,
    ) {
        val fromPhoto = field in viewModel.fromPhoto
        TaikoNumberRow(
            label = stringResource(label),
            value = form.valueOf(field),
            onValueChange = { viewModel.setNumber(field, it) },
            labelColor = color,
            striped = striped,
            background = if (hero) TaikoColors.Don else null,
            fontSize = if (hero) 36.sp else 25.sp,
            needsCheck = fromPhoto,
            modifier = Modifier.testTag(if (fromPhoto) "${tag}_fromPhoto" else tag),
        )
    }

    TaikoPanel(
        title = stringResource(R.string.results),
        color = TaikoColors.Don,
        needsCheck = viewModel.fromPhoto.isNotEmpty() || gaugeFromPhoto,
    ) {
        Tally(OcrField.POINTS, R.string.points, "pointsField", Color.White, hero = true)
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Tally(OcrField.GOOD, R.string.good, "goodField", TaikoColors.Good, striped = true)
            Tally(OcrField.OK, R.string.ok, "okField", TaikoColors.Ok)
            Tally(OcrField.BAD, R.string.bad, "badField", TaikoColors.Bad, striped = true)
            Tally(OcrField.DRUM_ROLL, R.string.drumRoll, "drumRollField", TaikoColors.Roll)
            Tally(OcrField.COMBO, R.string.maxCombo, "comboField", TaikoColors.Combo, striped = true)
        }
        TaikoGauge(form.gauge.toIntOrNull() ?: 0)
        TaikoNumberRow(
            label = stringResource(R.string.soulGauge),
            value = form.gauge,
            onValueChange = viewModel::setGauge,
            labelColor = TaikoColors.Check,
            suffix = "%",
            maxDigits = 3,
            needsCheck = gaugeFromPhoto,
            modifier = Modifier.testTag(if (gaugeFromPhoto) "gaugeField_fromPhoto" else "gaugeField"),
        )
    }
}

private fun loadThumbnail(context: Context, uri: Uri): ImageBitmap? = runCatching {
    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }?.asImageBitmap()
}.getOrNull()

/** A fresh cache file + FileProvider URI for the camera app to write into. */
private fun newPhotoUri(context: Context): Uri {
    val dir = File(context.cacheDir, "photos").apply { mkdirs() }
    val file = File(dir, "results_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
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
