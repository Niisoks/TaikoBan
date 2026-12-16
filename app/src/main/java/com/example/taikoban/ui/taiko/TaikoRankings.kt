package com.example.taikoban.ui.taiko

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.taikoban.R
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.PeripheralType
import com.example.taikoban.objects.Score
import com.example.taikoban.objects.ScoreBoardEntry
import com.example.taikoban.objects.ScoreRank
import com.example.taikoban.objects.Standing
import com.example.taikoban.objects.User
import com.example.taikoban.objects.accuracy

private fun medalColor(position: Int): Color? = when (position) {
    1 -> Color(0xFFFFCC33)
    2 -> Color(0xFFB9C6D6)
    3 -> Color(0xFFD98A52)
    else -> null
}

/** A leaderboard position: a medal for the top three, a plain disc after that. */
@Composable
fun TaikoPosition(position: Int, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    val color = medalColor(position) ?: TaikoColors.Stripe
    val description = stringResource(R.string.positionDescription, position)
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(color.lighter(0.45f), color)))
            .border(3.dp, TaikoColors.Ink, CircleShape)
            .semantics { contentDescription = description }
            .padding(5.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Sized off the medal rather than the system text size, so it always fits in the circle.
        val numberSize = with(LocalDensity.current) { (size * 0.44f).toSp() }
        TaikoFitLabel(position.toString(), fontSize = numberSize)
    }
}

/** A crown that says which one it is to TalkBack. */
@Composable
fun TaikoCrownIcon(status: PassStatus, width: Dp, modifier: Modifier = Modifier) {
    val description = stringResource(status.label())
    TaikoCrown(
        status,
        modifier
            .width(width)
            .semantics { contentDescription = description },
    )
}

private val PodiumStep = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)

/** The first three [standings], on steps: second, first, third. */
@Composable
fun TaikoPodium(standings: List<Standing>, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        for (index in listOf(1, 0, 2)) {
            val standing = standings.getOrNull(index)
            val place = standing?.position ?: (index + 1)
            val color = medalColor(place) ?: TaikoColors.Stripe
            Column(
                Modifier
                    .weight(1f)
                    .semantics(mergeDescendants = true) {},
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (standing != null) {
                    TaikoCrownIcon(standing.score.passStatus, if (index == 0) 34.dp else 28.dp)
                    TaikoAvatar(standing.user, size = if (index == 0) 60.dp else 48.dp)
                    TaikoFitLabel(standing.user.name, Modifier.fillMaxWidth(), fontSize = 13.sp, outline = 3.dp)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        // Shared positions stand on steps of the same height.
                        .heightIn(min = when (place) { 1 -> 96.dp; 2 -> 78.dp; else -> 64.dp })
                        .clip(PodiumStep)
                        .background(Brush.verticalGradient(listOf(color.lighter(0.45f), color)))
                        .border(3.dp, TaikoColors.Ink, PodiumStep)
                        .padding(5.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    TaikoLabel(if (standing == null) "-" else place.toString(), fontSize = 24.sp, outline = 5.dp)
                    standing?.let {
                        TaikoPoints(it, fontSize = 17.sp, outline = 3.5.dp, markSize = 16.dp)
                    }
                }
            }
        }
    }
}

/** A standing's points, with the "?" mark beside them if that play isn't verified. */
@Composable
fun TaikoPoints(
    standing: Standing,
    fontSize: TextUnit,
    outline: Dp,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Center,
    markSize: Dp = 22.dp,
) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TaikoFitLabel(
            standing.score.points.toString(),
            Modifier.weight(1f),
            fontSize = fontSize,
            outline = outline,
            textAlign = textAlign,
        )
        if (!standing.best.verification.isVerified) {
            TaikoUnverifiedMark(Modifier.testTag("unverified_${standing.user.uid}"), size = markSize)
        }
    }
}

/**
 * One player on a leaderboard. [highlighted] is for the local player. When [expanded], [details]
 * shows underneath.
 */
@Composable
fun TaikoStandingRow(
    standing: Standing,
    highlighted: Boolean,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    details: @Composable ColumnScope.() -> Unit,
) {
    val state = stringResource(if (expanded) R.string.detailsShown else R.string.detailsHidden)
    val score = standing.score
    Column(
        modifier
            .fillMaxWidth()
            .animateContentSize()
            .taikoFrame(if (highlighted) TaikoColors.Check else Color.White)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { stateDescription = state }
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                TaikoPosition(standing.position, size = 38.dp)
                TaikoAvatar(standing.user, size = 30.dp)
            }
            Column(Modifier.weight(1f)) {
                TaikoFitLabel(standing.user.name, Modifier.fillMaxWidth(), fontSize = 15.sp, textAlign = TextAlign.Start)
                TaikoPoints(standing, fontSize = 25.sp, outline = 5.dp, textAlign = TextAlign.Start)
                val combo = stringResource(R.string.comboShort, score.combo)
                val summary = score.accuracy?.let { stringResource(R.string.accuracyValue, it) + "  " + combo } ?: combo
                TaikoBody(summary, fontSize = 12.sp, color = TaikoColors.Muted)
            }
            Column(
                // The tag shrinks to fit rather than pushing this column out of line.
                modifier = Modifier.width(84.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TaikoCrownIcon(score.passStatus, 32.dp)
                    score.scoreRank?.let { TaikoRankBadge(it, size = 36.dp) }
                }
                TaikoTag(stringResource(standing.best.type.label()), standing.best.type.tileColor())
            }
        }
        if (expanded) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = details,
            )
        }
    }
}

@Preview
@Composable
private fun TaikoRankingsPreview() {
    val standing = Standing(
        position = 1,
        best = ScoreBoardEntry(
            Score(745, 0, 0, 1005750, 745, 0, 1f, PassStatus.DONDER_FULL_COMBO, DifficultyLevel.EXTREME, ScoreRank.KIWAMI),
            User("preview", "Preview", null),
            PeripheralType.DRUM,
        ),
        bestCrown = PassStatus.DONDER_FULL_COMBO,
        plays = 1,
    )
    Column(Modifier.background(TaikoColors.Skin).padding(12.dp)) {
        TaikoPodium(listOf(standing))
        TaikoStandingRow(standing, highlighted = true, expanded = false, onClick = {}) {}
    }
}
