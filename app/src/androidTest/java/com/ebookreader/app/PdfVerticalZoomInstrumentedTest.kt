package com.ebookreader.app

import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ebookreader.app.data.parser.pdf.PdfDocumentController
import com.ebookreader.app.domain.model.ReaderScrollMode
import com.ebookreader.app.domain.model.ReaderSettings
import com.ebookreader.app.domain.model.ReaderTheme
import com.ebookreader.app.ui.reader.PdfVerticalScrollView
import com.ebookreader.app.ui.theme.readerPaletteFor
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

@RunWith(AndroidJUnit4::class)
class PdfVerticalZoomInstrumentedTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var tempPdfFile: File
    private lateinit var pdfController: PdfDocumentController

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        tempPdfFile = File(context.cacheDir, "vertical_zoom_test.pdf")
        val document = PdfDocument()
        val paint = Paint().apply {
            color = Color.BLACK
            textSize = 36f
            isAntiAlias = true
        }
        for (pageNumber in 1..3) {
            val pageInfo = PdfDocument.PageInfo.Builder(612, 792, pageNumber).create()
            val page = document.startPage(pageInfo)
            page.canvas.drawColor(Color.WHITE)
            page.canvas.drawText("Page $pageNumber", 72f, 120f, paint)
            document.finishPage(page)
        }
        FileOutputStream(tempPdfFile).use { out ->
            document.writeTo(out)
        }
        document.close()

        pdfController = PdfDocumentController.open(context, Uri.fromFile(tempPdfFile))
    }

    @After
    fun tearDown() {
        if (::pdfController.isInitialized) {
            pdfController.close()
        }
        if (::tempPdfFile.isInitialized && tempPdfFile.exists()) {
            tempPdfFile.delete()
        }
    }

    @Test
    fun pinchZoomShowsResetChipScrollsAnchorAndResets() {
        lateinit var listState: LazyListState
        composeTestRule.setContent {
            listState = rememberLazyListState()
            PdfVerticalScrollView(
                controller = pdfController,
                listState = listState,
                settings = ReaderSettings(scrollMode = ReaderScrollMode.VERTICAL),
                palette = readerPaletteFor(ReaderTheme.PAPER),
                bookmarks = emptyList(),
                highlights = emptyList(),
                searchMatches = emptyList(),
                activeMatchIndex = -1,
                onApplyHighlight = { _, _, _, _, _ -> },
                onClearHighlight = { _, _, _ -> },
                onBookmarkSelection = { _, _, _, _ -> },
                onToggleHud = {},
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("pdf_vertical_view")
            )
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Reset", substring = true).assertDoesNotExist()

        composeTestRule.onNodeWithTag("pdf_vertical_view").performTouchInput {
            pinch(
                start0 = Offset(centerX - 80f, centerY),
                end0 = Offset(centerX - 320f, centerY),
                start1 = Offset(centerX + 80f, centerY),
                end1 = Offset(centerX + 320f, centerY),
                durationMillis = 400L
            )
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Reset", substring = true).assertIsDisplayed()
        assertTrue(
            "Expected pinch-zoom to scroll vertical anchor forward (offset=${listState.firstVisibleItemScrollOffset})",
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
        )

        composeTestRule.onNodeWithTag("pdf_vertical_view").performTouchInput {
            swipe(
                start = Offset(centerX + 100f, centerY + 200f),
                end = Offset(centerX - 100f, centerY - 200f),
                durationMillis = 300L
            )
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Reset", substring = true).assertIsDisplayed()

        composeTestRule.onNodeWithText("Reset", substring = true).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Reset", substring = true).assertDoesNotExist()
    }
}
