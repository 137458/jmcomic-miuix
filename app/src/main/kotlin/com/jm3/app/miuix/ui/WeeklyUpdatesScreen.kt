package com.jm3.app.miuix.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.jm3.app.miuix.ScreenDeps
import com.jm3.app.miuix.ui.components.BackButton
import com.jm3.app.miuix.ui.components.CenteredEmptyState
import com.jm3.app.miuix.ui.components.ErrorScreen
import com.jm3.app.miuix.ui.components.LoadMoreOnScroll
import com.jm3.app.miuix.ui.components.LoadingScreen
import com.jm3.app.miuix.ui.components.TrackedLazyColumn
import com.jm3.app.miuix.ui.components.pagedSearchResultItems
import com.jm3.app.miuix.ui.components.searchResultItems
import com.jm3.app.miuix.ui.glass.GlassPullToRefresh
import com.jm3.app.miuix.ui.glass.GlassScaffold
import com.jm3.app.miuix.ui.glass.GlassTopAppBar
import com.jm3.app.miuix.ui.list.ListLoadState
import com.jm3.app.miuix.ui.route.AppRoutes
import com.jm3.app.miuix.ui.weeklyupdates.rememberWeeklyUpdatesScaffoldState
import com.jm3.core.settings.PaginationMode
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState

/**
 * 每周连载更新页（Miuix）：全屏独立二级页承载连载更新分页列表，支持下拉刷新、双列自适应与两种分页模式。
 */
@Composable
internal fun WeeklyUpdatesScreen(
    deps: ScreenDeps,
    onBack: () -> Unit,
    nav: AppRoutes,
    snackbarHostState: SnackbarHostState,
) {
    val clickPaging = deps.paginationMode == PaginationMode.CLICK
    val refreshState = rememberPullToRefreshState(refreshThreshold = 0.18f)
    val listState = rememberLazyListState()
    val state = rememberWeeklyUpdatesScaffoldState(deps = deps, snackbarHostState = snackbarHostState)
    val snapshot by state.snapshot.collectAsState()
    val feed = snapshot.feed
    var pendingScrollPage by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(feed.page, snapshot.state) {
        val target = pendingScrollPage
        if (target != null && snapshot.state == ListLoadState.Loaded && feed.page == target) {
            pendingScrollPage = null
            listState.scrollToItem(0)
        }
    }

    if (!clickPaging && snapshot.state == ListLoadState.Loaded) {
        LoadMoreOnScroll(listState = listState, feed = feed, onLoadMore = state::loadMore)
    }

    GlassScaffold(
        topBar = {
            GlassTopAppBar(
                title = "每周连载更新",
                subtitle = feed.total?.takeIf { feed.items.isNotEmpty() }?.let { "共 $it 部" } ?: "",
                color = Color.Transparent,
                navigationIcon = { BackButton(onBack = onBack) },
            )
        },
        snackbarHost = { GlassSnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        when (val s = snapshot.state) {
            ListLoadState.Loading -> LoadingScreen(modifier = Modifier.padding(innerPadding))
            is ListLoadState.Failed -> if (s.sessionExpired) {
                LoginExpiredScreen(
                    onOpenLogin = nav::login,
                    modifier = Modifier.padding(innerPadding),
                )
            } else {
                ErrorScreen(
                    message = s.message,
                    onRetry = state::loadFirstPage,
                    modifier = Modifier.padding(innerPadding),
                )
            }

            ListLoadState.Loaded -> if (feed.items.isEmpty()) {
                CenteredEmptyState(
                    title = "暂无每周更新",
                    hint = "稍后再来看看",
                    modifier = Modifier.padding(innerPadding),
                )
            } else {
                GlassPullToRefresh(
                    isRefreshing = snapshot.refreshing,
                    onRefresh = state::refresh,
                    pullToRefreshState = refreshState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = innerPadding,
                ) {
                    val feedColumns = LocalWideLayout.current.feedColumns
                    TrackedLazyColumn(
                        state = listState,
                        contentPadding = innerPadding,
                        modifier = Modifier.fillMaxSize().readableWidth(),
                    ) {
                        if (clickPaging) {
                            pagedSearchResultItems(
                                feed = feed,
                                onPageChange = { target ->
                                    val resolved = state.pageToLoad(target)
                                    if (resolved != null) {
                                        pendingScrollPage = resolved
                                        state.goToPage(resolved)
                                    }
                                },
                                onOpenAlbum = nav::album,
                                columns = feedColumns,
                            )
                        } else {
                            searchResultItems(
                                feed = feed,
                                onLoadMore = state::loadMore,
                                onOpenAlbum = nav::album,
                                columns = feedColumns,
                            )
                        }
                    }
                }
            }
        }
    }
}
