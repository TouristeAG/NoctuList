package com.eventmanager.app.data.models

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SalesCategoryTest {
    @Test
    fun vestiaireRoundTrips() {
        val parsed = SalesCategory.parseList("BAR,VESTIAIRE")
        assertEquals(setOf(SalesCategory.BAR, SalesCategory.VESTIAIRE), parsed)
        assertTrue(SalesCategory.formatList(parsed).contains("VESTIAIRE"))
    }

    @Test
    fun unknownNameIsDropped() {
        assertEquals(setOf(SalesCategory.BAR), SalesCategory.parseList("BAR,NOPE"))
    }
}
