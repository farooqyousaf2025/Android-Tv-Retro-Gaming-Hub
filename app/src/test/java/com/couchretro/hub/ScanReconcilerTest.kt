package com.couchretro.hub

import com.couchretro.hub.data.scanner.ScanReconciler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanReconcilerTest {
    @Test
    fun `complete scan reports and removes missing games`() {
        val plan = ScanReconciler.plan(
            previousUris = listOf("a", "b", "c"),
            scannedUris = listOf("a", "c", "d"),
            partial = false,
        )

        assertEquals(listOf("b"), plan.missingUris)
        assertTrue(plan.deleteMissing)
    }

    @Test
    fun `partial scan keeps missing games in the library`() {
        val plan = ScanReconciler.plan(
            previousUris = listOf("a", "b"),
            scannedUris = listOf("a"),
            partial = true,
        )

        assertEquals(listOf("b"), plan.missingUris)
        assertFalse(plan.deleteMissing)
    }

    @Test
    fun `complete empty scan clears the folder`() {
        val plan = ScanReconciler.plan(
            previousUris = listOf("a", "b"),
            scannedUris = emptyList(),
            partial = false,
        )

        assertEquals(listOf("a", "b"), plan.missingUris)
        assertTrue(plan.deleteMissing)
    }

    @Test
    fun `new files are not reported as missing`() {
        val plan = ScanReconciler.plan(
            previousUris = emptyList(),
            scannedUris = listOf("a", "b"),
            partial = false,
        )

        assertTrue(plan.missingUris.isEmpty())
    }
}
