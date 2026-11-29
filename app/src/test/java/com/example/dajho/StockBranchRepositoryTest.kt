package com.example.dajho

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StockBranchRepositoryTest {
    private val context = BranchContext(
        predeterminada = 131,
        rol = "propietario",
        sucursales = listOf(
            StockBranch(131, "Matriz antigua", es_matriz = true),
            StockBranch(132, "Matriz", es_matriz = true)
        )
    )

    @Test fun cachedSelectionUsesTheActiveBranchInsteadOfTheDefaultBranch() {
        assertEquals(StockBranch(132, "Matriz", es_matriz = true),
            StockBranchRepository.cachedSelectedBranch(context, 132))
    }

    @Test fun cachedSelectionDoesNotAcceptAnUnknownOrMissingActiveBranch() {
        assertNull(StockBranchRepository.cachedSelectedBranch(context, 999))
        assertNull(StockBranchRepository.cachedSelectedBranch(context, null))
    }
}
