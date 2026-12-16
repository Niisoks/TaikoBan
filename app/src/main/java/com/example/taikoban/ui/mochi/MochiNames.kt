package com.example.taikoban.ui.mochi

import androidx.annotation.StringRes
import com.example.taikoban.R
import com.example.taikoban.objects.MochiColour
import com.example.taikoban.objects.MochiFace
import com.example.taikoban.objects.MochiHat
import com.example.taikoban.objects.ProfileAvatar

@StringRes
fun ProfileAvatar.label(): Int = when (this) {
    ProfileAvatar.DON_CHAN -> R.string.donChan
    ProfileAvatar.MOCHI -> R.string.mochi
}

@StringRes
fun MochiColour.label(): Int = when (this) {
    MochiColour.TOMATO -> R.string.colourTomato
    MochiColour.RASPBERRY -> R.string.colourRaspberry
    MochiColour.CANDY -> R.string.colourCandy
    MochiColour.SAKURA -> R.string.colourSakura
    MochiColour.PEACH -> R.string.colourPeach
    MochiColour.TANGERINE -> R.string.colourTangerine
    MochiColour.GOLD -> R.string.colourGold
    MochiColour.LEMON -> R.string.colourLemon
    MochiColour.LIME -> R.string.colourLime
    MochiColour.LEAF -> R.string.colourLeaf
    MochiColour.MINT -> R.string.colourMint
    MochiColour.TEAL -> R.string.colourTeal
    MochiColour.TURQUOISE -> R.string.colourTurquoise
    MochiColour.SKY -> R.string.colourSky
    MochiColour.OCEAN -> R.string.colourOcean
    MochiColour.PERIWINKLE -> R.string.colourPeriwinkle
    MochiColour.GRAPE -> R.string.colourGrape
    MochiColour.LAVENDER -> R.string.colourLavender
    MochiColour.COCOA -> R.string.colourCocoa
    MochiColour.SILVER -> R.string.colourSilver
}

@StringRes
fun MochiFace.label(): Int = when (this) {
    MochiFace.HAPPY -> R.string.faceHappy
    MochiFace.LAUGHING -> R.string.faceLaughing
    MochiFace.WINK -> R.string.faceWink
    MochiFace.STARSTRUCK -> R.string.faceStarstruck
    MochiFace.LOVE -> R.string.faceLove
    MochiFace.DETERMINED -> R.string.faceDetermined
    MochiFace.ANGRY -> R.string.faceAngry
    MochiFace.CRYING -> R.string.faceCrying
    MochiFace.SURPRISED -> R.string.faceSurprised
    MochiFace.SLEEPY -> R.string.faceSleepy
}

@StringRes
fun MochiHat.label(): Int = when (this) {
    MochiHat.NONE -> R.string.hatNone
    MochiHat.TOP_HAT -> R.string.hatTopHat
    MochiHat.STAR_CAP -> R.string.hatStarCap
    MochiHat.PARTY_HAT -> R.string.hatPartyHat
    MochiHat.PIXEL_CROWN -> R.string.hatPixelCrown
    MochiHat.FESTIVAL_BAND -> R.string.hatFestivalBand
}
