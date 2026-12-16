package com.example.taikoban.objects

// The names of these enums' values are what gets saved, so add to them freely but don't rename them.

/** Whose picture a player goes by. */
enum class ProfileAvatar { DON_CHAN, MOCHI }

/** The 20 colours a mochi comes in. None so dark that its face gets lost. */
enum class MochiColour(val argb: Long) {
    TOMATO(0xFFF94827),
    RASPBERRY(0xFFD6336C),
    CANDY(0xFFFF63C3),
    SAKURA(0xFFFFB3CB),
    PEACH(0xFFFFC49B),
    TANGERINE(0xFFFF8C1A),
    GOLD(0xFFD9A520),
    LEMON(0xFFFFE94A),
    LIME(0xFFA6DB3A),
    LEAF(0xFF3FAE5A),
    MINT(0xFF9AEBC8),
    TEAL(0xFF1C9C8F),
    TURQUOISE(0xFF45CBE0),
    SKY(0xFFA9D2FF),
    OCEAN(0xFF3B7DE0),
    PERIWINKLE(0xFF8884EC),
    GRAPE(0xFF9D4FD0),
    LAVENDER(0xFFD3B8F2),
    COCOA(0xFFA9744C),
    SILVER(0xFFC3C7CE),
}

enum class MochiFace { HAPPY, LAUGHING, WINK, STARSTRUCK, LOVE, DETERMINED, ANGRY, CRYING, SURPRISED, SLEEPY }

/** The hats, each themed on a genre of songs. */
enum class MochiHat(val genre: Genre?) {
    NONE(null),
    TOP_HAT(Genre.CLASSICAL),
    STAR_CAP(Genre.POP),
    PARTY_HAT(Genre.VARIETY),
    PIXEL_CROWN(Genre.GAME_MUSIC),
    FESTIVAL_BAND(Genre.NAMCO_ORIGINAL),
}

/** How a player has dressed up their mochi. */
data class MochiLook(
    val colour: MochiColour = MochiColour.SAKURA,
    val face: MochiFace = MochiFace.HAPPY,
    val hat: MochiHat = MochiHat.NONE,
)
