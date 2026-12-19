package com.example.taikoban.data

import android.content.Context
import com.example.taikoban.objects.MAX_NAME_LENGTH
import com.example.taikoban.objects.MochiLook
import com.example.taikoban.objects.Profile

/** Somewhere the profile is kept. Swap this out when there are accounts. */
interface ProfileStore {
    fun load(): Profile
    fun save(profile: Profile)
}

/** Keeps the profile on this device. */
class PreferencesProfileStore(context: Context) : ProfileStore {
    private val preferences = context.applicationContext.getSharedPreferences(fileName(), Context.MODE_PRIVATE)

    override fun load(): Profile = profileFrom { preferences.getString(it, null) }

    override fun save(profile: Profile) {
        val editor = preferences.edit()
        profile.toValues().forEach { (key, value) -> editor.putString(key, value) }
        editor.apply()
    }

    companion object {
        const val FILE = "profile"

        /** The preferences file for this run: your own, the demo's or the tests' (see [DataSpace]). */
        fun fileName(): String = FILE + DataSpace.suffix
    }
}

private const val NAME = "name"
private const val AVATAR = "avatar"
private const val COLOUR = "colour"
private const val FACE = "face"
private const val HAT = "hat"
private const val GAMES = "games"

internal fun Profile.toValues(): Map<String, String> = mapOf(
    NAME to name,
    AVATAR to avatar.name,
    COLOUR to mochi.colour.name,
    FACE to mochi.face.name,
    HAT to mochi.hat.name,
    // Game ids are lower case letters, digits and dashes, so a comma can't be in one.
    GAMES to ownedGames.sorted().joinToString(","),
)

/** Anything missing or unknown (say, from a newer version) falls back to the default. */
internal fun profileFrom(read: (String) -> String?): Profile {
    val default = Profile()
    return Profile(
        name = read(NAME).orEmpty().take(MAX_NAME_LENGTH),
        avatar = named(read(AVATAR), default.avatar),
        mochi = MochiLook(
            colour = named(read(COLOUR), default.mochi.colour),
            face = named(read(FACE), default.mochi.face),
            hat = named(read(HAT), default.mochi.hat),
        ),
        ownedGames = read(GAMES).orEmpty().split(',').filter { it.isNotBlank() }.toSet(),
    )
}

private inline fun <reified T : Enum<T>> named(name: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: default
