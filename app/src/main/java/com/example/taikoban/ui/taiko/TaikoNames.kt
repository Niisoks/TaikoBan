package com.example.taikoban.ui.taiko

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import com.example.taikoban.R
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.PeripheralType
import com.example.taikoban.objects.ScoreRank

// What each value is called and coloured, the same on every Taiko styled screen.

@StringRes
fun ScoreRank.label(): Int = when (this) {
    ScoreRank.IKI_WHITE -> R.string.rankIkiWhite
    ScoreRank.IKI_BRONZE -> R.string.rankIkiBronze
    ScoreRank.IKI_SILVER -> R.string.rankIkiSilver
    ScoreRank.MIYABI_GOLD -> R.string.rankMiyabiGold
    ScoreRank.MIYABI_PINK -> R.string.rankMiyabiPink
    ScoreRank.MIYABI_PURPLE -> R.string.rankMiyabiPurple
    ScoreRank.KIWAMI -> R.string.rankKiwami
}

@StringRes
fun PeripheralType.label(): Int = when (this) {
    PeripheralType.DRUM -> R.string.drum
    PeripheralType.TOUCH_SCREEN -> R.string.touchScreen
    PeripheralType.CONTROLLER_KEYBOARD -> R.string.controllerKeyboard
    PeripheralType.UNKNOWN -> R.string.unknown
}

fun PeripheralType.tileColor(): Color = when (this) {
    PeripheralType.DRUM -> TaikoColors.Don
    PeripheralType.TOUCH_SCREEN -> TaikoColors.Ka
    PeripheralType.CONTROLLER_KEYBOARD -> TaikoColors.Green
    PeripheralType.UNKNOWN -> TaikoColors.Purple
}

@StringRes
fun PassStatus.label(): Int = when (this) {
    PassStatus.FAIL -> R.string.passFail
    PassStatus.PASS -> R.string.passPass
    PassStatus.FULL_COMBO -> R.string.passFullCombo
    PassStatus.DONDER_FULL_COMBO -> R.string.passDonderFullCombo
}

fun PassStatus.tileColor(): Color = when (this) {
    PassStatus.FAIL -> Color(0xFF8D8985)
    PassStatus.PASS -> Color(0xFF5FA8B5)
    PassStatus.FULL_COMBO -> TaikoColors.Gold
    PassStatus.DONDER_FULL_COMBO -> TaikoColors.Purple
}
