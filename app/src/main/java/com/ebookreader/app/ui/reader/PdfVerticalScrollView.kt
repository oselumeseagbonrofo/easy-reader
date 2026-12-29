package com.ebookreader.app.ui.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ebookreader.app.data.parser.epub.ChapterTextSelection
import com.ebookreader.app.data.parser.epub.EpubSelectionHelper
import com.ebookreader.app.data.parser.pdf.PdfDocumentController
import com.ebookreader.app.domain.model.Bookmark
import com.ebookreader.app.domain.model.HighlightColor
import com.ebookreader.app.domain.model.ReaderSettings
import com.ebookreader.app.domain.model.SearchMatch
import com.ebookreader.app.domain.model.TextHighlight
import com.ebookreader.app.ui.theme.ReaderPalette
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val MAX_VERTICAL_ZOOM = 3f

@Composable
fun PdfVerticalScrollView(
    controller: PdfDocumentController,
    listState: LazyListState,
    settings: ReaderSettings,
    palette: ReaderPalette,
    bookmarks: List<Bookmark>,
    highlights: List<TextHighlight>,
    searchMatches: List<SearchMatch>,
    activeMatchIndex: Int,
    onApplyHighlight: (chapterIndex: Int, startOffset: Int, endOffset: Int, selectedText: String, color: HighlightColor) -> Unit,
    onClearHighlight: (chapterIndex: Int, startOffset: Int, endOffset: Int) -> Unit,
    onBookmarkSelection: (chapterIndex: Int, startOffset: Int, endOffset: Int, selectedText: String) -> Unit,
    onToggleHud: () -> Unit,
    onSelectionActiveChanged: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var activeSelection by remember { mutableStateOf<ChapterTextSelection?>(null) }
    var selectionNearTop by remember { mutableStateOf(false) }

    LaunchedEffect(activeSelection) {
        onSelectionActiveChanged?.invoke(activeSelection != null)
    }

    val bookmarkedPages = remember(bookmarks) {
        bookmarks.filter { !it.isTextSelection }.map { it.pageIndex }.toSet()
    }
    val invertColors = settings.pdfInvertInDark && palette.isDark
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .clipToBounds()
    ) {
        val widthPx = with(density) { maxWidth.roundToPx() }.coerceAtLeast(360)
        val heightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val bottomPaddingDp = with(density) { (heightPx * (1f - 1f / scale)).toDp() }

        val currentActiveSelection by rememberUpdatedState(activeSelection)
        val currentOnToggleHud by rememberUpdatedState(onToggleHud)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.changes.count { it.pressed } >= 2) {
                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                val centroid = event.calculateCentroid()
                                val oldScale = scale
                                val newScale = (oldScale * zoom).coerceIn(1f, MAX_VERTICAL_ZOOM)
                                val real = newScale / oldScale
                                val halfW = size.width / 2f
                                val maxX = halfW * (newScale - 1f)
                                offsetX = ((centroid.x - halfW) * (1f - real) + offsetX * real + pan.x)
                                    .coerceIn(-maxX, maxX)
                                listState.dispatchRawDelta(
                                    centroid.y / oldScale - centroid.y / newScale - pan.y / newScale
                                )
                                scale = newScale
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Final)
                            if (scale > 1.01f && currentActiveSelection == null && event.changes.count { it.pressed } == 1) {
                                val change = event.changes.first()
                                val dx = change.position.x - change.previousPosition.x
                                val maxX = (size.width / 2f) * (scale - 1f)
                                offsetX = (offsetX + dx).coerceIn(-maxX, maxX)
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
        ) {
            LazyColumn(
                state = listState,
                userScrollEnabled = activeSelection == null,
                contentPadding = PaddingValues(bottom = bottomPaddingDp),
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offsetX
                        transformOrigin = TransformOrigin(0.5f, 0f)
                    }
            ) {
                items(controller.pageCount) { pageIndex ->
                    val pageMatches = remember(searchMatches, pageIndex) {
                        searchMatches.filter { it.pageIndex == pageIndex }
                    }
                    val activeMatch = searchMatches.getOrNull(activeMatchIndex)
                        ?.takeIf { it.pageIndex == pageIndex }
                    val pageHighlights = remember(highlights, pageIndex) {
                        highlights.filter { it.pageIndex == pageIndex || it.chapterIndex == pageIndex }
                    }
                    val pageSelectionBookmarks = remember(bookmarks, pageIndex) {
                        bookmarks.filter {
                            it.isTextSelection && (it.pageIndex == pageIndex || it.epubChapterIndex == pageIndex)
                        }
                    }
                    val selectionOnPage = activeSelection?.takeIf { it.chapterIndex == pageIndex }

                    PdfVerticalPage(
                        controller = controller,
                        pageIndex = pageIndex,
                        widthPx = widthPx,
                        invertColors = invertColors,
                        isBookmarked = pageIndex in bookmarkedPages,
                        pageHighlights = pageHighlights,
                        pageSelectionBookmarks = pageSelectionBookmarks,
                        activeSelection = selectionOnPage,
                        pageMatches = pageMatches,
                        activeMatch = activeMatch,
                        palette = palette,
                        onSelectionChanged = { selection, touchY ->
                            activeSelection = selection
                            if (selection != null && touchY != null) {
                                val itemTop = listState.layoutInfo.visibleItemsInfo
                                    .firstOrNull { it.index == pageIndex }?.offset ?: 0
                                selectionNearTop = (itemTop + touchY) * scale < heightPx * 0.32f
                            }
                        },
                        onTap = {
                            if (currentActiveSelection != null) {
                                activeSelection = null
                            } else {
                                currentOnToggleHud()
                            }
                        }
                    )
                }
            }
        }

        if (scale > 1.05f) {
            Surface(
                onClick = {
                    scale = 1f
                    offsetX = 0f
                    activeSelection = null
                },
                shape = CircleShape,
                color = palette.hudContainer.copy(alpha = 0.95f),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 24.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ZoomOutMap,
                        contentDescription = "Reset Zoom",
                        tint = palette.onHudContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "${((scale * 10).roundToInt() / 10f)}x • Reset",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.onHudContainer
                    )
                }
            }
        }

        val sel = activeSelection
        if (sel != null) {
            val selPageIndex = sel.chapterIndex
            val selLayout = controller.getCachedPageTextLayout(selPageIndex)
            if (selLayout != null) {
                val selHighlights = remember(highlights, selPageIndex) {
                    highlights.filter { it.pageIndex == selPageIndex || it.chapterIndex == selPageIndex }
                }
                val selBookmarks = remember(bookmarks, selPageIndex) {
                    bookmarks.filter {
                        it.isTextSelection && (it.pageIndex == selPageIndex || it.epubChapterIndex == selPageIndex)
                    }
                }
                PdfSelectionBar(
                    pageIndex = selPageIndex,
                    activeSelection = sel,
                    layout = selLayout,
                    pageHighlights = selHighlights,
                    pageSelectionBookmarks = selBookmarks,
                    palette = palette,
                    onUpdateSelection = { activeSelection = it },
                    onApplyHighlight = onApplyHighlight,
                    onClearHighlight = onClearHighlight,
                    onBookmarkSelection = onBookmarkSelection,
                    modifier = Modifier
                        .align(if (selectionNearTop) Alignment.BottomCenter else Alignment.TopCenter)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun PdfVerticalPage(
    controller: PdfDocumentController,
    pageIndex: Int,
    widthPx: Int,
    invertColors: Boolean,
    isBookmarked: Boolean,
    pageHighlights: List<TextHighlight>,
    pageSelectionBookmarks: List<Bookmark>,
    activeSelection: ChapterTextSelection?,
    pageMatches: List<SearchMatch>,
    activeMatch: SearchMatch?,
    palette: ReaderPalette,
    onSelectionChanged: (ChapterTextSelection?, Float?) -> Unit,
    onTap: () -> Unit
) {
    val pageScope = rememberCoroutineScope()
    var pageBitmap by remember(controller, pageIndex, widthPx) {
        mutableStateOf(controller.getCachedPage(pageIndex, widthPx))
    }
    var pageTextLayout by remember(controller, pageIndex) {
        mutableStateOf(controller.getCachedPageTextLayout(pageIndex))
    }
    var selectionAnchorOffset by remember(pageIndex) { mutableIntStateOf(0) }

    LaunchedEffect(controller, pageIndex, widthPx) {
        if (pageBitmap != null && !pageBitmap!!.isRecycled) return@LaunchedEffect
        val rendered = controller.renderPage(
            pageIndex = pageIndex,
            targetWidthPx = widthPx,
            highResMultiplier = 1.25f
        )
        if (rendered != null) {
            pageBitmap = rendered
        }
    }

    val needsTextLayout = pageHighlights.isNotEmpty() || pageSelectionBookmarks.isNotEmpty()
    LaunchedEffect(controller, pageIndex, needsTextLayout) {
        if (needsTextLayout && pageTextLayout == null) {
            pageTextLayout = controller.extractPageTextLayout(pageIndex)
        }
    }

    val baseBmp = pageBitmap?.takeIf { !it.isRecycled }
    val aspect = if (baseBmp != null && baseBmp.height > 0) {
        baseBmp.width.toFloat() / baseBmp.height.toFloat()
    } else {
        1f / 1.414f
    }

    val currentLayoutUpdated by rememberUpdatedState(pageTextLayout)
    val currentOnSelectionChanged by rememberUpdatedState(onSelectionChanged)
    val currentOnTap by rememberUpdatedState(onTap)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .pointerInput(pageIndex) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downPos = down.position
                    val lp = awaitLongPressOrCancellation(down.id)

                    if (lp != null) {
                        val layout = currentLayoutUpdated
                        val pageW = size.width.toFloat().coerceAtLeast(1f)
                        val pageH = size.height.toFloat().coerceAtLeast(1f)

                        if (layout != null && layout.hasText) {
                            val hit = layout.hitTestCharOffset(
                                lp.position.x / pageW,
                                lp.position.y / pageH,
                                allowLooseDrag = true
                            )
                            if (hit != null) {
                                lp.consume()
                                currentEvent.changes.forEach { it.consume() }
                                selectionAnchorOffset = hit
                                var (sStart, sEnd) = EpubSelectionHelper.expandToSentence(
                                    layout.plainText,
                                    hit
                                )
                                if (sEnd <= sStart) {
                                    val wordRange = EpubSelectionHelper.expandRangeToWordBoundaries(
                                        layout.plainText,
                                        hit,
                                        hit
                                    )
                                    sStart = wordRange.first
                                    sEnd = wordRange.second
                                }
                                if (sEnd > sStart) {
                                    currentOnSelectionChanged(
                                        ChapterTextSelection(
                                            chapterIndex = pageIndex,
                                            startCharOffset = sStart,
                                            endCharOffset = sEnd,
                                            selectedText = layout.plainText.substring(sStart, sEnd)
                                        ),
                                        lp.position.y
                                    )
                                }
                                var didDragMove = false
                                drag(lp.id) { change ->
                                    if ((change.position - lp.position).getDistance() > viewConfiguration.touchSlop * 0.6f) {
                                        didDragMove = true
                                    }
                                    change.consume()
                                    if (didDragMove) {
                                        val dragHit = layout.hitTestCharOffset(
                                            change.position.x / pageW,
                                            change.position.y / pageH,
                                            allowLooseDrag = true
                                        )
                                        if (dragHit != null) {
                                            val range = EpubSelectionHelper.expandRangeToWordBoundaries(
                                                plainText = layout.plainText,
                                                offsetA = selectionAnchorOffset,
                                                offsetB = dragHit
                                            )
                                            if (range.second > range.first) {
                                                currentOnSelectionChanged(
                                                    ChapterTextSelection(
                                                        chapterIndex = pageIndex,
                                                        startCharOffset = range.first,
                                                        endCharOffset = range.second,
                                                        selectedText = layout.plainText.substring(
                                                            range.first,
                                                            range.second
                                                        )
                                                    ),
                                                    change.position.y
                                                )
                                            }
                                        }
                                    }
                                }
                                currentEvent.changes.forEach { it.consume() }
                            }
                        } else {
                            val holdPos = lp.position
                            pageScope.launch {
                                val extracted = controller.extractPageTextLayout(pageIndex)
                                pageTextLayout = extracted
                                if (extracted.hasText) {
                                    val hit = extracted.hitTestCharOffset(
                                        holdPos.x / pageW,
                                        holdPos.y / pageH,
                                        allowLooseDrag = true
                                    )
                                    if (hit != null) {
                                        selectionAnchorOffset = hit
                                        var (sStart, sEnd) = EpubSelectionHelper.expandToSentence(
                                            extracted.plainText,
                                            hit
                                        )
                                        if (sEnd <= sStart) {
                                            val wordRange = EpubSelectionHelper.expandRangeToWordBoundaries(
                                                extracted.plainText,
                                                hit,
                                                hit
                                            )
                                            sStart = wordRange.first
                                            sEnd = wordRange.second
                                        }
                                        if (sEnd > sStart) {
                                            currentOnSelectionChanged(
                                                ChapterTextSelection(
                                                    chapterIndex = pageIndex,
                                                    startCharOffset = sStart,
                                                    endCharOffset = sEnd,
                                                    selectedText = extracted.plainText.substring(sStart, sEnd)
                                                ),
                                                holdPos.y
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        val changes = currentEvent.changes
                        val releasedCleanly = changes.all { !it.pressed } &&
                            changes.none { it.isConsumed }
                        val upPos = changes.firstOrNull()?.position ?: downPos
                        val withinSlop = (upPos - downPos).getDistance() <= viewConfiguration.touchSlop * 1.5f
                        if (releasedCleanly && withinSlop) {
                            currentOnTap()
                        }
                    }
                }
            }
    ) {
        if (baseBmp == null) {
            CircularProgressIndicator(color = palette.accent)
        } else {
            val colorFilter = remember(invertColors) {
                if (invertColors) ColorFilter.colorMatrix(NIGHT_INVERT_MATRIX) else null
            }

            Canvas(modifier = Modifier.fillMaxSize()) {
                drawImage(
                    image = baseBmp.asImageBitmap(),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(
                        size.width.roundToInt().coerceAtLeast(1),
                        size.height.roundToInt().coerceAtLeast(1)
                    ),
                    colorFilter = colorFilter
                )

                drawPdfAnnotationsAndHighlights(
                    pageTextLayout = pageTextLayout,
                    pageHighlights = pageHighlights,
                    pageSelectionBookmarks = pageSelectionBookmarks,
                    activeSelection = activeSelection,
                    pageMatches = pageMatches,
                    activeMatch = activeMatch,
                    palette = palette,
                    left = 0f,
                    top = 0f,
                    drawW = size.width,
                    drawH = size.height
                )
            }
        }

        if (isBookmarked) {
            Icon(
                imageVector = Icons.Default.Bookmark,
                contentDescription = "Bookmarked page",
                tint = palette.accent,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 10.dp, top = 6.dp)
                    .size(24.dp)
            )
        }
    }
}
