package com.example.taikoban.screens

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.taikoban.R
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.DifficultyLevel.Companion.color
import com.example.taikoban.objects.DifficultyLevel.Companion.name
import com.example.taikoban.objects.Genre
import com.example.taikoban.objects.Genre.Companion.getColor
import com.example.taikoban.objects.Genre.Companion.getName
import com.example.taikoban.objects.Song
import com.example.taikoban.objects.SongProblem
import com.example.taikoban.objects.duplicateIn
import com.example.taikoban.objects.problems
import com.example.taikoban.objects.requiredLevels
import com.example.taikoban.ocr.NewSongReader
import com.example.taikoban.ocr.SongField
import com.example.taikoban.ocr.SongPhotoOutcome
import com.example.taikoban.ui.common.rememberPhotoPicker
import com.example.taikoban.ui.taiko.TaikoBody
import com.example.taikoban.ui.taiko.TaikoBubble
import com.example.taikoban.ui.taiko.TaikoButton
import com.example.taikoban.ui.taiko.TaikoChip
import com.example.taikoban.ui.taiko.TaikoColors
import com.example.taikoban.ui.taiko.TaikoHeader
import com.example.taikoban.ui.taiko.TaikoNumberRow
import com.example.taikoban.ui.taiko.TaikoPanel
import com.example.taikoban.ui.taiko.TaikoPhotoPanel
import com.example.taikoban.ui.taiko.TaikoTextField
import com.example.taikoban.ui.taiko.TaikoUnverifiedMark
import com.example.taikoban.ui.taiko.festivalGround
import com.example.taikoban.viewModels.AddSongViewModel
import com.example.taikoban.viewModels.LocalScoreBoardViewModel
import com.example.taikoban.viewModels.SongPhotoStatus

/**
 * Adds a song that isn't in the list, as unverified. A photo of a song select screen fills most of
 * the form (titles, artist or series, genre, stars); a results screen only the Japanese title. [initialTitle] is what was searched for, [initialPhoto] the submit form's photo.
 * [onAdded] gets the new song.
 */
@Composable
fun AddSongScreen(
    scoreBoardViewModel: LocalScoreBoardViewModel,
    onBack: () -> Unit,
    onAdded: (Song) -> Unit,
    initialTitle: String? = null,
    initialPhoto: Uri? = null,
    formViewModel: AddSongViewModel = viewModel(),
) {
    LaunchedEffect(initialTitle) { formViewModel.prefill(initialTitle) }
    val form = formViewModel.form
    val songs = scoreBoardViewModel.songs
    val problems = form.problems(songs)

    val context = LocalContext.current
    val reader = remember { NewSongReader(context.applicationContext) }
    var photoUri by rememberSaveable { mutableStateOf(initialPhoto) }
    fun readPhoto(uri: Uri) {
        photoUri = uri
        formViewModel.readPhoto { reader.read(uri) }
    }
    val photos = rememberPhotoPicker(::readPhoto)
    // The submit form's photo comes along, so read it straight away.
    LaunchedEffect(initialPhoto) {
        if (initialPhoto != null && formViewModel.photoStatus == SongPhotoStatus.None) readPhoto(initialPhoto)
    }

    Column(
        Modifier
            .fillMaxSize()
            .festivalGround()
    ) {
        TaikoHeader(
            title = stringResource(R.string.addSong),
            backDescription = stringResource(R.string.back),
            onBack = onBack,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            TaikoBubble {
                TaikoUnverifiedMark(size = 28.dp)
                TaikoBody(stringResource(R.string.addSongIntro), textAlign = TextAlign.Center)
            }

            val status = formViewModel.photoStatus
            TaikoPhotoPanel(
                photoUri = photoUri,
                message = status.message(),
                reading = status == SongPhotoStatus.Reading,
                onCamera = photos.camera,
                onGallery = photos.gallery,
                title = stringResource(R.string.songPhoto),
            )

            val fromPhoto = formViewModel.fromPhoto
            TaikoPanel(
                title = stringResource(R.string.song),
                color = form.genre?.getColor() ?: TaikoColors.Teal,
                needsCheck = fromPhoto.isNotEmpty(),
            ) {
                @Composable
                fun Field(field: SongField, value: String, onChange: (String) -> Unit, @StringRes hint: Int, @StringRes label: Int, tag: String) {
                    val checked = field in fromPhoto
                    TaikoTextField(
                        value, onChange, stringResource(hint),
                        Modifier.testTag(if (checked) "${tag}_fromPhoto" else tag),
                        label = stringResource(label),
                        needsCheck = checked,
                    )
                }
                Field(SongField.EN_NAME, form.enName, formViewModel::setEnName, R.string.songEnglishTitleHint, R.string.songEnglishTitle, "enNameField")
                Field(SongField.JP_NAME, form.jpName, formViewModel::setJpName, R.string.songJapaneseTitleHint, R.string.songJapaneseTitle, "jpNameField")
                Field(SongField.ARTIST, form.artist, formViewModel::setArtist, R.string.songArtistHint, R.string.songArtist, "artistInput")
                Field(SongField.SERIES, form.series, formViewModel::setSeries, R.string.songSeriesHint, R.string.songSeries, "seriesInput")
            }

            TaikoPanel(
                title = stringResource(R.string.genre),
                color = form.genre?.getColor() ?: TaikoColors.Amber,
                needsCheck = formViewModel.genreFromPhoto,
            ) {
                GenrePicker(form.genre, formViewModel::selectGenre)
            }

            TaikoPanel(
                title = stringResource(R.string.starLevels),
                color = TaikoColors.Purple,
                needsCheck = formViewModel.starsFromPhoto.isNotEmpty(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    DifficultyLevel.values().forEachIndexed { i, level ->
                        val name = stringResource(level.name())
                        TaikoNumberRow(
                            label = if (level in requiredLevels) name else stringResource(R.string.starsOptional, name),
                            value = form.starsFor(level),
                            onValueChange = { formViewModel.setStars(level, it) },
                            labelColor = level.color(),
                            striped = i % 2 == 0,
                            maxDigits = 2,
                            needsCheck = level in formViewModel.starsFromPhoto,
                            modifier = Modifier.testTag("stars_$level"),
                        )
                    }
                }
            }

            if (problems.isNotEmpty()) {
                TaikoBubble {
                    problems.forEach { problem ->
                        val text = if (problem == SongProblem.ALREADY_ADDED) {
                            stringResource(R.string.problemAlreadyAdded, form.duplicateIn(songs)?.enName.orEmpty())
                        } else {
                            stringResource(problem.message())
                        }
                        TaikoBody(text, color = TaikoColors.Error, textAlign = TextAlign.Center)
                    }
                }
            }
            TaikoButton(
                text = stringResource(R.string.addSong),
                onClick = { scoreBoardViewModel.addSong(form)?.let(onAdded) },
                enabled = problems.isEmpty(),
                studded = true,
                fontSize = 28.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 72.dp)
                    .testTag("addSongButton"),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GenrePicker(selected: Genre?, onSelect: (Genre) -> Unit) {
    FlowRow(Modifier.fillMaxWidth()) {
        Genre.values().forEach { genre ->
            TaikoChip(
                text = stringResource(genre.getName()),
                selected = genre == selected,
                onClick = { onSelect(genre) },
                color = genre.getColor(),
                modifier = Modifier.testTag("genre_$genre"),
            )
        }
    }
}

@Composable
private fun SongPhotoStatus.message(): String = when (this) {
    SongPhotoStatus.None -> stringResource(R.string.songPhotoHint)
    SongPhotoStatus.Reading -> stringResource(R.string.photoReading)
    is SongPhotoStatus.Done -> when (val o = outcome) {
        is SongPhotoOutcome.SongSelect -> stringResource(R.string.songPhotoSelectRead, o.gameName, filled)
        is SongPhotoOutcome.Results ->
            if (filled > 0) stringResource(R.string.songPhotoRead, o.gameName) else stringResource(R.string.songPhotoNoTitle)
        SongPhotoOutcome.NotRecognised -> stringResource(R.string.songPhotoNotRecognised)
        is SongPhotoOutcome.Failed -> stringResource(R.string.photoFailed, o.message)
    }
}

@StringRes
private fun SongProblem.message(): Int = when (this) {
    SongProblem.NO_TITLE -> R.string.problemNoTitle
    SongProblem.NO_GENRE -> R.string.problemNoGenre
    SongProblem.MISSING_STARS -> R.string.problemMissingStars
    SongProblem.STARS_OUT_OF_RANGE -> R.string.problemStarsRange
    SongProblem.ALREADY_ADDED -> R.string.problemAlreadyAdded
}
