package com.chatnova.app.util

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchHistoryTest {

    /** In-memory store, so no Android SharedPreferences is needed. */
    private class MemoryStore(var data: List<String> = emptyList()) : HistoryStore {
        override fun read(): List<String> = data
        override fun write(items: List<String>) {
            data = items.toList()
        }
    }

    @Test
    fun newestTermComesFirst() {
        val history = SearchHistory(MemoryStore())
        history.add("alpha")
        history.add("beta")
        assertEquals(listOf("beta", "alpha"), history.all())
    }

    @Test
    fun duplicatesAreRemovedCaseInsensitively() {
        val store = MemoryStore()
        val history = SearchHistory(store)
        history.add("Foo")
        history.add("bar")
        history.add("foo")
        assertEquals(listOf("foo", "bar"), history.all())
        assertEquals(listOf("foo", "bar"), store.data)
    }

    @Test
    fun blankTermsAreIgnored() {
        val history = SearchHistory(MemoryStore())
        history.add("   ")
        history.add("")
        assertEquals(emptyList<String>(), history.all())
    }

    @Test
    fun termsAreTrimmed() {
        val history = SearchHistory(MemoryStore())
        history.add("  neha  ")
        assertEquals(listOf("neha"), history.all())
    }

    @Test
    fun keepsOnlyTheMostRecentLimit() {
        val history = SearchHistory(MemoryStore(), limit = 3)
        for (i in 1..5) history.add("term$i")
        assertEquals(listOf("term5", "term4", "term3"), history.all())
    }

    @Test
    fun defaultLimitIsTen() {
        val history = SearchHistory(MemoryStore())
        for (i in 1..12) history.add("t$i")
        assertEquals(10, history.all().size)
        assertEquals("t12", history.all().first())
    }

    @Test
    fun removeIsCaseInsensitiveAndPersists() {
        val store = MemoryStore()
        val history = SearchHistory(store)
        history.add("Alpha")
        history.add("beta")
        history.remove("alpha")
        assertEquals(listOf("beta"), history.all())
        assertEquals(listOf("beta"), store.data)
    }

    @Test
    fun clearEmptiesHistoryAndStore() {
        val store = MemoryStore()
        val history = SearchHistory(store)
        history.add("one")
        history.clear()
        assertEquals(emptyList<String>(), history.all())
        assertEquals(emptyList<String>(), store.data)
    }

    @Test
    fun loadsExistingItemsFromStore() {
        val history = SearchHistory(MemoryStore(listOf("x", "y")))
        assertEquals(listOf("x", "y"), history.all())
    }
}
