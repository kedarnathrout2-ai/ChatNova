package com.chatnova.app.util

/** Storage for search terms. The real one is SharedPreferences-backed; tests use an in-memory one. */
interface HistoryStore {
    fun read(): List<String>
    fun write(items: List<String>)
}

/**
 * Most-recent-first list of search terms.
 * Case-insensitive de-duplication, capped at [limit] entries, blank terms ignored.
 */
class SearchHistory(private val store: HistoryStore, private val limit: Int = 10) {

    private val items: MutableList<String> = store.read().take(limit).toMutableList()

    fun all(): List<String> = items.toList()

    fun add(term: String) {
        val cleaned = term.trim()
        if (cleaned.isEmpty()) return
        items.removeAll { it.equals(cleaned, ignoreCase = true) }
        items.add(0, cleaned)
        while (items.size > limit) items.removeAt(items.lastIndex)
        store.write(items.toList())
    }

    fun remove(term: String) {
        if (items.removeAll { it.equals(term, ignoreCase = true) }) {
            store.write(items.toList())
        }
    }

    fun clear() {
        items.clear()
        store.write(emptyList())
    }
}
