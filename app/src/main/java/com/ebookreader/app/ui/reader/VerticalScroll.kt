package com.ebookreader.app.ui.reader

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember

internal fun verticalReadingPage(
    firstIndex: Int,
    firstOffset: Int,
    firstSize: Int,
    canScrollForward: Boolean,
    totalItems: Int
): Int = when {
    totalItems <= 0 -> firstIndex
    !canScrollForward -> totalItems - 1
    firstSize > 0 && firstOffset > firstSize / 2 -> (firstIndex + 1).coerceAtMost(totalItems - 1)
    else -> firstIndex
}

@Composable
internal fun rememberVerticalReadingPage(listState: LazyListState): State<Int> = remember(listState) {
    derivedStateOf {
        val info = listState.layoutInfo
        verticalReadingPage(
            firstIndex = listState.firstVisibleItemIndex,
            firstOffset = listState.firstVisibleItemScrollOffset,
            firstSize = info.visibleItemsInfo.firstOrNull()?.size ?: 0,
            canScrollForward = listState.canScrollForward,
            totalItems = info.totalItemsCount
        )
    }
}
