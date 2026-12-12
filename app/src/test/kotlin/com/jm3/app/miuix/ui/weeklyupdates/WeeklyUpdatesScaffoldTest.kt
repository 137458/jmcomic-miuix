package com.jm3.app.miuix.ui.weeklyupdates

import com.jm3.app.miuix.ui.SessionCache
import com.jm3.app.miuix.ui.SessionListKey
import com.jm3.app.miuix.ui.list.ListLoadState
import com.jm3.core.LOGIN_EXPIRED_MESSAGE
import com.jm3.core.model.SearchPage
import com.jm3.core.model.SearchResult
import com.jm3.core.session.SessionOutcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class WeeklyUpdatesScaffoldTest {

    private class Harness(
        scope: CoroutineScope,
        val cache: SessionCache = SessionCache(),
    ) {
        val requestedPages = mutableListOf<Int>()
        val notices = mutableListOf<String>()
        var answer: (Int) -> SessionOutcome<SearchPage> = { page ->
            SessionOutcome.Ok(SearchPage(currentPage = page, totalPages = 3, items = listOf(work("p$page-1"))))
        }

        val state = WeeklyUpdatesScaffoldState(
            scope = scope,
            weeklyUpdates = WeeklyUpdatesPort { page ->
                requestedPages += page
                answer(page)
            },
            notice = { notices += it },
            cache = cache,
            cacheKey = SessionListKey.WeeklyUpdates,
        )
    }

    @Test
    fun `首屏加载成功展示作品并写入会话缓存`() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val cache = SessionCache()
        val harness = Harness(scope, cache)
        harness.answer = { page ->
            SessionOutcome.Ok(
                SearchPage(
                    currentPage = page,
                    totalPages = 2,
                    items = listOf(work("101"), work("102")),
                ),
            )
        }

        harness.state.loadFirstPage()

        val snap = harness.state.snapshot.value
        assertEquals(ListLoadState.Loaded, snap.state)
        assertEquals(listOf("101", "102"), snap.feed.items.map { it.id })
        assertTrue(snap.feed.hasMore)
        assertEquals(listOf("101", "102"), cache.read(SessionListKey.WeeklyUpdates)?.items?.map { it.id })
        scope.cancel()
    }

    @Test
    fun `会话缓存命中时重建即还原列表且按账号隔离`() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        var activeUid: String? = "u1"
        val cache = SessionCache().apply { bindAccount { activeUid } }

        val first = Harness(scope, cache)
        first.state.loadFirstPage()

        val restored = Harness(scope, cache)
        assertEquals(ListLoadState.Loaded, restored.state.currentState)
        assertEquals(listOf("p1-1"), restored.state.snapshot.value.feed.items.map { it.id })

        // 切换到未登录/另一账号，读不到 u1 的缓存仓
        activeUid = "u2"
        val otherAccount = Harness(scope, cache)
        assertEquals(ListLoadState.Loading, otherAccount.state.currentState)
        assertTrue(otherAccount.state.snapshot.value.feed.items.isEmpty())
        scope.cancel()
    }

    @Test
    fun `加载更多追加下一页且失败时保留已载列表并置页脚失败态`() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val harness = Harness(scope)
        harness.state.loadFirstPage()

        harness.answer = { SessionOutcome.Failed("timeout") }
        harness.state.loadMore()

        var snap = harness.state.snapshot.value
        assertEquals(ListLoadState.Loaded, snap.state)
        assertEquals(listOf("p1-1"), snap.feed.items.map { it.id })
        assertTrue(snap.feed.loadMoreFailed)
        assertFalse(snap.feed.loadingMore)
        assertTrue(harness.notices.single().contains(WEEKLY_UPDATES_FAILURE_MESSAGE))

        // 重试成功恢复追加
        harness.answer = { page ->
            SessionOutcome.Ok(SearchPage(currentPage = page, totalPages = 3, items = listOf(work("p2-1"))))
        }
        harness.state.loadMore()
        snap = harness.state.snapshot.value
        assertEquals(listOf("p1-1", "p2-1"), snap.feed.items.map { it.id })
        assertFalse(snap.feed.loadMoreFailed)
        scope.cancel()
    }

    @Test
    fun `会话失效空列表进入失效整屏态_有内容刷新保留内容`() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val harness = Harness(scope)
        harness.answer = { SessionOutcome.Expired }

        harness.state.loadFirstPage()
        val failed = assertIs<ListLoadState.Failed>(harness.state.snapshot.value.state)
        assertTrue(failed.sessionExpired)
        assertEquals(LOGIN_EXPIRED_MESSAGE, failed.message)

        // 恢复正常后再刷新遇到失效：保留原列表并提示
        harness.answer = { page ->
            SessionOutcome.Ok(SearchPage(currentPage = page, totalPages = 2, items = listOf(work("201"))))
        }
        harness.state.loadFirstPage()
        harness.answer = { SessionOutcome.Expired }
        harness.state.refresh()

        val snap = harness.state.snapshot.value
        assertEquals(ListLoadState.Loaded, snap.state)
        assertEquals(listOf("201"), snap.feed.items.map { it.id })
        assertEquals(LOGIN_EXPIRED_MESSAGE, harness.notices.last())
        scope.cancel()
    }

    @Test
    fun `点击分页模式按总页数收敛页码并支持跳页替换`() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val harness = Harness(scope)
        harness.state.loadFirstPage()

        assertNull(harness.state.pageToLoad(1))
        assertEquals(2, harness.state.pageToLoad(2))
        assertEquals(3, harness.state.pageToLoad(99))

        harness.state.goToPage(2)
        val snap = harness.state.snapshot.value
        assertEquals(2, snap.feed.page)
        assertEquals(listOf("p2-1"), snap.feed.items.map { it.id })
        scope.cancel()
    }
}

private fun work(id: String) = SearchResult(
    id = id,
    title = "work-$id",
    authors = emptyList(),
    tags = emptyList(),
    coverUrl = null,
)
