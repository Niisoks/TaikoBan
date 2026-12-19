package com.example.taikoban.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.example.taikoban.R
import com.example.taikoban.objects.Genre.Companion.getColor
import com.example.taikoban.objects.Genre.Companion.getName
import com.example.taikoban.objects.MochiColour
import com.example.taikoban.objects.MochiFace
import com.example.taikoban.objects.MochiHat
import com.example.taikoban.objects.MochiLook
import com.example.taikoban.objects.Profile
import com.example.taikoban.objects.ProfileAvatar
import com.example.taikoban.ui.NavLocation
import com.example.taikoban.ui.mochi.Mochi
import com.example.taikoban.ui.mochi.color
import com.example.taikoban.ui.mochi.label
import com.example.taikoban.ui.taiko.TaikoBody
import com.example.taikoban.ui.taiko.TaikoChoice
import com.example.taikoban.ui.taiko.TaikoColors
import com.example.taikoban.ui.taiko.TaikoFitLabel
import com.example.taikoban.ui.taiko.TaikoGrid
import com.example.taikoban.ui.taiko.TaikoHeader
import com.example.taikoban.ui.taiko.TaikoPanel
import com.example.taikoban.ui.taiko.TaikoPlayerPicture
import com.example.taikoban.ui.taiko.TaikoTag
import com.example.taikoban.ui.taiko.festivalGround
import com.example.taikoban.ui.taiko.taikoGlow
import com.example.taikoban.viewModels.LocalScoreBoardViewModel

/** Picking and dressing up an avatar. Saves as you go, and the preview stays put while the options scroll. */
@Composable
fun CustomiseAvatarScreen(navController: NavController, viewModel: LocalScoreBoardViewModel) {
    val profile = viewModel.profile.value
    Column(
        Modifier
            .fillMaxSize()
            .festivalGround()
    ) {
        TaikoHeader(
            title = stringResource(R.string.avatar),
            backDescription = stringResource(R.string.back),
            onBack = { navController.popBackStack(NavLocation.CUSTOMISE.route, inclusive = true) },
        )
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (maxWidth > maxHeight) {
                // Sideways there's no height to pin a preview above the options, so it goes beside them.
                val previewSize = minOf(maxHeight - 72.dp, maxWidth * 0.3f).coerceAtLeast(88.dp)
                Row(Modifier.fillMaxSize()) {
                    AvatarPreview(
                        profile,
                        previewSize,
                        Modifier
                            .width(previewSize + 40.dp)
                            .fillMaxHeight(),
                    )
                    Options(profile, viewModel::setAvatar, viewModel::setMochi, Modifier.weight(1f))
                }
            } else {
                val previewSize = minOf(maxHeight * 0.28f, 196.dp)
                Column(Modifier.fillMaxSize()) {
                    AvatarPreview(profile, previewSize, Modifier.fillMaxWidth())
                    // A cord, where the options scroll away under the preview.
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(TaikoColors.Ink)
                    )
                    Options(profile, viewModel::setAvatar, viewModel::setMochi, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun AvatarPreview(profile: Profile, size: Dp, modifier: Modifier) {
    val look = profile.shownMochi
    val summary =
        if (look == null) stringResource(R.string.drumAvatar)
        else stringResource(
            R.string.lookSummary,
            stringResource(look.colour.label()),
            stringResource(look.face.label()),
            stringResource(look.hat.label()),
        )
    Column(
        modifier = modifier.padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        TaikoPlayerPicture(
            look,
            Modifier
                .size(size)
                .testTag("avatarPreview"),
        )
        TaikoFitLabel(summary, Modifier.fillMaxWidth(), fontSize = 15.sp)
    }
}

@Composable
private fun Options(
    profile: Profile,
    onAvatar: (ProfileAvatar) -> Unit,
    onMochi: (MochiLook) -> Unit,
    modifier: Modifier,
) {
    val look = profile.mochi
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        TaikoPanel(stringResource(R.string.character), TaikoColors.Don) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProfileAvatar.values().forEach { avatar ->
                    TaikoChoice(
                        selected = avatar == profile.avatar,
                        anySelected = true,
                        onClick = { onAvatar(avatar) },
                        color = TaikoColors.Amber,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("avatar_$avatar"),
                    ) {
                        TaikoPlayerPicture(if (avatar == ProfileAvatar.MOCHI) look else null, Modifier.size(80.dp))
                        TaikoFitLabel(stringResource(avatar.label()), Modifier.fillMaxWidth(), fontSize = 14.sp)
                    }
                }
            }
        }
        if (profile.avatar == ProfileAvatar.MOCHI) {
            ColourPanel(look, onMochi)
            FacePanel(look, onMochi)
            HatPanel(look, onMochi)
        }
        TaikoBody(stringResource(R.string.savesAsYouGo), Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
    }
}

@Composable
private fun ColourPanel(look: MochiLook, onChange: (MochiLook) -> Unit) {
    TaikoPanel(stringResource(R.string.colour), TaikoColors.Green) {
        TaikoGrid(MochiColour.values().toList(), minCellWidth = 60.dp, scaleWithText = false) { colour, modifier ->
            val name = stringResource(colour.label())
            val selected = colour == look.colour
            Box(
                modifier
                    .aspectRatio(1f)
                    .padding(3.dp)
                    .taikoGlow(selected, CircleShape)
                    .clip(CircleShape)
                    .background(colour.color)
                    .border(3.dp, TaikoColors.Ink, CircleShape)
                    .selectable(selected, role = Role.RadioButton, onClick = { onChange(look.copy(colour = colour)) })
                    .semantics { contentDescription = name }
                    .testTag("colour_$colour")
            )
        }
    }
}

@Composable
private fun FacePanel(look: MochiLook, onChange: (MochiLook) -> Unit) {
    TaikoPanel(stringResource(R.string.expression), TaikoColors.Teal) {
        TaikoGrid(MochiFace.values().toList(), minCellWidth = 92.dp) { face, modifier ->
            TaikoChoice(
                selected = face == look.face,
                anySelected = true,
                onClick = { onChange(look.copy(face = face)) },
                color = TaikoColors.Teal,
                modifier = modifier
                    .padding(3.dp)
                    .testTag("face_$face"),
            ) {
                // Without the hat, so the faces are as big as they can be.
                Mochi(look.copy(face = face, hat = MochiHat.NONE), Modifier.size(68.dp))
                TaikoFitLabel(stringResource(face.label()), Modifier.fillMaxWidth(), fontSize = 12.sp, outline = 3.dp)
            }
        }
    }
}

@Composable
private fun HatPanel(look: MochiLook, onChange: (MochiLook) -> Unit) {
    val scale = LocalDensity.current.fontScale
    TaikoPanel(stringResource(R.string.hat), TaikoColors.Purple) {
        TaikoGrid(MochiHat.values().toList(), minCellWidth = 92.dp) { hat, modifier ->
            TaikoChoice(
                selected = hat == look.hat,
                anySelected = true,
                onClick = { onChange(look.copy(hat = hat)) },
                color = TaikoColors.Purple,
                modifier = modifier
                    .padding(3.dp)
                    .testTag("hat_$hat"),
            ) {
                Mochi(look.copy(hat = hat), Modifier.size(78.dp))
                TaikoFitLabel(stringResource(hat.label()), Modifier.fillMaxWidth(), fontSize = 12.sp, outline = 3.dp)
                // Holds its height without a genre, so the tiles line up.
                Box(Modifier.height(22.dp * scale), contentAlignment = Alignment.Center) {
                    hat.genre?.let { TaikoTag(stringResource(it.getName()), it.getColor()) }
                }
            }
        }
    }
}
