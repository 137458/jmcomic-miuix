package com.jm3.app.miuix.ui.coui.page

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Footer
import com.itos.coui.scroll.rememberCouiOverscrollEffect
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import com.itos.coui.topappbar.LargeTopAppBar
import com.jm3.app.miuix.ScreenDeps
import com.jm3.app.miuix.ui.GlassSnackbarHost
import com.jm3.app.miuix.ui.LocalWideLayout
import com.jm3.app.miuix.ui.coui.component.CouiAppScaffold
import com.jm3.app.miuix.ui.coui.component.CouiEmptyGroup
import com.jm3.app.miuix.ui.coui.component.CouiFeedRefreshAction
import com.jm3.app.miuix.ui.coui.component.CouiLoadMoreFooter
import com.jm3.app.miuix.ui.coui.component.CouiLoadingGroup
import com.jm3.app.miuix.ui.coui.component.CouiPagingGroup
import com.jm3.app.miuix.ui.coui.component.CouiScreenFailureGroup
import com.jm3.app.miuix.ui.coui.component.CouiTopBarBackButton
import com.jm3.app.miuix.ui.coui.component.CouiTopBarTitle
import com.jm3.app.miuix.ui.coui.component.CouiWorkCardTokens
import com.jm3.app.miuix.ui.coui.component.CouiWorkRowCard
import com.jm3.app.miuix.ui.coui.component.couiScreenContentPadding
import com.jm3.app.miuix.ui.coui.component.couiTopAppBarColors
import com.jm3.app.miuix.ui.coui.theme.CouiStrings
import com.jm3.app.miuix.ui.coui.theme.CouiTheme
import com.jm3.app.miuix.ui.feedRowItems
import com.jm3.app.miuix.ui.list.ListLoadState
import com.jm3.app.miuix.ui.readableWidth
import com.jm3.app.miuix.ui.route.AppRoutes
import com.jm3.app.miuix.ui.weeklyupdates.rememberWeeklyUpdatesScaffoldState
import com.jm3.core.settings.PaginationMode
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.SnackbarHostState

/**
 * COUI 每周连载更新页：独立二级界面承载连载更新分页，不再占用排行榜与分类主屏空间。
 */
@Composable
internal fun CouiWeeklyUpdatesScreen(
    deps: ScreenDeps,
    onBack: () -> Unit,
    nav: AppRoutes,
    snackbarHostState: SnackbarHostState,
) {
    val scope = rememberCoroutineScope()
    val clickPaging = deps.paginationMode == PaginationMode.CLICK
    val listState = rememberLazyListState()
    val state = rememberWeeklyUpdatesScaffoldState(deps = deps, snackbarHostState = snackbarHostState)
    val snapshot by state.snapshot.collectAsState()
    val feed = snapshot.feed
    val items = feed.items
    val feedColumns = LocalWideLayout.current.feedColumns
    val hasSubtitle = items.isNotEmpty() && feed.total != null
    val rowStart = if (hasSubtitle) 1 else 0

    CouiFeedPrefetchEffect(
        feed = feed,
        rowStart = rowStart,
        listState = listState,
        columns = feedColumns,
        enabled = !clickPaging,
        onPrefetch = state::loadMore,
    )

    CouiTheme {
        val overscroll = rememberCouiOverscrollEffect()
        val scrollBehavior = CouiTopAppBarDefaults.exitUntilCollapsedScrollBehavior(
            canScroll = { listState.canScrollForward || listState.canScrollBackward },
        )
        val scheme = com.itos.coui.theme.CouiTheme.colorScheme

        Box(modifier = Modifier.fillMaxSize()) {
            CouiAppScaffold(
                modifier = Modifier.fillMaxSize(),
                topBar = {
                    LargeTopAppBar(
                        title = { CouiTopBarTitle(text = "每周连载更新", textAlign = TextAlign.Start) },
                        navigationIcon = { CouiTopBarBackButton(onClick = onBack) },
                        actions = {
                            CouiFeedRefreshAction(
                                refreshing = snapshot.refreshing,
                                onRefresh = state::refresh,
                            )
                        },
                        scrollBehavior = scrollBehavior,
                        colors = couiTopAppBarColors(),
                    )
                },
            ) { innerPadding ->
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .readableWidth()
                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                        .consumeWindowInsets(innerPadding),
                    state = listState,
                    contentPadding = couiScreenContentPadding(scrollBehavior, innerPadding),
                    overscrollEffect = overscroll,
                ) {
                    if (hasSubtitle) {
                        item(key = "weekly-updates-subtitle") {
                            Footer(text = "共 ${feed.total} 部")
                        }
                    }
                    when (val current = snapshot.state) {
                        ListLoadState.Loading -> item(key = "weekly-updates-loading") {
                            CouiLoadingGroup(
                                modifier = Modifier.padding(top = 8.dp),
                                text = "正在加载每周更新…",
                            )
                        }

                        is ListLoadState.Failed -> item(key = "weekly-updates-error") {
                            CouiScreenFailureGroup(
                                message = current.message,
                                expired = current.sessionExpired,
                                onRetry = state::loadFirstPage,
                                onOpenLogin = nav::login,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }

                        ListLoadState.Loaded -> if (items.isEmpty()) {
                            item(key = "weekly-updates-empty") {
                                CouiEmptyGroup(
                                    text = "暂无每周更新",
                                    modifier = Modifier.padding(top = 8.dp),
                                )
                            }
                            item(key = "weekly-updates-empty-hint") { Footer(text = "稍后再来看看") }
                        } else {
                            feedRowItems(
                                count = items.size,
                                columns = feedColumns,
                                keyPrefix = "weekly-updates-",
                                keyOf = { index -> items[index].id + "-" + index },
                            ) { index ->
                                val item = items[index]
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(
                                            horizontal = CouiPageDefaults.horizontalMargin,
                                            vertical = CouiWorkCardTokens.RowSpacing / 2,
                                        ),
                                ) {
                                    CouiWorkRowCard(
                                        coverUrl = item.coverUrl,
                                        title = item.title,
                                        onClick = { nav.album(item.id) },
                                        albumId = item.id,
                                        subtitle = item.authors.joinToString(" / ").ifBlank { null },
                                        category = item.category,
                                        coverContentDescription = item.title,
                                    ) {
                                        if (item.tags.isNotEmpty()) {
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = item.tags.take(3).joinToString(" · "),
                                                kind = CouiTextKind.GroupFooter,
                                                color = scheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Start,
                                            )
                                        }
                                    }
                                }
                            }
                            item(key = "weekly-updates-footer") {
                                if (clickPaging) {
                                    CouiPagingGroup(
                                        page = feed.page,
                                        pageCount = feed.pageCount,
                                        hasMore = feed.hasMore,
                                        onJumpPage = { target ->
                                            val resolved = state.pageToLoad(target)
                                            if (resolved != null) {
                                                scope.launch {
                                                    listState.scrollToItem(0)
                                                    state.goToPage(resolved)
                                                }
                                            }
                                        },
                                        modifier = Modifier.padding(top = 8.dp),
                                    )
                                } else {
                                    CouiLoadMoreFooter(
                                        feed = feed,
                                        errorMessage = CouiStrings.LoadMoreFailedRetry,
                                        onRetry = state::loadMore,
                                        modifier = Modifier.padding(top = 8.dp),
                                    )
                                }
                            }
                            item(key = "weekly-updates-tail") {
                                Spacer(modifier = Modifier.size(CouiPageDefaults.groupSpacing))
                            }
                        }
                    }
                }
            }

            GlassSnackbarHost(
                state = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
            )
        }
    }
}
