package com.example.taikoban.screens

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.SavedStateHandle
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
import com.example.taikoban.ui.taiko.TaikoChip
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
import com.example.taikoban.ui.taiko.TaikoPhotoPanel
import com.example.taikoban.ui.taiko.TaikoUnverifiedMark
import com.example.taikoban.ui.common.rememberPhotoPicker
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SubmitScoreScreen(
    navController: NavController,
    scoreBoardViewModel: LocalScoreBoardViewModel,
    initialSongUid: String? = null,
    initialDifficulty: DifficultyLevel? = null,
    /** This screen's back stack entry's state, where the add song screen leaves the song it added. */
    savedState: SavedStateHandle? = null,
    /** Opens the add song screen with what was searched for and the photo, if there is one. */
    onAddSong: (title: String, photo: Uri?) -> Unit = { _, _ -> },
    formViewModel: SubmitScoreViewModel = viewModel()
) {
    LaunchedEffect(initialSongUid, initialDifficulty) {
        val initialSong = scoreBoardViewModel.scoreBoard.value.firstOrNull { it.song.uid == initialSongUid }?.song
        if (initialSong != null) formViewModel.prefill(initialSong, initialDifficulty)
    }
    // Back from adding a song: pick it.
    LaunchedEffect(savedState) {
        savedState?.getStateFlow<String?>(ADDED_SONG_UID, null)?.collect { uid ->
            if (uid == null) return@collect
            scoreBoardViewModel.songs.firstOrNull { it.uid == uid }?.let(formViewModel::selectSong)
            savedState[ADDED_SONG_UID] = null
        }
    }
    val form = formViewModel.form
    val songs = scoreBoardViewModel.scoreBoard.value.map { it.song }
    val problems = form.problems()
    val details = formViewModel.detailsFromPhoto

    val context = LocalContext.current
    var photoUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    val photos = rememberPhotoPicker { uri ->
        photoUri = uri
        val reader = ScoreImageReader.get(context)
        val currentSongs = scoreBoardViewModel.songs
        formViewModel.readPhoto(currentSongs) { reader.read(uri, currentSongs.map { it.jpName }) }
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
                onCamera = photos.camera,
                onGallery = photos.gallery,
            )

            // --- Proof: only when the photo could be read and the score can actually be sent ---
            if (formViewModel.proof != null && scoreBoardViewModel.account.syncs) {
                TaikoPanel(title = stringResource(R.string.proofTitle), color = TaikoColors.Teal, modifier = Modifier.testTag("proofPanel")) {
                    TaikoBody(stringResource(R.string.proofExplainer), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    TaikoChip(
                        text = stringResource(R.string.proofSend),
                        selected = formViewModel.sendProof,
                        onClick = { formViewModel.chooseSendProof(!formViewModel.sendProof) },
                        color = TaikoColors.Teal,
                        modifier = Modifier.testTag("sendProof"),
                    )
                }
            }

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
                    TaikoButton(
                        stringResource(R.string.addSongAction),
                        onClick = { onAddSong(formViewModel.query.trim(), photoUri) },
                        color = TaikoColors.Green,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("addSong"),
                    )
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
                        scoreBoardViewModel.submitScore(form.song!!.uid, score, form.peripheral, formViewModel.proofToSend)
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
    val message = when (status) {
        PhotoStatus.None -> stringResource(R.string.photoHint)
        PhotoStatus.Reading -> stringResource(R.string.photoReading)
        is PhotoStatus.Done -> when (val r = status.result) {
            is OcrResult.Recognised -> stringResource(R.string.photoRecognised, r.gameName, status.filled, r.readings.size)
            is OcrResult.NotRecognised -> stringResource(R.string.photoNotRecognised)
            is OcrResult.Failed -> stringResource(R.string.photoFailed, r.message)
        }
    }
    TaikoPhotoPanel(photoUri, message, reading = status == PhotoStatus.Reading, onCamera, onGallery) {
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
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                TaikoLabel(song.enName, fontSize = 18.sp)
                if (!song.verification.isVerified) TaikoUnverifiedMark(size = 18.dp)
            }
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

/** Key in the submit screen's saved state for the uid of a song just added. */
const val ADDED_SONG_UID = "addedSongUid"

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
