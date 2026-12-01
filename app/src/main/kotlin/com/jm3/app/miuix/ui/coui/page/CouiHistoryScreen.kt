// SPDX-License-Identifier: Apache-2.0

package com.jm3.app.miuix.ui.coui.page

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogPlacement
import com.itos.coui.dialog.Dialog
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.scroll.rememberCouiOverscrollEffect
import com.itos.coui.theme.CouiTheme as CouiKitTheme
import com.jm3.app.miuix.ScreenDeps
import com.jm3.app.miuix.ui.GlassSnackbarHost
import com.jm3.app.miuix.ui.LocalWideLayout
import com.jm3.app.miuix.ui.PaginationModeReloadEffect
import com.jm3.app.miuix.ui.authorNames
import com.jm3.app.miuix.ui.components.LoadMoreOnScroll
import com.jm3.app.miuix.ui.coui.component.CouiEmptyGroup
import com.jm3.app.miuix.ui.coui.component.CouiFeedLoginGroup
import com.jm3.app.miuix.ui.coui.component.CouiFeedRefreshAction
import com.jm3.app.miuix.ui.coui.component.CouiHeaderCapsuleAction
import com.jm3.app.miuix.ui.coui.component.CouiLoadMoreFooter
import com.jm3.app.miuix.ui.coui.component.CouiLoadingGroup
import com.jm3.app.miuix.ui.coui.component.CouiMinTouchTarget
import com.jm3.app.miuix.ui.coui.component.CouiPagingGroup
import com.jm3.app.miuix.ui.coui.component.CouiScreenFailureGroup
import com.jm3.app.miuix.ui.coui.component.CouiScreenScaffold
import com.jm3.app.miuix.ui.coui.component.CouiTopBarAction
import com.jm3.app.miuix.ui.coui.component.CouiTopBarSegmentedTabs
import com.jm3.app.miuix.ui.coui.component.CouiWorkCardTokens
import com.jm3.app.miuix.ui.coui.component.CouiWorkRowCard
import com.jm3.app.miuix.ui.coui.component.couiDestructiveConfirmAction
import com.jm3.app.miuix.ui.coui.component.couiDialogMaterial
import com.jm3.app.miuix.ui.coui.component.couiPressable
import com.jm3.app.miuix.ui.coui.component.rememberCouiScreenScrollBehavior
import com.jm3.app.miuix.ui.coui.component.rememberRetainedTarget
import com.jm3.app.miuix.ui.coui.icon.CouiIcons
import com.jm3.app.miuix.ui.coui.theme.CouiTheme
import com.jm3.app.miuix.ui.feedRowItems
import com.jm3.app.miuix.ui.formatEpochMillis
import com.jm3.app.miuix.ui.history.HISTORY_DELETED_MESSAGE
import com.jm3.app.miuix.ui.history.HISTORY_SCREEN_TITLE
import com.jm3.app.miuix.ui.history.HISTORY_TABS
import com.jm3.app.miuix.ui.history.HISTORY_TAB_CLOUD
import com.jm3.app.miuix.ui.history.HISTORY_TAB_LOCAL
import com.jm3.app.miuix.ui.history.HISTORY_UNDO_ACTION
import com.jm3.app.miuix.ui.history.HistoryAlbum
import com.jm3.app.miuix.ui.history.HistoryListState
import com.jm3.app.miuix.ui.history.HistoryResponseHandling
import com.jm3.app.miuix.ui.history.groupByAlbum
import com.jm3.app.miuix.ui.history.rememberHistoryScaffoldState
import com.jm3.app.miuix.ui.list.ListLoadState
import com.jm3.app.miuix.ui.list.SessionListSnapshot
import com.jm3.app.miuix.ui.readableWidth
import com.jm3.app.miuix.ui.rememberDateFormatter
import com.jm3.app.miuix.ui.rememberSyncedTabPagerState
import com.jm3.app.miuix.ui.route.AppRoutes
import com.jm3.app.miuix.ui.watchhistory.WATCH_DELETE_CONFIRM
import com.jm3.app.miuix.ui.watchhistory.WATCH_DELETE_DISMISS
import com.jm3.app.miuix.ui.watchhistory.WATCH_DELETE_TITLE
import com.jm3.app.miuix.ui.watchhistory.rememberWatchHistoryScaffoldState
import com.jm3.app.miuix.ui.watchhistory.watchDeleteMessage
import com.jm3.core.history.HistoryEntry
import com.jm3.core.model.SearchResult
import com.jm3.core.paging.PagedFeed
import com.jm3.core.settings.PaginationMode
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.SnackbarResult

/**
 * 统一的「观看记录」页（ColorOS 皮肤）：
 *
 * 合并原「阅读历史」与「观看历史」双入口为「本地记录 / 云端记录」双 Tab，
 * 弃用贴边窄格卡，改用全宽/宽屏双列 [CouiWorkRowCard] 行卡与标准页边距。
 */
@Composable
internal fun CouiHistoryScreen(
    deps: ScreenDeps,
    onBack: () -> Unit,
    snackbarHostState: SnackbarHostState,
    nav: AppRoutes,
    initialTab: Int = HISTORY_TAB_LOCAL,
) {
    CouiTheme {
        val scope = rememberCoroutineScope()
        val mode = deps.paginationMode
        val clickPaging = mode == PaginationMode.CLICK
        val feedColumns = LocalWideLayout.current.feedColumns
        val user by deps.account.user.collectAsState()
        val loggedIn = user != null

        var selectedTab by rememberSaveable(initialTab) {
            mutableIntStateOf(initialTab.coerceIn(HISTORY_TAB_LOCAL, HISTORY_TAB_CLOUD))
        }
        val localListState = rememberLazyListState()
        val cloudListState = rememberLazyListState()

        val history = rememberHistoryScaffoldState(
            repository = deps.history,
            responseHandling = HistoryResponseHandling.DropLateResponses,
            showMessage = { message -> snackbarHostState.showSnackbar(message) },
            showUndoPrompt = {
                snackbarHostState.showSnackbar(
                    message = HISTORY_DELETED_MESSAGE,
                    actionLabel = HISTORY_UNDO_ACTION,
                ) == SnackbarResult.ActionPerformed
            },
            scrollToTop = { localListState.scrollToItem(0) },
        )
        val watchHistory = rememberWatchHistoryScaffoldState(
            deps = deps,
            snackbarHostState = snackbarHostState,
            onOpenLogin = nav::login,
            enabled = selectedTab == HISTORY_TAB_CLOUD,
        )
        val watchSnapshot by watchHistory.snapshot.collectAsState()
        val watchFeed = watchSnapshot.feed

        val albums = remember(history.feed.items) { history.feed.items.groupByAlbum() }
        val dateFormat = rememberDateFormatter()

        PaginationModeReloadEffect(mode) { history.loadFirstPage() }

        val pagerState = rememberSyncedTabPagerState(
            selectedTab = selectedTab,
            pageCount = HISTORY_TABS.size,
            onTabSelected = { index -> selectedTab = index },
        )
        val scrollBehavior = rememberCouiScreenScrollBehavior {
            val activeState = if (selectedTab == HISTORY_TAB_LOCAL) localListState else cloudListState
            activeState.canScrollForward || activeState.canScrollBackward
        }

        if (!clickPaging) {
            LoadMoreOnScroll(listState = localListState, feed = history.feed, onLoadMore = history::loadMore)
            if (loggedIn && watchSnapshot.state == ListLoadState.Loaded) {
                LoadMoreOnScroll(listState = cloudListState, feed = watchFeed, onLoadMore = watchHistory::loadMore)
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            CouiScreenScaffold(
                title = HISTORY_SCREEN_TITLE,
                onBack = onBack,
                scrollBehavior = scrollBehavior,
                topBarBottom = {
                    CouiTopBarSegmentedTabs(
                        items = HISTORY_TABS,
                        selectedIndex = selectedTab,
                        onSelect = { index -> selectedTab = index },
                    )
                },
                actions = when {
                    selectedTab == HISTORY_TAB_LOCAL && albums.isNotEmpty() -> {
                        {
                            CouiTopBarAction(
                                icon = CouiIcons.Close,
                                contentDescription = "清空本地观看记录",
                                onClick = { history.requestClearConfirm() },
                            )
                        }
                    }
                    selectedTab == HISTORY_TAB_CLOUD && loggedIn -> {
                        {
                            CouiFeedRefreshAction(
                                refreshing = watchSnapshot.refreshing,
                                onRefresh = watchHistory::refresh,
                            )
                        }
                    }
                    else -> null
                },
            ) { innerPadding ->
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    if (page == HISTORY_TAB_LOCAL) {
                        CouiLocalHistoryTab(
                            historyState = history.state,
                            albums = albums,
                            feed = history.feed,
                            clickPaging = clickPaging,
                            feedColumns = feedColumns,
                            listState = localListState,
                            innerPadding = innerPadding,
                            dateFormat = dateFormat,
                            onRetry = history::loadFirstPage,
                            onLoadMore = history::loadMore,
                            onJumpPage = history::jumpToPage,
                            onOpenDetail = nav::album,
                            onResume = { album -> nav.reader(album.latest.photoId, album.albumId) },
                            onDelete = { album -> history.removeAlbum(album.albumId) },
                        )
                    } else {
                        CouiCloudWatchHistoryTab(
                            loggedIn = loggedIn,
                            snapshot = watchSnapshot,
                            deletingId = watchHistory.deletingId,
                            clickPaging = clickPaging,
                            feedColumns = feedColumns,
                            listState = cloudListState,
                            innerPadding = innerPadding,
                            onOpenLogin = nav::login,
                            onRetry = watchHistory::loadFirstPage,
                            onLoadMore = watchHistory::loadMore,
                            onJumpPage = { target ->
                                val resolved = watchHistory.pageToLoad(target)
                                if (resolved != null) {
                                    scope.launch {
                                        cloudListState.scrollToItem(0)
                                        watchHistory.goToPage(resolved)
                                    }
                                }
                            },
                            onOpenDetail = nav::album,
                            onDelete = watchHistory::requestDelete,
                        )
                    }
                }
            }

            GlassSnackbarHost(
                state = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        Dialog(
            onDismissRequest = { history.dismissClearConfirm() },
            visible = history.showClearConfirm,
            material = couiDialogMaterial(),
            title = "清空本地观看记录",
            message = "将删除本机全部本地观看记录，不影响云端记录与已下载章节。",
            placement = CouiDialogPlacement.Center,
            actionRows = listOf(
                listOf(
                    CouiDialogAction(
                        text = "取消",
                        onClick = { history.dismissClearConfirm() },
                    ),
                    couiDestructiveConfirmAction(
                        text = if (history.clearing) "清空中…" else "清空",
                        enabled = !history.clearing,
                        onClick = history::clearAll,
                    ),
                ),
            ),
        )

        val pendingWatchDelete = rememberRetainedTarget(watchHistory.pendingDeleteItem)
        if (pendingWatchDelete != null) {
            Dialog(
                onDismissRequest = watchHistory::dismissDelete,
                visible = watchHistory.pendingDeleteItem != null,
                material = couiDialogMaterial(),
                title = WATCH_DELETE_TITLE,
                message = watchDeleteMessage(pendingWatchDelete),
                placement = CouiDialogPlacement.Center,
                actionRows = listOf(
                    listOf(
                        CouiDialogAction(
                            text = WATCH_DELETE_DISMISS,
                            onClick = watchHistory::dismissDelete,
                        ),
                        couiDestructiveConfirmAction(
                            text = WATCH_DELETE_CONFIRM,
                            onClick = watchHistory::confirmDelete,
                        ),
                    ),
                ),
            )
        }
    }
}

@Composable
private fun CouiLocalHistoryTab(
    historyState: HistoryListState,
    albums: List<HistoryAlbum>,
    feed: PagedFeed<HistoryEntry>,
    clickPaging: Boolean,
    feedColumns: Int,
    listState: LazyListState,
    innerPadding: PaddingValues,
    dateFormat: DateTimeFormatter,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onJumpPage: (Int) -> Unit,
    onOpenDetail: (String) -> Unit,
    onResume: (HistoryAlbum) -> Unit,
    onDelete: (HistoryAlbum) -> Unit,
) {
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .readableWidth()
            .consumeWindowInsets(innerPadding),
        contentPadding = innerPadding,
        overscrollEffect = rememberCouiOverscrollEffect(),
    ) {
        when (historyState) {
            HistoryListState.Loading -> item(key = "coui-local-history-loading") {
                CouiLoadingGroup(
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    text = "正在加载本地记录…",
                )
            }
            is HistoryListState.Failed -> item(key = "coui-local-history-error") {
                CouiScreenFailureGroup(
                    message = historyState.message,
                    expired = false,
                    onRetry = onRetry,
                    onOpenLogin = {},
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
            }
            HistoryListState.Loaded -> if (albums.isEmpty()) {
                item(key = "coui-local-history-empty") {
                    CouiEmptyGroup(
                        text = "暂无本地观看记录，读过的漫画章节会记录在这里",
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    )
                }
            } else {
                item(key = "coui-local-top-spacer") {
                    Spacer(modifier = Modifier.height(6.dp))
                }
                feedRowItems(
                    count = albums.size,
                    columns = feedColumns,
                    keyPrefix = "coui-local-history-",
                    keyOf = { index -> albums[index].albumId },
                ) { index ->
                    val album = albums[index]
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = CouiPageDefaults.horizontalMargin,
                                vertical = CouiWorkCardTokens.RowSpacing / 2,
                            ),
                    ) {
                        CouiLocalHistoryRowCard(
                            album = album,
                            subtitle = couiHistorySubtitle(album, dateFormat),
                            onOpenDetail = { onOpenDetail(album.albumId) },
                            onResume = { onResume(album) },
                            onDelete = { onDelete(album) },
                        )
                    }
                }
                item(key = "coui-local-history-paging") {
                    if (clickPaging) {
                        CouiPagingGroup(
                            page = feed.page,
                            pageCount = feed.pageCount,
                            hasMore = feed.hasMore,
                            onJumpPage = onJumpPage,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    } else {
                        CouiLoadMoreFooter(
                            feed = feed,
                            onRetry = onLoadMore,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CouiCloudWatchHistoryTab(
    loggedIn: Boolean,
    snapshot: SessionListSnapshot<SearchResult>,
    deletingId: String?,
    clickPaging: Boolean,
    feedColumns: Int,
    listState: LazyListState,
    innerPadding: PaddingValues,
    onOpenLogin: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onJumpPage: (Int) -> Unit,
    onOpenDetail: (String) -> Unit,
    onDelete: (SearchResult) -> Unit,
) {
    val feed = snapshot.feed
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .readableWidth()
            .consumeWindowInsets(innerPadding),
        contentPadding = innerPadding,
        overscrollEffect = rememberCouiOverscrollEffect(),
    ) {
        if (!loggedIn) {
            item(key = "coui-cloud-history-login") {
                CouiFeedLoginGroup(
                    message = "登录后即可查看账号同步的云端观看记录",
                    onOpenLogin = onOpenLogin,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
            }
            return@LazyColumn
        }
        when (val current = snapshot.state) {
            ListLoadState.Loading -> item(key = "coui-cloud-history-loading") {
                CouiLoadingGroup(
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    text = "正在加载云端记录…",
                )
            }
            is ListLoadState.Failed -> item(key = "coui-cloud-history-error") {
                CouiScreenFailureGroup(
                    message = current.message,
                    expired = current.sessionExpired,
                    onRetry = onRetry,
                    onOpenLogin = onOpenLogin,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
            }
            ListLoadState.Loaded -> {
                val items = feed.items
                if (items.isEmpty()) {
                    item(key = "coui-cloud-history-empty") {
                        CouiEmptyGroup(
                            text = "暂无云端观看记录，登录状态下阅读漫画后会自动同步到这里",
                            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        )
                    }
                } else {
                    item(key = "coui-cloud-top-spacer") {
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                    feedRowItems(
                        count = items.size,
                        columns = feedColumns,
                        keyPrefix = "coui-cloud-history-",
                        keyOf = { index -> items[index].id },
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
                                onClick = { onOpenDetail(item.id) },
                                albumId = item.id,
                                subtitle = item.authors.authorNames(),
                                category = item.category,
                                textEndPadding = 8.dp,
                                trailing = {
                                    CouiHistoryDeleteIconButton(
                                        contentDescription = "删除观看记录",
                                        enabled = deletingId != item.id,
                                        onClick = { onDelete(item) },
                                    )
                                },
                            )
                        }
                    }
                    item(key = "coui-cloud-history-paging") {
                        if (clickPaging) {
                            CouiPagingGroup(
                                page = feed.page,
                                pageCount = feed.pageCount,
                                hasMore = feed.hasMore,
                                onJumpPage = onJumpPage,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        } else {
                            CouiLoadMoreFooter(
                                feed = feed,
                                onRetry = onLoadMore,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 本地记录行卡：整卡点击进作品详情，内容底部保留紧凑的「继续阅读」胶囊入口，
 * 行尾独立删除图标避免误触，横向空间充裕不挤压文字。
 */
@Composable
private fun CouiLocalHistoryRowCard(
    album: HistoryAlbum,
    subtitle: String,
    onOpenDetail: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit,
) {
    CouiWorkRowCard(
        coverUrl = album.latest.coverUrl,
        title = album.latest.title.ifBlank { "#${album.albumId}" },
        onClick = onOpenDetail,
        albumId = album.albumId,
        subtitle = subtitle,
        textEndPadding = 8.dp,
        trailing = {
            CouiHistoryDeleteIconButton(
                contentDescription = "删除该作品记录",
                enabled = true,
                onClick = onDelete,
            )
        },
    ) {
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CouiHeaderCapsuleAction(
                text = "继续阅读",
                tinted = true,
                onClick = onResume,
            )
        }
    }
}

/** 行尾紧凑删除图标按钮：独立消费点击，不触发整卡跳转。 */
@Composable
private fun CouiHistoryDeleteIconButton(
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val scheme = CouiKitTheme.colorScheme
    Box(
        modifier = Modifier
            .padding(end = 10.dp)
            .couiPressable(
                shape = CircleShape,
                backgroundColor = scheme.container,
                enabled = enabled,
                minTouchTarget = CouiMinTouchTarget,
                onClick = onClick,
            )
            .size(30.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = CouiIcons.Close,
            contentDescription = contentDescription,
            modifier = Modifier.size(14.dp),
            tint = scheme.onSurfaceVariant,
        )
    }
}

/** 聚合行副标题：共读话数 + 最近阅读时间。 */
private fun couiHistorySubtitle(
    album: HistoryAlbum,
    dateFormat: DateTimeFormatter,
): String = "共读 " + album.chapters + " 话 · " + formatEpochMillis(album.latest.updatedAt, dateFormat)
