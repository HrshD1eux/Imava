package com.hrshd1eux.imava.ui

import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hrshd1eux.imava.data.model.MediaItem
import com.hrshd1eux.imava.data.model.TimelineItem
import com.hrshd1eux.imava.ui.timeline.TimelineFastScroller
import com.hrshd1eux.imava.ui.viewer.ZoomState
import com.hrshd1eux.imava.ui.viewer.rememberZoomState
import com.hrshd1eux.imava.ui.viewer.verticalSwipeToDismiss
import com.hrshd1eux.imava.ui.viewer.zoomable
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalFoundationApi::class)
class ViewerAndTimelineGestureTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun zoomable_pagesAtRest_pansWhenZoomed_andHandsOffAtHorizontalEdge() {
        lateinit var pagerState: PagerState
        lateinit var zoomState0: ZoomState

        composeRule.setContent {
            pagerState = rememberPagerState(pageCount = { 2 })
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                if (page == 0) {
                    zoomState0 = rememberZoomState(initialContentAspectRatio = 1f)
                    LaunchedEffect(pagerState.settledPage) {
                        if (pagerState.settledPage != 0) zoomState0.reset()
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("page_0")
                            .zoomable(state = zoomState0)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("page_1")
                    )
                }
            }
        }

        // At 1x scale, horizontal swipe advances cleanly 0 -> 1
        composeRule.onNodeWithTag("page_0").performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
        assertEquals(1, pagerState.currentPage)

        composeRule.onNodeWithTag("page_1").performTouchInput { swipeRight() }
        composeRule.waitForIdle()
        assertEquals(0, pagerState.currentPage)

        // Double-tap zooms in; dragging inside bounds pans image without changing page
        composeRule.onNodeWithTag("page_0").performTouchInput { doubleClick(center) }
        composeRule.waitForIdle()
        assertTrue(zoomState0.scale > 2.5f)

        composeRule.onNodeWithTag("page_0").performTouchInput {
            swipe(
                start = center,
                end = center - Offset(120f, 0f),
                durationMillis = 200
            )
        }
        composeRule.waitForIdle()
        assertEquals(0, pagerState.currentPage)
        assertTrue(zoomState0.offsetX < 0f)

        // Pan all the way to the right image edge, then swipe left -> hands off cleanly to page 1
        composeRule.runOnIdle {
            zoomState0.updateGesture(1f, Offset(-10_000f, 0f))
        }
        composeRule.onNodeWithTag("page_0").performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
        assertEquals(1, pagerState.currentPage)
    }

    @Test
    fun verticalSwipeToDismiss_allowsDiagonalHorizontalSwipe_andDismissesStraightDown() {
        lateinit var pagerState: PagerState
        var totalDragY = 0f
        var dismissed = false

        composeRule.setContent {
            pagerState = rememberPagerState(pageCount = { 2 })
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("viewer_box")
                    .verticalSwipeToDismiss(
                        enabled = true,
                        dismissThresholdPx = 100f,
                        onDragStart = {},
                        onDragDelta = { totalDragY += it },
                        onRelease = {
                            if (totalDragY > 100f) dismissed = true
                            totalDragY = 0f
                        }
                    )
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize().testTag("pager")
                ) { page ->
                    Box(modifier = Modifier.fillMaxSize().testTag("item_$page"))
                }
            }
        }

        // Slightly upward diagonal horizontal swipe must advance pager, not get swallowed or dismiss
        composeRule.onNodeWithTag("pager").performTouchInput {
            swipe(
                start = Offset(width * 0.85f, height * 0.5f),
                end = Offset(width * 0.15f, height * 0.44f),
                durationMillis = 150
            )
        }
        composeRule.waitForIdle()
        assertFalse(dismissed)
        assertEquals(1, pagerState.currentPage)

        // Straight downward drag triggers dismiss cleanly
        composeRule.onNodeWithTag("viewer_box").performTouchInput {
            swipe(
                start = Offset(width * 0.5f, height * 0.2f),
                end = Offset(width * 0.5f, height * 0.8f),
                durationMillis = 200
            )
        }
        composeRule.waitForIdle()
        assertTrue(dismissed)
    }

    @Test
    fun timelineFastScroller_isGrabbableFromRestWithoutPriorScroll() {
        val items = (1L..120L).map { id ->
            TimelineItem.Media(
                MediaItem.Photo(
                    id = id,
                    uri = Uri.parse("content://media/external/images/media/$id"),
                    path = "/DCIM/Camera/IMG_$id.jpg",
                    mimeType = "image/jpeg",
                    dateTaken = 1_700_000_000_000L + id * 1000L,
                    size = 1024L,
                    width = 1000,
                    height = 1000,
                    bucketId = 1L,
                    bucketName = "Camera"
                )
            )
        }
        val pagingFlow = flowOf(PagingData.from(items as List<TimelineItem>))
        lateinit var gridState: androidx.compose.foundation.lazy.grid.LazyGridState

        composeRule.setContent {
            val lazyPagingItems = pagingFlow.collectAsLazyPagingItems()
            gridState = rememberLazyGridState()
            Box(modifier = Modifier.fillMaxSize().testTag("scrubber_host")) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    state = gridState,
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(lazyPagingItems.itemCount) { index ->
                        lazyPagingItems[index]
                        Box(modifier = Modifier.fillMaxWidth().aspectRatio(1f))
                    }
                }
                TimelineFastScroller(
                    gridState = gridState,
                    lazyPagingItems = lazyPagingItems,
                    visibleItems = items.map { it.item },
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
            }
        }

        composeRule.waitForIdle()
        assertEquals(0, gridState.firstVisibleItemIndex)

        // Grab right edge directly from rest and drag down without pre-scrolling grid
        composeRule.onNodeWithTag("scrubber_host").performTouchInput {
            val edgeX = width - 8f
            swipe(
                start = Offset(edgeX, height * 0.2f),
                end = Offset(edgeX, height * 0.75f),
                durationMillis = 250
            )
        }
        composeRule.waitForIdle()
        assertTrue(gridState.firstVisibleItemIndex > 20)
    }
}
