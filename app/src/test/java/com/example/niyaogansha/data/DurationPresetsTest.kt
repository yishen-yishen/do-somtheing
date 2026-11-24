package com.example.niyaogansha.data

import org.junit.Assert.*
import org.junit.Test

class DurationPresetsTest {
    @Test fun newAndExistingInstallsUseSameDefaults() {
        assertEquals(listOf(5, 10, 30, 60), DurationPresets.decode(null))
    }
    @Test fun initialDurationUsesFirstItemNotLegacyDefaultOrSmallestItem() {
        assertEquals(5, DurationPresets.initialMinutes(DurationPresets.defaults))
        assertEquals(90, DurationPresets.initialMinutes(listOf(90, 5, 60)))
        assertEquals(120, DurationPresets.initialMinutes(listOf(120, 30)))
    }
    @Test fun invalidInitialDurationListUsesSafeDefaults() {
        assertEquals(5, DurationPresets.initialMinutes(emptyList()))
        assertEquals(5, DurationPresets.initialMinutes(listOf(0, 10)))
    }
    @Test fun countAndMinuteBoundsAreEnforcedAtStorageBoundary() {
        assertTrue(DurationPresets.isValid(listOf(1, 180)))
        assertTrue(DurationPresets.isValid(listOf(1, 5, 10, 30, 60, 180)))
        listOf(emptyList(), listOf(5), List(7) { 10 }, listOf(0, 5), listOf(5, 181)).forEach {
            assertFalse(DurationPresets.isValid(it))
            assertThrows(IllegalArgumentException::class.java) { DurationPresets.encode(it) }
        }
    }
    @Test fun storageRoundTripKeepsUserOrderAndCount() {
        val custom = listOf(90, 1, 120, 15, 60, 180)
        assertEquals(custom, DurationPresets.decode(DurationPresets.encode(custom)))
    }
    @Test fun invalidStoredListFallsBackAsAWholeRatherThanDroppingItems() {
        listOf("", "5", "5,abc,30", "5,", "0,30", "5,181", "1,2,3,4,5,6,7").forEach {
            assertEquals(DurationPresets.defaults, DurationPresets.decode(it))
        }
    }
    @Test fun labelsKeepSubHourPrecisionAndWholeHourUnits() {
        assertEquals(listOf("5min", "10min", "30min", "1h"), DurationPresets.defaults.map(DurationPresets::label))
        assertEquals("90min", DurationPresets.label(90))
        assertEquals("2h", DurationPresets.label(120))
        assertEquals("3h", DurationPresets.label(180))
    }
    @Test fun incompleteOrInvalidEditorInputCannotBeSaved() {
        assertNull(DurationPresets.parseDraft(listOf("5", "")))
        assertNull(DurationPresets.parseDraft(listOf("5", "1.5")))
        assertNull(DurationPresets.parseDraft(listOf("5", "181")))
        assertEquals(listOf(5, 60), DurationPresets.parseDraft(listOf(" 5 ", "60")))
    }
}
