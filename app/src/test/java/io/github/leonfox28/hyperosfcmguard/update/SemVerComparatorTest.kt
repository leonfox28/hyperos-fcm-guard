package io.github.leonfox28.hyperosfcmguard.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SemVerComparatorTest {

    @Test
    fun isNewer_handlesStandardSemVerAndPrefix() {
        assertTrue(SemVerComparator.isNewer("v1.0.1", "1.0.0"))
        assertTrue(SemVerComparator.isNewer("v1.2.0", "1.1.9"))
        assertTrue(SemVerComparator.isNewer("2.0.0", "1.9.9"))
        assertFalse(SemVerComparator.isNewer("v1.0.0", "1.0.0"))
        assertFalse(SemVerComparator.isNewer("v0.9.9", "1.0.0"))
    }

    @Test
    fun isNewer_treatsStableReleaseAsNewerThanDebugOrPrerelease() {
        assertTrue(SemVerComparator.isNewer("v1.0.0", "1.0.0-debug"))
        assertFalse(SemVerComparator.isNewer("v1.0.0-rc1", "1.0.0"))
    }
}
