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
import com.example.taikoban.ocr.NewSongPhoto
import com.example.taikoban.ocr.ScoreImageReader
import com.example.taikoban.ocr.TitleTextReader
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Adds a song that isn't in the list, as unverified. A results photo can fill the Japanese title;
 * the rest is typed. [initialTitle] is what was searched for, [initialPhoto] the submit form's photo.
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
    val titleReader = remember { TitleTextReader() }
    var photoUri by rememberSaveable { mutableStateOf(initialPhoto) }
    fun readPhoto(uri: Uri) {
        photoUri = uri
        formViewModel.readPhoto {
            val photo = withContext(Dispatchers.Default) { ScoreImageReader.get(context).readForNewSong(uri) }
            photo to (photo as? NewSongPhoto.Recognised)?.title?.let { titleReader.read(it) }
        }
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
            )

            TaikoPanel(
                title = stringResource(R.string.song),
                color = form.genre?.getColor() ?: TaikoColors.Teal,
                needsCheck = formViewModel.jpNameFromPhoto,
            ) {
                TaikoTextField(
                    form.enName, formViewModel::setEnName, stringResource(R.string.songEnglishTitleHint),
                    Modifier.testTag("enNameField"), label = stringResource(R.string.songEnglishTitle),
                )
                TaikoTextField(
                    form.jpName, formViewModel::setJpName, stringResource(R.string.songJapaneseTitleHint),
                    Modifier.testTag(if (formViewModel.jpNameFromPhoto) "jpNameField_fromPhoto" else "jpNameField"),
                    label = stringResource(R.string.songJapaneseTitle),
                    needsCheck = formViewModel.jpNameFromPhoto,
                )
                TaikoTextField(
                    form.artist, formViewModel::setArtist, stringResource(R.string.songArtistHint),
                    Modifier.testTag("artistInput"), label = stringResource(R.string.songArtist),
                )
                TaikoTextField(
                    form.series, formViewModel::setSeries, stringResource(R.string.songSeriesHint),
                    Modifier.testTag("seriesInput"), label = stringResource(R.string.songSeries),
                )
            }

            TaikoPanel(title = stringResource(R.string.genre), color = form.genre?.getColor() ?: TaikoColors.Amber) {
                GenrePicker(form.genre, formViewModel::selectGenre)
            }

            TaikoPanel(title = stringResource(R.string.starLevels), color = TaikoColors.Purple) {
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
    is SongPhotoStatus.Done -> when (val p = photo) {
        is NewSongPhoto.Recognised ->
            if (title != null) stringResource(R.string.songPhotoRead, p.gameName) else stringResource(R.string.songPhotoNoTitle)
        NewSongPhoto.NotRecognised -> stringResource(R.string.songPhotoNotRecognised)
        is NewSongPhoto.Failed -> stringResource(R.string.photoFailed, p.message)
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
