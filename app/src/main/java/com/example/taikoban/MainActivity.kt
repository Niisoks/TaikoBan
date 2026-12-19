package com.example.taikoban

import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.taikoban.data.SyncEvent
import com.example.taikoban.data.SyncOutcome
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.data.AccountDeletion
import com.example.taikoban.data.AdminRepository
import com.example.taikoban.data.Catalogue
import com.example.taikoban.data.DataSpace
import com.example.taikoban.data.DataExport
import com.example.taikoban.data.RoomAccountStore
import com.example.taikoban.data.RoomModerationStore
import com.example.taikoban.data.ScoreModeration
import com.example.taikoban.data.Backend
import com.example.taikoban.data.LocalDatabase
import com.example.taikoban.data.PreferencesProfileStore
import com.example.taikoban.data.ProofFiles
import com.example.taikoban.data.ProofRepository
import com.example.taikoban.data.RoomRemoteStore
import com.example.taikoban.data.RoomSyncStore
import com.example.taikoban.data.SyncRepository
import com.example.taikoban.data.RoomScoreStore
import com.example.taikoban.data.RoomSongStore
import com.example.taikoban.data.SyncScheduler
import com.example.taikoban.screens.ADDED_SONG_UID
import com.example.taikoban.screens.AddSongScreen
import com.example.taikoban.screens.AdminScreen
import com.example.taikoban.screens.CustomiseAvatarScreen
import com.example.taikoban.screens.ProfileScreen
import com.example.taikoban.screens.SongListScreen
import com.example.taikoban.screens.SongScoreboardScreen
import com.example.taikoban.screens.SubmitScoreScreen
import com.example.taikoban.ui.NavLocation
import com.example.taikoban.ui.common.NoticeDialog
import com.example.taikoban.viewModels.LocalScoreBoardViewModel
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.opencv.android.OpenCVLoader

class MainActivity : ComponentActivity() {
    private val scoreBoardViewModel: LocalScoreBoardViewModel by viewModels()

    /** What the toast says about a sync that just finished. */
    private fun syncMessage(event: SyncEvent): String = when {
        event.outcome == SyncOutcome.RETRY -> getString(R.string.syncFailed)
        event.sent + event.updated == 0 -> getString(R.string.syncUpToDate)
        else -> getString(R.string.syncDone, event.sent, event.updated)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Before the first frame, so there's no flash of the default profile.
        scoreBoardViewModel.useProfileStore(PreferencesProfileStore(this))
        val database = LocalDatabase.get(this)
        // A new score or song is sent as soon as there's a connection.
        val requestSync = { SyncScheduler.request(this) }
        scoreBoardViewModel.useScoreStore(RoomScoreStore(database.scores(), onSaved = requestSync))
        scoreBoardViewModel.useSongStore(RoomSongStore(database.songs(), onSaved = requestSync))
        scoreBoardViewModel.useRemoteBoard(RoomRemoteStore(database.remote()).board())
        val backend = Backend.get(this)
        val proofFiles = ProofFiles(this)
        val syncRepository = SyncRepository(backend.api, backend.auth, RoomSyncStore(database, proofFiles), backend.syncStatus)
        scoreBoardViewModel.useProofs(proofFiles, ProofRepository(database.scores(), proofFiles, syncRepository, onChanged = requestSync))
        // The sync button syncs right now (and says how it went); if it can't reach the server it's queued for when it can.
        scoreBoardViewModel.useSync(backend.syncStatus, run = { syncRepository.sync(manual = true) }, retryLater = requestSync)
        val admin = AdminRepository(backend.api, backend.auth, onChanged = requestSync)
        scoreBoardViewModel.useAdminCheck(admin::isAdmin)
        scoreBoardViewModel.usePrivacy(
            AccountDeletion(backend.api, backend.auth, RoomAccountStore(database)),
            DataExport(backend.api, backend.auth),
        )
        scoreBoardViewModel.useModeration(ScoreModeration(admin, RoomModerationStore(database)))
        scoreBoardViewModel.useAuth(backend.auth, backend.profiles)
        // Signing in, and every launch while signed in, catches up on what's waiting and refreshes the boards.
        lifecycleScope.launch {
            backend.auth.account.collect { if (it.syncs) requestSync() }
        }
        SyncScheduler.keepFresh(this)
        // The big song list loads in the background (it's about 2,800 songs). Device tests run without it, so their
        // song list stays the small fixed one.
        if (DataSpace.suffix != "-test") {
            lifecycleScope.launch {
                val catalogue = withContext(Dispatchers.Default) { runCatching { Catalogue.load(assets) }.getOrNull() }
                catalogue?.let(scoreBoardViewModel::useCatalogue)
            }
        }
        // Tells the player how each sync went, while the app is on screen (not from the background job).
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                backend.syncStatus.events.collect { event ->
                    if (event.shown) Toast.makeText(this@MainActivity, syncMessage(event), Toast.LENGTH_SHORT).show()
                }
            }
        }
        setContent {
            val navController = rememberNavController()
            // Scoped to the activity, so rotating doesn't throw away submitted scores.
            val viewModel = scoreBoardViewModel
//            TaikoBanTheme {
                // A surface container using the 'background' color from the theme
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    NavHost(navController = navController, startDestination = NavLocation.SONG_LIST.route){
                        composable(NavLocation.SONG_LIST.route){ SongListScreen(navController, viewModel) }
                        composable(NavLocation.PROFILE.route){ ProfileScreen(navController, viewModel) }
                        composable(NavLocation.CUSTOMISE.route){ CustomiseAvatarScreen(navController, viewModel) }
                        composable(NavLocation.ADMIN.route){ AdminScreen(navController, viewModel, admin) }
                        composable(
                            NavLocation.SCOREBOARD.route,
                            arguments = listOf(
                                navArgument(NavLocation.SONG_UID) { type = NavType.StringType },
                                optionalArgument(NavLocation.DIFFICULTY),
                            )
                        ){ entry ->
                            SongScoreboardScreen(
                                navController,
                                viewModel,
                                songUid = entry.arguments?.getString(NavLocation.SONG_UID).orEmpty(),
                                initialDifficulty = entry.difficulty(),
                            )
                        }
                        composable(
                            NavLocation.SUBMIT_SCORE.route,
                            arguments = listOf(
                                optionalArgument(NavLocation.SONG_UID),
                                optionalArgument(NavLocation.DIFFICULTY),
                            )
                        ){ entry ->
                            SubmitScoreScreen(
                                navController,
                                viewModel,
                                initialSongUid = entry.arguments?.getString(NavLocation.SONG_UID),
                                initialDifficulty = entry.difficulty(),
                                savedState = entry.savedStateHandle,
                                onAddSong = { title, photo ->
                                    navController.navigate(NavLocation.addSong(title, photo)) { launchSingleTop = true }
                                },
                            )
                        }
                        composable(
                            NavLocation.ADD_SONG.route,
                            arguments = listOf(
                                optionalArgument(NavLocation.TITLE),
                                optionalArgument(NavLocation.PHOTO),
                            )
                        ){ entry ->
                            // By route, so a double tap can't pop the submit form as well.
                            fun close() = navController.popBackStack(NavLocation.ADD_SONG.route, inclusive = true)
                            AddSongScreen(
                                viewModel,
                                onBack = { close() },
                                onAdded = { song ->
                                    // The submit form picks this up and selects the song.
                                    navController.previousBackStackEntry?.savedStateHandle?.set(ADDED_SONG_UID, song.uid)
                                    close()
                                },
                                initialTitle = entry.arguments?.getString(NavLocation.TITLE),
                                initialPhoto = entry.arguments?.getString(NavLocation.PHOTO)?.let(Uri::parse),
                            )
                        }
                    }
                }
//            }
        }
    }
}

private fun optionalArgument(name: String) = navArgument(name) {
    type = NavType.StringType
    nullable = true
    defaultValue = null
}

private fun NavBackStackEntry.difficulty(): DifficultyLevel? {
    val name = arguments?.getString(NavLocation.DIFFICULTY)
    return DifficultyLevel.values().firstOrNull { it.name == name }
}

@Preview
@Composable
fun OpenCVDialog(){
    val initialized = remember { initializeOpenCV() }
    val openAlertDialog = rememberSaveable{ mutableStateOf(true) }
    Log.d("OpenCVDialog", "$initialized")
    when{
        openAlertDialog.value -> {
            NoticeDialog(
                onConfirmation = { openAlertDialog.value = false },
                dialogTitle = "OpenCV Status",
                dialogText = if(initialized) "OpenCV Initialized" else "OpenCV failed to initialize!",
                icon = R.drawable.donchan,
                confirmButton = "Ok",
                dismissButton = ""
            )
        }
    }
}

fun initializeOpenCV() : Boolean{
    if (!OpenCVLoader.initDebug()) {
        Log.e("OpenCV", "Unable to load OpenCV!")
        return false
    } else {
        Log.d("OpenCV", "OpenCV loaded Successfully!")
        return true
    }
}