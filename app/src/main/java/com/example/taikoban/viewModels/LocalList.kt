package com.example.taikoban.viewModels

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/**
 * Things the player made on this device: whatever a store last said it holds, plus anything added
 * that isn't saved yet. With no store attached, added things just stay here (JVM tests).
 * [onChange] runs whenever [items] changes.
 */
internal class LocalList<T>(private val idOf: (T) -> String, private val onChange: () -> Unit) {
    private var stored: List<T> = emptyList()
    private val notYetStored = mutableListOf<T>()
    private var save: (suspend (T) -> Unit)? = null
    private var scope: CoroutineScope? = null

    val items: List<T>
        get() {
            val storedIds = stored.mapTo(HashSet(), idOf)
            return stored + notYetStored.filter { idOf(it) !in storedIds }
        }

    /** Shows what [saved] emits and saves new items with [save]. Only the first call counts. */
    fun attach(saved: Flow<List<T>>, save: suspend (T) -> Unit, scope: CoroutineScope) {
        if (this.save != null) return
        this.save = save
        this.scope = scope
        scope.launch {
            saved.collect { list ->
                stored = list
                // Only once the store shows an item is it safe to stop holding it here: the store's
                // new list can arrive after the save itself returns, and dropping it sooner would
                // make it vanish in between.
                val storedIds = list.mapTo(HashSet(), idOf)
                notYetStored.removeAll { idOf(it) in storedIds }
                onChange()
            }
        }
        notYetStored.toList().forEach(::persist)
    }

    /** Shows [item] straight away, and saves it if a store is attached. */
    fun add(item: T) {
        notYetStored += item
        onChange()
        persist(item)
    }

    private fun persist(item: T) {
        val save = save ?: return
        scope?.launch { save(item) }
    }
}
