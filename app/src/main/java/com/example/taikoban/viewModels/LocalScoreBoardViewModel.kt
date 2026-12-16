package com.example.taikoban.viewModels

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import com.example.taikoban.objects.Difficulty
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.data.ProfileStore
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
import com.example.taikoban.objects.User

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

    /** Placeholder owner for submitted scores until accounts exist, named and pictured by [profile]. */
    val localUser: User
        get() = profileState.value.let { User(LOCAL_UID, it.name.trim().ifEmpty { DEFAULT_NAME }, null, it.shownMochi) }

    init {
        // Generation is synchronous, so no coroutine needed (this also keeps the VM usable in JVM tests).
        scoreBoard.value = generateTestScoreBoard()
        filteredScoreBoard.value = scoreBoard.value
    }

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
        val you = localUser
        // Entries keep a copy of their user, so scores already submitted need the new one.
        scoreBoard.value = scoreBoard.value.map { board ->
            if (board.scoreBoardEntries.none { it.user.uid == you.uid }) board
            else board.copy(
                scoreBoardEntries = board.scoreBoardEntries
                    .map { if (it.user.uid == you.uid) it.copy(user = you) else it }
                    .toMutableList()
            )
        }
        filteredScoreBoard.value = scoreBoard.value
    }

    private companion object {
        const val LOCAL_UID = "local"
        const val DEFAULT_NAME = "You"
    }

    /** Adds [score] for [localUser] to the song with [songUid]. Kept in memory only for now. */
    fun submitScore(songUid: String, score: Score, peripheral: PeripheralType) {
        val entry = ScoreBoardEntry(score, localUser, peripheral, System.currentTimeMillis())
        // Copy rather than mutate so Compose sees a new list and recomposes.
        scoreBoard.value = scoreBoard.value.map {
            if (it.song.uid == songUid) it.copy(scoreBoardEntries = (it.scoreBoardEntries + entry).toMutableList())
            else it
        }
        filteredScoreBoard.value = scoreBoard.value
    }

    fun generateTestScoreBoard(): List<ScoreBoardSong> {
        val songs = listOf(
            Song("", "Rolling Star", "ローリンスター", Difficulty(2, 3, 4, 4, 5), "YUI", "", Genre.POP),
            Song("", "Gurenge", "紅蓮華", Difficulty(1, 3, 4, 5, 5), "LiSA", "", Genre.ANIME),
            Song("", "Senbonzakura", "千本桜", Difficulty(2, 3, 4, 4, 5), "Kurousa-P ft. Hatsune Miku", "", Genre.VOCALOID_MUSIC),
            Song("", "Koi Dance", "恋ダンス", Difficulty(1, 2, 3, 4, 5), "Dream5", "", Genre.VARIETY),
            Song("", "Canon in D", "カノン", Difficulty(1, 2, 3, 4, 4), "Johann Pachelbel", "", Genre.CLASSICAL),
            Song("", "Snake Eater", "スネークイーター", Difficulty(3, 4, 4, 5, 5), "Cynthia Harrell", "Metal Gear Solid", Genre.GAME_MUSIC),
            Song("", "Tales of the Abyss Medley", "テイルズオブジアビスメドレー", Difficulty(3, 4, 4, 5, 5), "Motoi Sakuraba", "Tales of the Abyss", Genre.GAME_MUSIC),
            Song("", "Wai Wai World", "ワイワイワールド", Difficulty(2, 3, 4, 5, 5), "Unknown", "Wai Wai World", Genre.NAMCO_ORIGINAL),
            Song("", "Butterfly", "バタフライ", Difficulty(1, 2, 3, 4, 5), "Koji Wada", "Digimon Adventure", Genre.ANIME),
            Song("", "Tetris Theme", "テトリス", Difficulty(1, 2, 3, 4, 5), "Unknown", "Tetris", Genre.GAME_MUSIC),
            Song("", "Carmen Prelude", "カルメン前奏曲", Difficulty(3, 5, 7, 8, 9), "Georges Bizet", "", Genre.CLASSICAL),
            Song("", "Cruel Angel's Thesis", "残酷な天使のテーゼ", Difficulty(2, 4, 6, 8, 9), "Yoko Takahashi", "Neon Genesis Evangelion", Genre.ANIME),
            Song("", "Doraemon Theme", "ドラえもんのうた", Difficulty(3, 5, 6, 7, 8), "Hiroshi Sekiguchi", "Doraemon", Genre.ANIME),
            Song("", "Dragon Ball Z Opening", "ドラゴンボールZ オープニング", Difficulty(3, 5, 6, 8, 9), "Hironobu Kageyama", "Dragon Ball Z", Genre.ANIME),
            Song("", "El Condor Pasa", "エル・コンドル・パサ", Difficulty(3, 4, 6, 7, 8), "Daniel Alomía Robles", "", Genre.VARIETY),
            Song("", "Gimme Chocolate!!", "ギミチョコ！！", Difficulty(2, 4, 6, 8, 9), "BABYMETAL", "", Genre.VARIETY),
            Song("", "Go Go Mario", "ゴーゴーマリオ", Difficulty(3, 5, 7, 8, 9), "Koji Kondo", "Super Mario", Genre.GAME_MUSIC),
            Song("", "God Knows", "ゴッド・ノウズ", Difficulty(3, 5, 6, 8, 9), "Aya Hirano", "The Melancholy of Haruhi Suzumiya", Genre.ANIME),
            Song("", "Hatsune Miku no Shoushitsu", "初音ミクの消失", Difficulty(4, 6, 7, 9, 10), "cosMo", "", Genre.VOCALOID_MUSIC),
            Song("", "Himawari no Yakusoku", "ひまわりの約束", Difficulty(2, 4, 6, 7, 8), "Motohiro Hata", "Stand by Me Doraemon", Genre.ANIME),
            Song("", "Hyadain no Kakakata☆Kataomoi-C", "ヒャダインのカカカタ☆カタオモイ-C", Difficulty(3, 5, 6, 7, 8), "Kenichi Maeyamada", "", Genre.VARIETY),
            Song("", "Jupiter", "ジュピター", Difficulty(4, 6, 7, 8, 9), "Gustav Holst", "", Genre.CLASSICAL),
            Song("", "Kimi no Shiranai Monogatari", "君の知らない物語", Difficulty(3, 5, 6, 7, 8), "Supercell", "Bakemonogatari", Genre.ANIME),
            Song("", "Marisa Stole the Precious Thing", "マリサ・スティール・ザ・プレシャス・シング", Difficulty(3, 5, 6, 8, 9), "IOSYS", "", Genre.VARIETY),
            Song("", "Melancholic", "メランコリック", Difficulty(4, 6, 7, 8, 9), "Junky", "", Genre.VOCALOID_MUSIC),
            Song("", "Miku Miku ni Shite Ageru♪", "ミクミクにしてあげる♪", Difficulty(3, 5, 6, 7, 8), "ika", "", Genre.VOCALOID_MUSIC),
            Song("", "Ren'ai Circulation", "恋愛サーキュレーション", Difficulty(2, 4, 6, 7, 8), "Kana Hanazawa", "Bakemonogatari", Genre.ANIME),
            Song("", "Snow Halation", "スノーハルシネーション", Difficulty(3, 5, 6, 8, 9), "μ's", "Love Live!", Genre.ANIME),
            Song("", "Sousei no Aquarion", "創聖のアクエリオン", Difficulty(3, 5, 6, 8, 9), "AKINO", "Genesis of Aquarion", Genre.ANIME),
            Song("", "Yuzurenai Negai", "ゆずれない願い", Difficulty(3, 5, 6, 7, 8), "Naomi Tamura", "Magic Knight Rayearth", Genre.ANIME)
        )

        val testScores = TestScores()
        return songs
            // Fixed ids, so a leaderboard that's open still finds its song after the process restarts.
            .mapIndexed { i, song -> song.copy(uid = "song$i") }
            .map { ScoreBoardSong(it, testScores.playsFor(it).toMutableList()) }
            .sortedBy { it.song.genre }
    }
}