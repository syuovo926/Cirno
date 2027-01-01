package io.github.adkimsm.cirno.ui.page

import io.github.adkimsm.cirno.configs.settings.OfflineSleepWhitelist
import org.junit.Assert.*
import org.junit.Test

class OfflineSleepUiPreferencesTest {
    @Test
    fun legacySeparatorsAndAllProfileGrantsStillWork() {
        val list = OfflineSleepWhitelist.parse(" com.example.first, com.example.second;\ncom.example.third ")
        assertTrue(list.contains("com.example.first", 0))
        assertTrue(list.contains("com.example.first", 999))
        assertTrue(list.contains("com.example.second", 10))
        assertTrue(list.contains("com.example.third", 0))
        assertFalse(list.contains("com.example.unknown", 0))
    }
    @Test
    fun newGrantsOnlyApplyToTheirExactProfile() {
        val base = "com.example.app.extra"
        val value = OfflineSleepWhitelist.setExempt(base, "com.example.app", 10, true)
        val list = OfflineSleepWhitelist.parse(value)
        assertTrue(list.contains("com.example.app", 10))
        assertFalse(list.contains("com.example.app", 0))
        assertFalse(list.contains("com.example.app", 11))
        assertTrue(list.contains("com.example.app.extra", 0))
        assertEquals(base, OfflineSleepWhitelist.setExempt(value, "com.example.app", 10, false))
    }
    @Test
    fun scopedOptOutDoesNotRewriteTheRemainingLegacyGrant() {
        val base = "com.example.app;com.example.app.extra"
        assertEquals(base, OfflineSleepWhitelist.setExempt(base, "com.example.app", 10, true))
        val value = OfflineSleepWhitelist.setExempt(base, "com.example.app", 10, false)
        val list = OfflineSleepWhitelist.parse(value)
        assertTrue(list.contains("com.example.app", 0))
        assertFalse(list.contains("com.example.app", 10))
        assertTrue(list.contains("com.example.app", 999))
        assertTrue(list.contains("com.example.app.extra", 10))
        assertTrue(OfflineSleepWhitelist.parse(
            OfflineSleepWhitelist.setExempt(value, "com.example.app", 10, true)
        ).contains("com.example.app", 10))
    }
}
