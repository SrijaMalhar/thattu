package com.srijamalhar.thattu.i18n

import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.core.dataset.DatasetProgress
import com.srijamalhar.thattu.feature.datacollection.nextStep
import com.srijamalhar.thattu.ui.UiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The translated "what to record next" hint follows the same rule as the English one in core. */
class NextStepTest {

    @Test
    fun floorTypesFirst() {
        assertEquals(UiText.plural(R.plurals.taps_next_floor_types, 2), nextStep(DatasetProgress(25, 25, setOf("vitrified"))))
    }

    @Test
    fun thenWhicheverLabelIsBehind() {
        val floors = setOf("vitrified", "ceramic", "granite")
        assertEquals(UiText.plural(R.plurals.taps_next_solid, 15), nextStep(DatasetProgress(5, 9, floors)))
        assertEquals(UiText.plural(R.plurals.taps_next_hollow, 11), nextStep(DatasetProgress(20, 9, floors)))
    }

    @Test
    fun nothingOnceReady() {
        assertNull(nextStep(DatasetProgress(20, 20, setOf("a", "b", "c"))))
    }

    @Test
    fun matchesCoreForEveryCase() {
        for (solid in listOf(0, 10, 20)) for (hollow in listOf(0, 10, 20)) for (floors in 0..3) {
            val p = DatasetProgress(solid, hollow, (1..floors).map { "f$it" }.toSet())
            assertEquals("solid=$solid hollow=$hollow floors=$floors", p.next == null, nextStep(p) == null)
        }
    }
}
