package com.example.taikoban.screens

import androidx.annotation.StringRes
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

        // --- Song ---
        SectionLabel(R.string.song)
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
            SectionLabel(R.string.difficulty)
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
                            onClick = { formViewModel.update { it.copy(difficulty = level) } }
                        )
                    }
                }
            }
        }

        // --- Crown ---
        SectionLabel(R.string.crown)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PassStatus.values().reversed().forEach { status ->
                CrownOption(
                    status = status,
                    selected = form.passStatus == status,
                    onClick = { formViewModel.update { it.copy(passStatus = status) } }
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

        // --- Numbers ---
        NumberField(R.string.points, form.points, "pointsField", Modifier.fillMaxWidth()) { v ->
            formViewModel.update { it.copy(points = v) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(R.string.good, form.good, "goodField", Modifier.weight(1f)) { v ->
                formViewModel.update { it.copy(good = v) }
            }
            NumberField(R.string.ok, form.ok, "okField", Modifier.weight(1f)) { v ->
                formViewModel.update { it.copy(ok = v) }
            }
            NumberField(R.string.bad, form.bad, "badField", Modifier.weight(1f)) { v ->
                formViewModel.update { it.copy(bad = v) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(R.string.maxCombo, form.combo, "comboField", Modifier.weight(1f)) { v ->
                formViewModel.update { it.copy(combo = v) }
            }
            NumberField(R.string.drumRoll, form.drumRoll, "drumRollField", Modifier.weight(1f)) { v ->
                formViewModel.update { it.copy(drumRoll = v) }
            }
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
private fun SectionLabel(@StringRes text: Int) {
    Text(stringResource(text), style = MaterialTheme.typography.titleMedium)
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
    modifier: Modifier,
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = { typed -> onChange(typed.filter(Char::isDigit).take(9)) },
        label = { Text(stringResource(label), maxLines = 1) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier.testTag(tag)
    )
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
