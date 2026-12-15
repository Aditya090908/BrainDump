package com.example.braindump.ui.library

import com.example.braindump.Dump
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class LibrarySearchTest {
    @Test fun indexedSearchMatchesOriginalForEveryFilter() {
        val rows = listOf(
            Dump(9, "Draft A+B and [notes]"), Dump(8, "see the Café"),
            Dump(7, "INDIGO"), Dump(6, "İstanbul"), Dump(5, "Kelvin and Kelvin"),
            Dump(4, "kettle"), Dump(3, "東京"), Dump(2, "draft A+B"), Dump(1, "😀")
        )
        val favorites = setOf(1, 2, 5, 6, 7, 8)
        val upcoming = setOf(2, 4, 5, 8, 9)
        val index = LibrarySearchIndex(rows)
        for (filter in LibraryFilter.entries) {
            for (query in listOf("", "  ", " a+B ", "[", "café", "K", "K", "i", "ı", "İ", "😀", "京", "absent")) {
                val expected = rows.filter {
                    it.text.contains(query.trim(), ignoreCase = true) && when (filter) {
                        LibraryFilter.All -> true
                        LibraryFilter.Favorites -> it.id in favorites
                        LibraryFilter.Reminders -> it.id in upcoming
                    }
                }
                assertEquals(expected, rows.matching(query, filter, favorites, upcoming, index))
                assertEquals(expected, rows.matching(query, filter, favorites, upcoming))
            }
        }
    }

    @Test fun changedRowsDoNotUsePreviousKeys() {
        val before = listOf(Dump(2, "tea"), Dump(1, "coffee"))
        val index = LibrarySearchIndex(before)
        val after = listOf(Dump(3, "Tea"), Dump(2, "coffee"), Dump(1, "TEA"))
        assertEquals(listOf(3, 1), after.matching("tea", LibraryFilter.All, emptySet(), emptySet(), index).map { it.id })
    }

    @Test fun clearReturnsOriginalRowsAndKeepsOrdering() {
        val rows = List(5_000) { Dump(5000 - it, "Note $it") }
        assertSame(rows, rows.matching("   ", LibraryFilter.All, emptySet(), emptySet()))
        assertEquals(listOf(1), rows.matching("NOTE 4999", LibraryFilter.All, emptySet(), emptySet(),
            LibrarySearchIndex(rows)).map { it.id })
    }

    @Test fun rowsBeyondKeyBudgetRemainSearchable() {
        val rows = listOf(Dump(2, "a".repeat(1_000_000)), Dump(1, "LABEL"))
        assertEquals(listOf(rows.last()), rows.matching("label", LibraryFilter.All, emptySet(), emptySet(),
            LibrarySearchIndex(rows)))
    }
}
