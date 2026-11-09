package com.example.dajho

import org.junit.Assert.*
import org.junit.Test

class ShelfTest {
    private val id = "00000000-0000-0000-0000-000000000001"
    @Test fun rejectsEmptyShelfAndDuplicateAssignments() {
        assertTrue(runCatching { Shelf(id, "", listOf(1)) }.isFailure)
        assertTrue(runCatching { Shelf(id, "A", emptyList()) }.isFailure)
        assertTrue(runCatching { Shelf(id, "A", listOf(1, 1)) }.isFailure)
        assertTrue(runCatching { Shelf(id, "A", listOf(-1)) }.isFailure)
    }
    @Test fun preservesMarkerIdentityWhenAssignmentsChange() {
        val shelf = Shelf(id, "A", listOf(1))
        assertEquals(id, shelf.copy(variantIds = listOf(2)).id)
    }
}
