package com.example.taikoban.viewModels

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.taikoban.data.AdminQueue
import com.example.taikoban.data.AdminRepository
import com.example.taikoban.data.ReviewKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.IOException

sealed class AdminState {
    object Loading : AdminState()
    data class Failed(val message: String) : AdminState()
    data class Ready(val queue: AdminQueue) : AdminState()
}

/** The admin review screen: what's waiting, and approving or declining it. Scoped to that screen's nav entry. */
class AdminViewModel : ViewModel() {
    var state by mutableStateOf<AdminState>(AdminState.Loading)
        private set

    /** Why the last review didn't go through, until the next one. */
    var problem by mutableStateOf<String?>(null)
        private set

    /** Ids being reviewed right now, so a double tap can't send two. */
    var busy by mutableStateOf(emptySet<String>())
        private set

    private var repository: AdminRepository? = null
    private var scope: CoroutineScope? = null

    /** Only the first call counts. [scope] is only a parameter so JVM tests can run without a main thread. */
    fun use(repository: AdminRepository, scope: CoroutineScope = viewModelScope) {
        if (this.repository != null) return
        this.repository = repository
        this.scope = scope
        refresh()
    }

    fun refresh() {
        val repository = repository ?: return
        state = AdminState.Loading
        problem = null
        scope?.launch {
            state = try {
                AdminState.Ready(repository.queue())
            } catch (e: IOException) {
                AdminState.Failed(e.message ?: "Couldn't load")
            }
        }
    }

    fun review(kind: ReviewKind, id: String, approve: Boolean) {
        val repository = repository ?: return
        if (id in busy) return
        busy = busy + id
        problem = null
        scope?.launch {
            try {
                repository.review(kind, id, approve)
                val ready = state as? AdminState.Ready
                if (ready != null) {
                    val queue = ready.queue
                    state = AdminState.Ready(
                        when (kind) {
                            ReviewKind.SCORE -> queue.copy(scores = queue.scores.filterNot { it.id == id })
                            ReviewKind.SONG -> queue.copy(songs = queue.songs.filterNot { it.id == id })
                        }
                    )
                }
            } catch (e: IOException) {
                problem = e.message ?: "Couldn't review"
            } finally {
                busy = busy - id
            }
        }
    }

    suspend fun photo(path: String): ByteArray? = try {
        repository?.photo(path)
    } catch (e: IOException) {
        null
    }
}
