package com.example.taikoban.viewModels

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.taikoban.objects.Difficulty
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.data.Account
import com.example.taikoban.data.AuthRepository
import com.example.taikoban.data.GoogleIdToken
import com.example.taikoban.data.NoGoogleAccountException
import com.example.taikoban.data.AccountDeletion
import com.example.taikoban.data.Catalogue
import com.example.taikoban.data.DataExport
import com.example.taikoban.data.ProfileSync
import com.example.taikoban.data.ReviewAction
import com.example.taikoban.data.ScoreModeration
import com.example.taikoban.data.ProofFiles
import com.example.taikoban.data.ProofWithdrawer
import com.example.taikoban.data.RemoteBoard
import com.example.taikoban.data.RemotePlay
import com.example.taikoban.data.SyncOutcome
import com.example.taikoban.data.SyncStatus
import com.example.taikoban.data.SignInCancelledException
import com.example.taikoban.data.ProfileStore
import com.example.taikoban.data.SavedScore
import com.example.taikoban.data.ScoreStore
import com.example.taikoban.data.SongStore
import com.example.taikoban.objects.Game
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
import com.example.taikoban.objects.inGames
import com.example.taikoban.objects.matching
import com.example.taikoban.objects.toSong
import com.example.taikoban.objects.User
import com.example.taikoban.ocr.ProofPhoto
import com.example.taikoban.objects.Verification
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.util.UUID

/** How an account deletion or a data export is going. */
sealed class PrivacyStatus {
    object Idle : PrivacyStatus()
    object Working : PrivacyStatus()
    data class Failed(val message: String) : PrivacyStatus()
}

/** How the last sign-in attempt went. */
sealed class SignInStatus {
    object Idle : SignInStatus()
    object Working : SignInStatus()
    object NoGoogleAccount : SignInStatus()
    data class Failed(val message: String) : SignInStatus()
}

class LocalScoreBoardViewModel : ViewModel(){

    val scoreBoard: MutableState<List<ScoreBoardSong>> = mutableStateOf(listOf())
    val filteredScoreBoard: MutableState<List<ScoreBoardSong>> = mutableStateOf(listOf())

    /** Whether the song list's search bar is open. */
    var searchOpen by mutableStateOf(false)
        private set

    /** What's typed in the search bar; the song list only shows songs that match it. */
    var searchQuery by mutableStateOf("")
        private set

    /**
     * Whether the song list is limited to the games the player owns. On every time the list is opened (see
     * [resetGameFilter]); it only does anything once they've picked at least one game on the profile page.
     */
    var onlyMyGames by mutableStateOf(true)
        private set

    fun limitToMyGames(on: Boolean) {
        onlyMyGames = on
        showScores()
    }

    /** The song list was opened: the filter is back on. */
    fun resetGameFilter() = limitToMyGames(true)

    /** Marks [gameId] as owned, or not. */
    fun setGameOwned(gameId: String, owned: Boolean) {
        val now = profileState.value.ownedGames
        changeProfile(profileState.value.copy(ownedGames = if (owned) now + gameId else now - gameId))
    }

    /** Owns every game in the catalogue, or none. */
    fun setAllGamesOwned(owned: Boolean) =
        changeProfile(profileState.value.copy(ownedGames = if (owned) games.mapTo(HashSet()) { it.id } else emptySet()))

    fun openSearch() {
        searchOpen = true
    }

    /** Closing the search clears it, so the whole list comes back. */
    fun closeSearch() {
        searchOpen = false
        searchQuery = ""
        showScores()
    }

    fun search(query: String) {
        searchQuery = query
        showScores()
    }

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

    private val accountState = mutableStateOf<Account>(Account.Offline)

    /** [Account.Offline] until signed in with Google. Tests always stay offline (see [com.example.taikoban.data.OfflineOnly]). */
    val account: Account get() = accountState.value

    /** How the last sign-in attempt went, for the profile screen. */
    var signInStatus by mutableStateOf<SignInStatus>(SignInStatus.Idle)
        private set

    /** Whether the server says this account is an admin. Only decides whether the review screen is offered. */
    var isAdmin by mutableStateOf(false)
        private set

    private var adminCheck: (suspend () -> Boolean)? = null
    private var moderation: ScoreModeration? = null
    private var syncNow: (suspend () -> SyncOutcome)? = null
    private var retryLater: () -> Unit = {}

    /** True whenever a sync is running, whoever started it: the sync button spins while this is. */
    var syncing by mutableStateOf(false)
        private set

    /**
     * Follows [status] for the sync button's spinner, and says how to sync right now (for the button) and
     * how to ask for another go later when that couldn't be done. Only the first call counts.
     */
    fun useSync(
        status: SyncStatus,
        run: suspend () -> SyncOutcome,
        retryLater: () -> Unit,
        scope: CoroutineScope = viewModelScope,
    ) {
        if (syncNow != null) return
        syncNow = run
        this.retryLater = retryLater
        scope.launch { status.syncing.collect { syncing = it } }
    }

    /** The sync button: sends what's waiting and downloads the boards now. Nothing to do when signed out. */
    fun syncNow(scope: CoroutineScope = viewModelScope) {
        val run = syncNow ?: return
        if (!account.syncs || syncing) return
        scope.launch {
            // One that couldn't reach the server is tried again once there's a connection.
            if (run() == SyncOutcome.RETRY) retryLater()
        }
    }
    private var deletion: AccountDeletion? = null
    private var export: DataExport? = null

    var deletionStatus by mutableStateOf<PrivacyStatus>(PrivacyStatus.Idle)
        private set

    var exportStatus by mutableStateOf<PrivacyStatus>(PrivacyStatus.Idle)
        private set

    /** How the account is deleted and its data exported. Only the first call counts. */
    fun usePrivacy(deletion: AccountDeletion, export: DataExport) {
        if (this.deletion != null) return
        this.deletion = deletion
        this.export = export
    }

    /** Deletes the account on the server and signs out. Your scores stay on this device. */
    fun deleteAccount(scope: CoroutineScope = viewModelScope) {
        val deletion = deletion ?: return
        if (deletionStatus == PrivacyStatus.Working) return
        deletionStatus = PrivacyStatus.Working
        scope.launch {
            deletionStatus = try {
                deletion.delete()
                PrivacyStatus.Idle
            } catch (e: java.io.IOException) {
                PrivacyStatus.Failed(e.message ?: "Couldn't delete the account")
            }
        }
    }

    /** Gets a copy of everything the server holds about you, as JSON text, and hands it to [onReady]. */
    fun exportData(scope: CoroutineScope = viewModelScope, onReady: (String) -> Unit) {
        val export = export ?: return
        if (exportStatus == PrivacyStatus.Working) return
        exportStatus = PrivacyStatus.Working
        scope.launch {
            exportStatus = try {
                val json = export.build()
                onReady(json)
                PrivacyStatus.Idle
            } catch (e: java.io.IOException) {
                PrivacyStatus.Failed(e.message ?: "Couldn't get your data")
            }
        }
    }

    /** Why the last admin action on a score didn't go through, until the next one. */
    var moderationProblem by mutableStateOf<String?>(null)
        private set

    /** How an admin verifies, unverifies or deletes a score from the leaderboard. Only the first call counts. */
    fun useModeration(moderation: ScoreModeration) {
        if (this.moderation == null) this.moderation = moderation
    }

    /**
     * An admin's [action] on [entry]'s score. Does nothing for a score the server doesn't have, or when
     * not an admin (the server refuses a non-admin anyway). Failures show in [moderationProblem].
     */
    fun moderate(entry: ScoreBoardEntry, action: ReviewAction, scope: CoroutineScope = viewModelScope) {
        val moderation = moderation ?: return
        val id = entry.id ?: return
        if (!isAdmin) return
        moderationProblem = null
        scope.launch {
            try {
                moderation.apply(id, action)
            } catch (e: java.io.IOException) {
                moderationProblem = e.message ?: "Couldn't do that"
            }
        }
    }

    /** How to ask the server whether the signed-in account is an admin. Only the first call counts. */
    fun useAdminCheck(check: suspend () -> Boolean) {
        if (adminCheck == null) adminCheck = check
    }

    private var auth: AuthRepository? = null
    private var profileSync: ProfileSync? = null
    private var authScope: CoroutineScope? = null
    private var profilePush: Job? = null

    /** Owner of submitted scores, named and pictured by [profile]. */
    val localUser: User
        get() = profileState.value.let { User(account.uid, it.name.trim().ifEmpty { DEFAULT_NAME }, null, it.shownMochi) }

    /** Everyone else's plays: placeholders until the first download from the server has anything. */
    private val othersBoard: List<ScoreBoardSong> = generateTestScoreBoard()

    /** The big song catalogue, once it has loaded (off the main thread): every game and the songs that aren't in the hand-made list. */
    private var catalogue: Catalogue? = null
    private var catalogueBoards: List<ScoreBoardSong> = emptyList()

    /** Every Taiko game the catalogue knows, oldest first; what [Song.game] and [Song.games] point at. */
    var games by mutableStateOf<List<Game>>(emptyList())
        private set

    /**
     * Adds [catalogue]'s songs to the list, with no scores on them. The few songs listed by hand keep their
     * ids and placeholder plays and just gain their games. Only the first call counts.
     */
    fun useCatalogue(catalogue: Catalogue) {
        if (this.catalogue != null) return
        this.catalogue = catalogue
        val byHand = builtInSongs().mapTo(HashSet()) { it.uid }
        catalogueBoards = catalogue.songs.filter { it.uid !in byHand }.map { ScoreBoardSong(it, mutableListOf()) }
        games = catalogue.games
        showScores()
    }

    /** A hand-made song with the games the catalogue knows it from. */
    private fun Song.withGames(): Song = catalogue?.find(uid)?.let { copy(game = it.game, games = it.games) } ?: this

    /** What was downloaded from the server (other players only). Empty until signed in and synced. */
    private var remotePlays: List<RemotePlay> = emptyList()

    /** Whether anything has been downloaded: then the boards are real players only, however few. */
    private var remoteDownloaded = false

    /** Your scores whose photo is waiting for an admin, newest last. */
    val pendingScores: MutableState<List<SavedScore>> = mutableStateOf(emptyList())

    /** True after a withdraw that couldn't be done (offline, say), until the next try. */
    var withdrawFailed by mutableStateOf(false)
        private set

    private var proofFiles: ProofFiles? = null
    private var withdrawer: ProofWithdrawer? = null

    /** Where proof photos are kept until sent, and how a pending one is taken back. Only the first call counts. */
    fun useProofs(files: ProofFiles, withdrawer: ProofWithdrawer) {
        if (proofFiles != null) return
        proofFiles = files
        this.withdrawer = withdrawer
    }

    /** Takes back the photo of a pending score; it stays, unverified. */
    fun withdrawProof(score: SavedScore, scope: CoroutineScope = viewModelScope) {
        val withdrawer = withdrawer ?: return
        scope.launch { withdrawFailed = !withdrawer.withdraw(score) }
    }

    /** Whether other players' unverified scores are ranked. Off by default: verified only. Yours always show. */
    var includeUnverified by mutableStateOf(false)
        private set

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

    /**
     * Shows what [board] emits (other players' downloaded plays) in place of the placeholders, as soon as
     * anything has been downloaded. Only the first call counts.
     */
    fun useRemoteBoard(board: Flow<RemoteBoard>, scope: CoroutineScope = viewModelScope) {
        if (remoteAttached) return
        remoteAttached = true
        scope.launch {
            board.collect {
                remotePlays = it.plays
                remoteDownloaded = it.downloaded
                showScores()
            }
        }
    }

    private var remoteAttached = false

    fun showUnverified(include: Boolean) {
        includeUnverified = include
        showScores()
    }

    /**
     * Follows [auth]'s account, and keeps the profile on the server while signed in. Only the first
     * call counts. [scope] is only a parameter so JVM tests can run it without a main thread.
     */
    fun useAuth(auth: AuthRepository, profileSync: ProfileSync, scope: CoroutineScope = viewModelScope) {
        if (this.auth != null) return
        this.auth = auth
        this.profileSync = profileSync
        authScope = scope
        scope.launch {
            auth.account.collect { account ->
                accountState.value = account
                // Your scores are pictured as you, whose id just changed.
                showScores()
                // Also catches up on a profile change that couldn't be sent last time.
                if (account.syncs) pushProfile(delayMs = 0)
                checkAdmin(account)
            }
        }
    }

    private fun checkAdmin(account: Account) {
        val check = adminCheck
        val scope = authScope
        if (!account.syncs || check == null || scope == null) {
            isAdmin = false
            return
        }
        scope.launch { isAdmin = runCatching { check() }.getOrDefault(false) }
    }

    /** Signs in with the ID token [pick] gets from Google. A cancelled picker isn't an error. */
    fun signIn(pick: suspend () -> GoogleIdToken) {
        val auth = auth ?: return
        val scope = authScope ?: return
        signInStatus = SignInStatus.Working
        scope.launch {
            signInStatus = try {
                val token = pick()
                auth.signInWithGoogle(token.idToken, token.nonce)
                SignInStatus.Idle
            } catch (e: SignInCancelledException) {
                SignInStatus.Idle
            } catch (e: NoGoogleAccountException) {
                SignInStatus.NoGoogleAccount
            } catch (e: Exception) {
                SignInStatus.Failed(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    fun signOut() {
        val auth = auth ?: return
        profilePush?.cancel()
        authScope?.launch { auth.signOut() }
    }

    /**
     * Sends the profile to the server, [delayMs] after the last change so typing a name doesn't send
     * every letter. A failure is retried on the next change or the next launch.
     */
    private fun pushProfile(delayMs: Long = PROFILE_PUSH_DELAY_MS) {
        val sync = profileSync ?: return
        val scope = authScope ?: return
        profilePush?.cancel()
        profilePush = scope.launch {
            if (delayMs > 0) delay(delayMs)
            runCatching { sync.push(profileState.value) }
        }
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
        // The games you own stay on this device, so changing them is nothing to tell the server.
        val publicChange = profile.copy(ownedGames = emptySet()) != profileState.value.copy(ownedGames = emptySet())
        applyProfile(profile)
        profileStore?.save(profile)
        if (account.syncs && publicChange) pushProfile()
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
        pendingScores.value = yourScores.items.filter { it.verification == Verification.PENDING }
        val yours = yourScores.items.groupBy { it.songUid }
        val added = addedSongs.items.map { ScoreBoardSong(it, mutableListOf()) }
        // Downloaded plays cover the catalogue's songs too; the placeholder plays only exist for the hand-made ones.
        val base = if (remoteDownloaded) downloadedBoard() else othersBoard + catalogueBoards
        val others = base.map { it.copy(song = it.song.withGames()) }
        scoreBoard.value = (others + added).sortedBy { it.song.genre }.map { board ->
            val shown = board.scoreBoardEntries.filter { includeUnverified || it.verification == Verification.VERIFIED }
            val plays = yours[board.song.uid].orEmpty()
            board.copy(scoreBoardEntries = (shown + plays.map { it.toEntry(you) }).toMutableList())
        }
        val ownedOnly = if (onlyMyGames) scoreBoard.value.inGames(profileState.value.ownedGames) else scoreBoard.value
        filteredScoreBoard.value = ownedOnly.matching(searchQuery)
    }

    private companion object {
        const val DEFAULT_NAME = "You"
        /** Added songs' ids start with this, so they can never clash with a built-in one. */
        const val ADDED_PREFIX = "added-"
        const val PROFILE_PUSH_DELAY_MS = 1500L
    }

    /** Adds [score] for [localUser] to the song with [songUid]. Shows straight away, and saves if there's a store. */
    fun submitScore(songUid: String, score: Score, peripheral: PeripheralType, proof: ProofPhoto? = null) {
        val id = UUID.randomUUID().toString()
        // A photo is only kept if the player is signed in (it can't be sent otherwise) and there's somewhere to keep it.
        val proofPath = proof?.takeIf { account.syncs }?.let { photo -> proofFiles?.save(id, photo.bytes) }
        val verification = if (proofPath != null) Verification.PENDING else Verification.UNVERIFIED
        yourScores.add(SavedScore(id, songUid, score, peripheral, System.currentTimeMillis(), verification, proofPath))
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

    /** The built-in songs with the downloaded plays on them. */
    private fun downloadedBoard(): List<ScoreBoardSong> {
        val bySong = remotePlays.groupBy { it.songUid }
        // Hand-made songs, with the catalogue's after them: their plays are in the same downloaded list.
        return (builtInSongs() + catalogueBoards.map { it.song }).map { song ->
            ScoreBoardSong(song, bySong[song.uid].orEmpty().map { it.entry }.toMutableList())
        }
    }

    fun generateTestScoreBoard(): List<ScoreBoardSong> {
        val testScores = TestScores()
        return builtInSongs()
            .map { ScoreBoardSong(it, testScores.playsFor(it).toMutableList()) }
            .sortedBy { it.song.genre }
    }

    private fun builtInSongs(): List<Song> =
        // Saved scores point at these ids, so never change one.
        listOf(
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
            Song("yuzurenai-negai", "Yuzurenai Negai", "ゆずれない願い", Difficulty(3, 5, 6, 7, 8), "Naomi Tamura", "Magic Knight Rayearth", Genre.ANIME),
            // Read off Drum 'n' Fun (Switch) screens. New songs go at the END: the placeholder plays come from one
            // seeded random sequence, so adding in the middle would change every score after it. Stars are
            // Easy/Normal/Hard/Extreme; Drum 'n' Fun has no Extreme+. Artists the game doesn't show are "Unknown".
            Song("kishiryu-sentai-ryuusouja", "Kishiryu Sentai Ryuusouja", "騎士竜戦隊リュウソウジャー", Difficulty(1, 2, 3, 7, null), "Unknown", "", Genre.ANIME),
            Song("merry-go-round-of-life", "Merry-Go-Round of Life", "人生のメリーゴーランド", Difficulty(4, 4, 4, 7, null), "Joe Hisaishi", "Howl's Moving Castle", Genre.ANIME),
            Song("a-little-serenade", "A Little Serenade", "アイネクライネナハトムジーク", Difficulty(4, 4, 6, 7, null), "Wolfgang Amadeus Mozart", "", Genre.CLASSICAL),
            Song("mojipittan-medley", "MOJIPITTAN Medley", "もじぴったんメドレー", Difficulty(4, 4, 3, 7, null), "Unknown", "Kotoba no Puzzle MOJIPITTAN", Genre.GAME_MUSIC)
        )
}