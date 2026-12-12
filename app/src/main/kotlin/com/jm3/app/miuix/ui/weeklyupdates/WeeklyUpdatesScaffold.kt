package com.jm3.app.miuix.ui.weeklyupdates

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.jm3.app.miuix.ScreenDeps
import com.jm3.app.miuix.ui.ListStateCache
import com.jm3.app.miuix.ui.PaginationModeReloadEffect
import com.jm3.app.miuix.ui.SessionListKey
import com.jm3.app.miuix.ui.list.ListLoadState
import com.jm3.app.miuix.ui.list.SessionListLoader
import com.jm3.app.miuix.ui.list.SessionListSnapshot
import com.jm3.app.miuix.ui.list.toCouiPageSlice
import com.jm3.core.model.SearchPage
import com.jm3.core.model.SearchResult
import com.jm3.core.paging.pagerTargetPage
import com.jm3.core.session.SessionOutcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.SnackbarHostState

/** 每周连载更新加载失败的兜底文案，双皮肤共用。 */
internal const val WEEKLY_UPDATES_FAILURE_MESSAGE = "每周更新加载失败"

/**
 * 每周连载更新页的取数端口：只开分页取数一个方法，方便纯 kotlin.test 注入假实现。
 */
internal fun interface WeeklyUpdatesPort {
    suspend fun page(page: Int): SessionOutcome<SearchPage>
}

/**
 * 每周连载更新二级页的共享状态骨架（HyperOS / ColorOS 共用）。
 *
 * 分页拉取、加载更多、下拉刷新、会话失效与会话缓存均委托给 [SessionListLoader]；
 * 皮肤侧只留顶栏、行卡与分页/触底容器编排。
 */
@Stable
internal class WeeklyUpdatesScaffoldState internal constructor(
    scope: CoroutineScope,
    private val weeklyUpdates: WeeklyUpdatesPort,
    private val notice: (String) -> Unit,
    cache: ListStateCache<SearchResult>? = null,
    cacheKey: SessionListKey? = null,
) {
    private val loader = SessionListLoader(
        scope = scope,
        idOf = { item: SearchResult -> item.id },
        failureMessage = WEEKLY_UPDATES_FAILURE_MESSAGE,
        fetchPage = { page -> weeklyUpdates.page(page).toCouiPageSlice() },
        notice = notice,
        cache = cache,
        cacheKey = cacheKey,
    )

    val snapshot: StateFlow<SessionListSnapshot<SearchResult>> = loader.snapshot

    val currentState: ListLoadState get() = loader.state

    fun loadFirstPage() {
        loader.loadFirstPage()
    }

    fun loadMore() {
        loader.loadMore()
    }

    fun refresh() {
        loader.refresh()
    }

    /** 收敛翻页条传入的目标页码；与当前页相同时返回 null 以避免重复请求。 */
    fun pageToLoad(target: Int): Int? {
        val feed = loader.feed
        val resolved = pagerTargetPage(feed.page, target, feed.pageCount)
        return resolved.takeIf { it != feed.page }
    }

    fun goToPage(page: Int) {
        loader.goToPage(page)
    }
}

@Composable
internal fun rememberWeeklyUpdatesScaffoldState(
    deps: ScreenDeps,
    snackbarHostState: SnackbarHostState,
): WeeklyUpdatesScaffoldState {
    val scope = rememberCoroutineScope()
    val state = remember(deps.gateway, deps.authCall, deps.sessionCache) {
        WeeklyUpdatesScaffoldState(
            scope = scope,
            weeklyUpdates = WeeklyUpdatesPort { page ->
                deps.authCall.call { deps.gateway.serialization(page) }
            },
            notice = { message -> scope.launch { snackbarHostState.showSnackbar(message) } },
            cache = deps.sessionCache,
            cacheKey = SessionListKey.WeeklyUpdates,
        )
    }
    LaunchedEffect(state) {
        if (state.currentState !is ListLoadState.Loaded) {
            state.loadFirstPage()
        }
    }
    PaginationModeReloadEffect(deps.paginationMode) {
        state.loadFirstPage()
    }
    return state
}
