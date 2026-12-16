package com.example.taikoban.viewModels

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.taikoban.objects.Difficulty
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.data.Account
import com.example.taikoban.data.ProfileStore
import com.example.taikoban.data.SavedScore
import com.example.taikoban.data.ScoreStore
import com.example.taikoban.data.SongStore
import com.example.taikoban.objects.Genre
import com.example.taikoban.objects.MAX_NAME_LENGTH
import com.example.taikoban.objects.MochiLook
import com.example.taikoban.objects.Profile
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.PeripheralType
import com.example.taikoban.objects.ProfileAvatar
import com.example.taikoban.objects.Score
import com.example.taikoban.objects.ScoreBoardEntry
import com.example.taikoban.objects.ScoreBoardSong
import com.example.taikoban.objects.Song
import com.example.taikoban.objects.SongForm
import com.example.taikoban.objects.toSong
import com.example.taikoban.objects.User
import kotlinx.coroutines.CoroutineScope
import java.util.UUID

class LocalScoreBoardViewModel : ViewModel(){

    val scoreBoard: MutableState<List<ScoreBoardSong>> = mutableStateOf(listOf())
    val filteredScoreBoard: MutableState<List<ScoreBoardSong>> = mutableStateOf(listOf())

    val currentGenre: MutableState<Genre> = mutableStateOf(Genre.POP)
    /** A tapped genre waiting to be scrolled to. */
    val selectedGenre: MutableState<Genre?> = mutableStateOf(null)

    val testSong = ScoreBoardSong(
        Song("testSong", "Dragon Ball Z Opening", "ドラゴンボールZ オープニング", Difficulty(3, 5, 6, 8, 9), "Hironobu Kageyama", "Dragon Ball Z", Genre.ANIME),
        mutableListOf(ScoreBoardEntry(
            Score(1,2,3,4,5,6,7f,PassStatus.PASS, difficultyLevel = DifficultyLevel.EXTRA_EXTREME),
            User("jeff", "jeff", 3))
        )
    )



    private val profileState = mutableStateOf(Profile())
    val profile: State<Profile> get() = profileState

    private var profileStore: ProfileStore? = null

    /** Always [Account.Offline] until sign-in exists; tests stay on it even then (see [com.example.taikoban.data.OfflineOnly]). */
    val account: Account get() = Account.Offline

    /** Owner of submitted scores, named and pictured by [profile]. */
    val localUser: User
        get() = profileState.value.let { User(account.uid, it.name.trim().ifEmpty { DEFAULT_NAME }, null, it.shownMochi) }

    /** Everyone else's plays: placeholders until there's a backend. */
    private val othersBoard: List<ScoreBoardSong> = generateTestScoreBoard()

    /** Your scores: saved ones plus any still being saved. */
    private val yourScores = LocalList<SavedScore>({ it.id }, ::showScores)
    /** Songs players added on this device. */
    private val addedSongs = LocalList<Song>({ it.uid }, ::showScores)

    init {
        // Generation is synchronous, so no coroutine needed (this also keeps the VM usable in JVM tests).
        showScores()
    }

    /**
     * Shows the scores saved in [store], and saves new ones to it. Only the first call counts.
     * [scope] is only a parameter so JVM tests can run it without a main thread.
     */
    fun useScoreStore(store: ScoreStore, scope: CoroutineScope = viewModelScope) =
        yourScores.attach(store.saved(), store::add, scope)

    /** Same as [useScoreStore], for the songs players add. */
    fun useSongStore(store: SongStore, scope: CoroutineScope = viewModelScope) =
        addedSongs.attach(store.saved(), store::add, scope)

    /** Starts from what's saved in [store], and saves changes to it. Only the first call counts. */
    fun useProfileStore(store: ProfileStore) {
        if (profileStore != null) return
        profileStore = store
        applyProfile(store.load())
    }

    fun setName(name: String) = changeProfile(profileState.value.copy(name = name.take(MAX_NAME_LENGTH)))

    fun setAvatar(avatar: ProfileAvatar) = changeProfile(profileState.value.copy(avatar = avatar))

    fun setMochi(look: MochiLook) = changeProfile(profileState.value.copy(mochi = look))

    private fun changeProfile(profile: Profile) {
        applyProfile(profile)
        profileStore?.save(profile)
    }

    private fun applyProfile(profile: Profile) {
        profileState.value = profile
        // Entries keep a copy of their user, so scores already submitted need the new one.
        showScores()
    }

    /**
     * Rebuilds [scoreBoard] from everyone else's plays plus yours, pictured as [localUser]. Added songs
     * go after the built-in ones in their genre.
     */
    private fun showScores() {
        val you = localUser
        val yours = yourScores.items.groupBy { it.songUid }
        val added = addedSongs.items.map { ScoreBoardSong(it, mutableListOf()) }
        scoreBoard.value = (othersBoard + added).sortedBy { it.song.genre }.map { board ->
            val plays = yours[board.song.uid] ?: return@map board
            board.copy(scoreBoardEntries = (board.scoreBoardEntries + plays.map { it.toEntry(you) }).toMutableList())
        }
        filteredScoreBoard.value = scoreBoard.value
    }

    private companion object {
        const val DEFAULT_NAME = "You"
        /** Added songs' ids start with this, so they can never clash with a built-in one. */
        const val ADDED_PREFIX = "added-"
    }

    /** Adds [score] for [localUser] to the song with [songUid]. Shows straight away, and saves if there's a store. */
    fun submitScore(songUid: String, score: Score, peripheral: PeripheralType) {
        yourScores.add(SavedScore(UUID.randomUUID().toString(), songUid, score, peripheral, System.currentTimeMillis()))
    }

    /** Every song, built-in and added. */
    val songs: List<Song> get() = scoreBoard.value.map { it.song }

    /**
     * Adds the song in [form] as unverified, if it has no problems. Returns it, or null if it couldn't
     * be added. Shows straight away, and saves if there's a store.
     */
    fun addSong(form: SongForm): Song? {
        val song = form.toSong(ADDED_PREFIX + UUID.randomUUID(), songs) ?: return null
        addedSongs.add(song)
        return song
    }

    fun generateTestScoreBoard(): List<ScoreBoardSong> {
        // Saved scores point at these ids, so never change one.
        val songs = listOf(
            Song("rolling-star", "Rolling Star", "ローリンスター", Difficulty(2, 3, 4, 4, 5), "YUI", "", Genre.POP),
            Song("gurenge", "Gurenge", "紅蓮華", Difficulty(1, 3, 4, 5, 5), "LiSA", "", Genre.ANIME),
            Song("senbonzakura", "Senbonzakura", "千本桜", Difficulty(2, 3, 4, 4, 5), "Kurousa-P ft. Hatsune Miku", "", Genre.VOCALOID_MUSIC),
            Song("koi-dance", "Koi Dance", "恋ダンス", Difficulty(1, 2, 3, 4, 5), "Dream5", "", Genre.VARIETY),
            Song("canon-in-d", "Canon in D", "カノン", Difficulty(1, 2, 3, 4, 4), "Johann Pachelbel", "", Genre.CLASSICAL),
            Song("snake-eater", "Snake Eater", "スネークイーター", Difficulty(3, 4, 4, 5, 5), "Cynthia Harrell", "Metal Gear Solid", Genre.GAME_MUSIC),
            Song("tales-of-the-abyss-medley", "Tales of the Abyss Medley", "テイルズオブジアビスメドレー", Difficulty(3, 4, 4, 5, 5), "Motoi Sakuraba", "Tales of the Abyss", Genre.GAME_MUSIC),
            Song("wai-wai-world", "Wai Wai World", "ワイワイワールド", Difficulty(2, 3, 4, 5, 5), "Unknown", "Wai Wai World", Genre.NAMCO_ORIGINAL),
            Song("butterfly", "Butterfly", "バタフライ", Difficulty(1, 2, 3, 4, 5), "Koji Wada", "Digimon Adventure", Genre.ANIME),
            Song("tetris-theme", "Tetris Theme", "テトリス", Difficulty(1, 2, 3, 4, 5), "Unknown", "Tetris", Genre.GAME_MUSIC),
            Song("carmen-prelude", "Carmen Prelude", "カルメン前奏曲", Difficulty(3, 5, 7, 8, 9), "Georges Bizet", "", Genre.CLASSICAL),
            Song("cruel-angel-s-thesis", "Cruel Angel's Thesis", "残酷な天使のテーゼ", Difficulty(2, 4, 6, 8, 9), "Yoko Takahashi", "Neon Genesis Evangelion", Genre.ANIME),
            Song("doraemon-theme", "Doraemon Theme", "ドラえもんのうた", Difficulty(3, 5, 6, 7, 8), "Hiroshi Sekiguchi", "Doraemon", Genre.ANIME),
            Song("dragon-ball-z-opening", "Dragon Ball Z Opening", "ドラゴンボールZ オープニング", Difficulty(3, 5, 6, 8, 9), "Hironobu Kageyama", "Dragon Ball Z", Genre.ANIME),
            Song("el-condor-pasa", "El Condor Pasa", "エル・コンドル・パサ", Difficulty(3, 4, 6, 7, 8), "Daniel Alomía Robles", "", Genre.VARIETY),
            Song("gimme-chocolate", "Gimme Chocolate!!", "ギミチョコ！！", Difficulty(2, 4, 6, 8, 9), "BABYMETAL", "", Genre.VARIETY),
            Song("go-go-mario", "Go Go Mario", "ゴーゴーマリオ", Difficulty(3, 5, 7, 8, 9), "Koji Kondo", "Super Mario", Genre.GAME_MUSIC),
            Song("god-knows", "God Knows", "ゴッド・ノウズ", Difficulty(3, 5, 6, 8, 9), "Aya Hirano", "The Melancholy of Haruhi Suzumiya", Genre.ANIME),
            Song("hatsune-miku-no-shoushitsu", "Hatsune Miku no Shoushitsu", "初音ミクの消失", Difficulty(4, 6, 7, 9, 10), "cosMo", "", Genre.VOCALOID_MUSIC),
            Song("himawari-no-yakusoku", "Himawari no Yakusoku", "ひまわりの約束", Difficulty(2, 4, 6, 7, 8), "Motohiro Hata", "Stand by Me Doraemon", Genre.ANIME),
            Song("hyadain-no-kakakatakataomoi-c", "Hyadain no Kakakata☆Kataomoi-C", "ヒャダインのカカカタ☆カタオモイ-C", Difficulty(3, 5, 6, 7, 8), "Kenichi Maeyamada", "", Genre.VARIETY),
            Song("jupiter", "Jupiter", "ジュピター", Difficulty(4, 6, 7, 8, 9), "Gustav Holst", "", Genre.CLASSICAL),
            Song("kimi-no-shiranai-monogatari", "Kimi no Shiranai Monogatari", "君の知らない物語", Difficulty(3, 5, 6, 7, 8), "Supercell", "Bakemonogatari", Genre.ANIME),
            Song("marisa-stole-the-precious-thing", "Marisa Stole the Precious Thing", "マリサ・スティール・ザ・プレシャス・シング", Difficulty(3, 5, 6, 8, 9), "IOSYS", "", Genre.VARIETY),
            Song("melancholic", "Melancholic", "メランコリック", Difficulty(4, 6, 7, 8, 9), "Junky", "", Genre.VOCALOID_MUSIC),
            Song("miku-miku-ni-shite-ageru", "Miku Miku ni Shite Ageru♪", "ミクミクにしてあげる♪", Difficulty(3, 5, 6, 7, 8), "ika", "", Genre.VOCALOID_MUSIC),
            Song("ren-ai-circulation", "Ren'ai Circulation", "恋愛サーキュレーション", Difficulty(2, 4, 6, 7, 8), "Kana Hanazawa", "Bakemonogatari", Genre.ANIME),
            Song("snow-halation", "Snow Halation", "スノーハルシネーション", Difficulty(3, 5, 6, 8, 9), "μ's", "Love Live!", Genre.ANIME),
            Song("sousei-no-aquarion", "Sousei no Aquarion", "創聖のアクエリオン", Difficulty(3, 5, 6, 8, 9), "AKINO", "Genesis of Aquarion", Genre.ANIME),
            Song("yuzurenai-negai", "Yuzurenai Negai", "ゆずれない願い", Difficulty(3, 5, 6, 7, 8), "Naomi Tamura", "Magic Knight Rayearth", Genre.ANIME)
        )

        val testScores = TestScores()
        return songs
            .map { ScoreBoardSong(it, testScores.playsFor(it).toMutableList()) }
            .sortedBy { it.song.genre }
    }
}