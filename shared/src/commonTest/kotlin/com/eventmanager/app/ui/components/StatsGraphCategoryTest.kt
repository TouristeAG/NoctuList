package com.eventmanager.app.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals

class StatsGraphCategoryTest {
    @Test
    fun posCategoriesAreTheFourPosOnes() {
        assertEquals(
            setOf(
                StatsGraphCategory.POS_SALES,
                StatsGraphCategory.POS_CREDITS,
                StatsGraphCategory.POS_MIX,
                StatsGraphCategory.POS_CUSTOMERS,
            ),
            StatsGraphCategory.entries.filter { it.isPos }.toSet(),
        )
    }
}
