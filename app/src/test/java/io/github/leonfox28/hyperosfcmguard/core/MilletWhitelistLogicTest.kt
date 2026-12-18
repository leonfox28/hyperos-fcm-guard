package io.github.leonfox28.hyperosfcmguard.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MilletWhitelistLogicTest {

    @Test
    fun parsePackages_trimsAndDeduplicates() {
        val parsed =
            MilletWhitelistLogic.parsePackages(
                " com.appshub.bettbox, com.facebook.aura , , com.appshub.bettbox "
            )
        assertEquals(listOf("com.appshub.bettbox", "com.facebook.aura"), parsed)
    }

    @Test
    fun mergeRequiredPackages_preservesExistingAndAppendsGms() {
        val raw = "com.appshub.bettbox, com.facebook.aura, org.telegram.messenger"
        val outcome =
            MilletWhitelistLogic.mergeRequiredPackages(
                raw = raw,
                requiredPackages = setOf("com.google.android.gms", "com.facebook.aura"),
            )
        assertTrue(outcome.changed)
        assertEquals(listOf("com.google.android.gms"), outcome.added)
        assertEquals(
            "com.appshub.bettbox, com.facebook.aura, org.telegram.messenger, com.google.android.gms",
            outcome.formatted,
        )
    }

    @Test
    fun mergeRequiredPackages_noOpWhenAlreadyPresent() {
        val raw = "com.appshub.bettbox, com.google.android.gms"
        val outcome =
            MilletWhitelistLogic.mergeRequiredPackages(
                raw = raw,
                requiredPackages = setOf("com.google.android.gms"),
            )
        assertFalse(outcome.changed)
        assertTrue(outcome.added.isEmpty())
    }

    @Test
    fun removePackage_keepsOthersIntact() {
        val updated =
            MilletWhitelistLogic.removePackage(
                "com.appshub.bettbox, com.facebook.aura, com.google.android.gms",
                "com.facebook.aura",
            )
        assertEquals("com.appshub.bettbox, com.google.android.gms", updated)
    }
}
