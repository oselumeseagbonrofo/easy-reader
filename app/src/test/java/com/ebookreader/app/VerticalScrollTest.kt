package com.ebookreader.app

import com.ebookreader.app.ui.reader.verticalReadingPage
import org.junit.Assert.assertEquals
import org.junit.Test

class VerticalScrollTest {

    @Test
    fun unmeasuredListReturnsFirstIndex() {
        assertEquals(
            3,
            verticalReadingPage(
                firstIndex = 3,
                firstOffset = 0,
                firstSize = 0,
                canScrollForward = false,
                totalItems = 0
            )
        )
    }

    @Test
    fun reachedEndReturnsLastPage() {
        assertEquals(
            9,
            verticalReadingPage(
                firstIndex = 7,
                firstOffset = 100,
                firstSize = 1000,
                canScrollForward = false,
                totalItems = 10
            )
        )
    }

    @Test
    fun offsetPastHalfReturnsNextPage() {
        assertEquals(
            5,
            verticalReadingPage(
                firstIndex = 4,
                firstOffset = 501,
                firstSize = 1000,
                canScrollForward = true,
                totalItems = 10
            )
        )
    }

    @Test
    fun offsetBeforeOrAtHalfReturnsCurrentPage() {
        assertEquals(
            4,
            verticalReadingPage(
                firstIndex = 4,
                firstOffset = 500,
                firstSize = 1000,
                canScrollForward = true,
                totalItems = 10
            )
        )
    }
}
