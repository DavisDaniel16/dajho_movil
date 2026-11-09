package com.example.dajho

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ShelfStoreTest {
    @Test fun assignmentsArePersistentAndIsolatedWithoutChangingMarker() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val first = ShelfStore(context, 9000000003L)
        val second = ShelfStore(context, 9000000004L)
        val shelf = Shelf("00000000-0000-0000-0000-000000009876", "Calzado", listOf(1L, 2L))
        try {
            first.save(shelf)
            val reopened = ShelfStore(context, 9000000003L)
            assertEquals(shelf, reopened.all().single { it.id == shelf.id })
            assertFalse(second.all().any { it.id == shelf.id })
            val before = ShelfMarker.bitmap(shelf.id)
            val edited = shelf.copy(name = "Calzado B", variantIds = listOf(3L))
            first.save(edited)
            val after = ShelfMarker.bitmap(first.all().single { it.id == shelf.id }.id)
            try { assertTrue(before.sameAs(after)) } finally { before.recycle(); after.recycle() }
            assertEquals(listOf(3L), reopened.all().single { it.id == shelf.id }.variantIds)
            first.remove(shelf.id)
            assertFalse(reopened.all().any { it.id == shelf.id })
        } finally { first.remove(shelf.id); second.remove(shelf.id) }
    }
}
