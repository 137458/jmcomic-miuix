package com.jm3.app.miuix.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.jm3.app.miuix.ScreenDeps
import com.jm3.app.miuix.ui.components.BackButton
import com.jm3.app.miuix.ui.components.CenteredEmptyState
import com.jm3.app.miuix.ui.components.ErrorScreen
import com.jm3.app.miuix.ui.components.LoadMoreFooter
import com.jm3.app.miuix.ui.components.LoadMoreOnScroll
import com.jm3.app.miuix.ui.components.LoadingScreen
import com.jm3.app.miuix.ui.components.MinTouchTarget
import com.jm3.app.miuix.ui.components.PagerBar
import com.jm3.app.miuix.ui.components.TrackedLazyColumn
import com.jm3.app.miuix.ui.components.overlayDialogMaxWidth
import com.jm3.app.miuix.ui.components.rememberSelectionHaptic
import com.jm3.app.miuix.ui.glass.GlassPullToRefresh
import com.jm3.app.miuix.ui.glass.GlassScaffold
import com.jm3.app.miuix.ui.glass.GlassTopAppBar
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
import com.jm3.app.miuix.ui.route.AppRoutes
import com.jm3.app.miuix.ui.skin.LocalSkin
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
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.SnackbarResult
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Play
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 统一的「观看记录」页（HyperOS 皮肤）：
 * 顶栏双 Tab 承接「本地记录」与「云端记录」，两页均使用紧凑横向行卡 + 宽屏多列排版。
 */
@Composable
internal fun HistoryScreen(
    deps: ScreenDeps,
    onBack: () -> Unit,
    snackbarHostState: SnackbarHostState,
    nav: AppRoutes,
    initialTab: Int = HISTORY_TAB_LOCAL,
) {
    val skin = LocalSkin.current
    val mode = deps.paginationMode
    val clickPaging = mode == PaginationMode.CLICK
    val feedColumns = LocalWideLayout.current.feedColumns
    val scope = rememberCoroutineScope()
    val selectionHaptic = rememberSelectionHaptic()
    val user by deps.account.user.collectAsState()
    val loggedIn = user != null

    var selectedTab by rememberSaveable(initialTab) {
        mutableIntStateOf(initialTab.coerceIn(HISTORY_TAB_LOCAL, HISTORY_TAB_CLOUD))
    }
    val localListState = rememberLazyListState()
    val cloudListState = rememberLazyListState()
    val cloudRefreshState = rememberPullToRefreshState(refreshThreshold = 0.18f)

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

    PaginationModeReloadEffect(mode) { history.loadFirstPage() }

    val albums = remember(history.feed.items) { history.feed.items.groupByAlbum() }
    val dateFormat = rememberDateFormatter()

    val pagerState = rememberSyncedTabPagerState(
        selectedTab = selectedTab,
        pageCount = HISTORY_TABS.size,
        onTabSelected = { next ->
            selectionHaptic()
            selectedTab = next
        },
        useMiuixSpring = true,
    )

    if (!clickPaging) {
        LoadMoreOnScroll(listState = localListState, feed = history.feed, onLoadMore = history::loadMore)
        if (loggedIn && watchSnapshot.state == ListLoadState.Loaded) {
            LoadMoreOnScroll(listState = cloudListState, feed = watchFeed, onLoadMore = watchHistory::loadMore)
        }
    }

    GlassScaffold(
        topBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                GlassTopAppBar(
                    title = HISTORY_SCREEN_TITLE,
                    color = Color.Transparent,
                    navigationIcon = { BackButton(onBack = onBack) },
                    actions = {
                        when {
                            selectedTab == HISTORY_TAB_LOCAL && albums.isNotEmpty() -> {
                                MinTouchTarget(onClick = { history.requestClearConfirm() }) {
                                    TextButton(
                                        text = "清空",
                                        onClick = { history.requestClearConfirm() },
                                        minWidth = 0.dp,
                                        minHeight = 36.dp,
                                    )
                                }
                            }
                            selectedTab == HISTORY_TAB_CLOUD && loggedIn -> {
                                IconButton(
                                    onClick = watchHistory::refresh,
                                    enabled = !watchSnapshot.refreshing,
                                ) {
                                    Icon(
                                        imageVector = MiuixIcons.Refresh,
                                        contentDescription = "刷新云端观看记录",
                                    )
                                }
                            }
                        }
                    },
                )
                GlassChipRow(
                    tabs = HISTORY_TABS,
                    selectedTabIndex = selectedTab,
                    onTabSelected = { next ->
                        selectionHaptic()
                        selectedTab = next
                    },
                )
            }
        },
        snackbarHost = { GlassSnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            if (page == HISTORY_TAB_LOCAL) {
                LocalHistoryTabContent(
                    historyState = history.state,
                    albums = albums,
                    feed = history.feed,
                    pageBusy = history.pageBusy,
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
                if (!loggedIn) {
                    LoginExpiredScreen(
                        onOpenLogin = nav::login,
                        modifier = Modifier.padding(innerPadding),
                    )
                } else {
                    when (val current = watchSnapshot.state) {
                        ListLoadState.Loading -> LoadingScreen(modifier = Modifier.padding(innerPadding))
                        is ListLoadState.Failed -> if (current.sessionExpired) {
                            LoginExpiredScreen(
                                onOpenLogin = nav::login,
                                modifier = Modifier.padding(innerPadding),
                            )
                        } else {
                            ErrorScreen(
                                message = current.message,
                                onRetry = watchHistory::loadFirstPage,
                                modifier = Modifier.padding(innerPadding),
                            )
                        }
                        ListLoadState.Loaded -> {
                            val items = watchFeed.items
                            if (items.isEmpty()) {
                                CenteredEmptyState(
                                    title = "暂无云端观看记录",
                                    hint = "登录状态下阅读漫画后会自动同步到这里",
                                    modifier = Modifier.padding(innerPadding),
                                )
                            } else {
                                GlassPullToRefresh(
                                    isRefreshing = watchSnapshot.refreshing,
                                    onRefresh = watchHistory::refresh,
                                    pullToRefreshState = cloudRefreshState,
                                    contentPadding = innerPadding,
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    TrackedLazyColumn(
                                        state = cloudListState,
                                        contentPadding = innerPadding,
                                        modifier = Modifier.fillMaxSize().readableWidth(),
                                    ) {
                                        feedRowItems(
                                            count = items.size,
                                            columns = feedColumns,
                                            keyPrefix = "watch-history-",
                                            keyOf = { index -> items[index].id },
                                        ) { index ->
                                            val item = items[index]
                                            CloudWatchHistoryCard(
                                                item = item,
                                                deleting = watchHistory.deletingId == item.id,
                                                onOpenDetail = { nav.album(item.id) },
                                                onDelete = { watchHistory.requestDelete(item) },
                                            )
                                        }
                                        item(key = "watch-pagination-footer") {
                                            if (clickPaging) {
                                                PagerBar(
                                                    page = watchFeed.page,
                                                    hasMore = watchFeed.hasMore,
                                                    enabled = !watchFeed.loadingMore,
                                                    onPageChange = { target ->
                                                        val resolved = watchHistory.pageToLoad(target)
                                                        if (resolved != null) {
                                                            scope.launch {
                                                                cloudListState.scrollToItem(0)
                                                                watchHistory.goToPage(resolved)
                                                            }
                                                        }
                                                    },
                                                )
                                            } else {
                                                LoadMoreFooter(
                                                    feed = watchFeed,
                                                    onLoadMore = watchHistory::loadMore,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        OverlayDialog(
            show = history.showClearConfirm,
            maxWidth = overlayDialogMaxWidth(),
            title = "清空本地观看记录",
            cornerRadius = skin.shapes.dialogCorner,
            onDismissRequest = { history.dismissClearConfirm() },
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Text(
                    text = "将删除本机全部本地观看记录，不影响云端记录与已下载章节。",
                    style = MiuixTheme.textStyles.body2,
                )
                Spacer(modifier = Modifier.height(12.dp))
                TextButton(
                    text = "取消",
                    onClick = { history.dismissClearConfirm() },
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    text = if (history.clearing) "清空中…" else "清空",
                    onClick = history::clearAll,
                    enabled = !history.clearing,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        val pendingWatchDelete = watchHistory.pendingDeleteItem
        OverlayDialog(
            show = pendingWatchDelete != null,
            maxWidth = overlayDialogMaxWidth(),
            title = WATCH_DELETE_TITLE,
            cornerRadius = skin.shapes.dialogCorner,
            onDismissRequest = watchHistory::dismissDelete,
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Text(
                    text = pendingWatchDelete?.let(::watchDeleteMessage).orEmpty(),
                    style = MiuixTheme.textStyles.body2,
                )
                Spacer(modifier = Modifier.height(12.dp))
                TextButton(
                    text = WATCH_DELETE_DISMISS,
                    onClick = watchHistory::dismissDelete,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    text = WATCH_DELETE_CONFIRM,
                    onClick = watchHistory::confirmDelete,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun LocalHistoryTabContent(
    historyState: HistoryListState,
    albums: List<HistoryAlbum>,
    feed: PagedFeed<HistoryEntry>,
    pageBusy: Boolean,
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
    when (historyState) {
        HistoryListState.Loading -> LoadingScreen(modifier = Modifier.padding(innerPadding))
        is HistoryListState.Failed -> ErrorScreen(
            message = historyState.message,
            onRetry = onRetry,
            modifier = Modifier.padding(innerPadding),
        )
        HistoryListState.Loaded -> {
            if (albums.isEmpty()) {
                CenteredEmptyState(
                    title = "暂无本地观看记录",
                    hint = "读过的漫画章节会记录在这里",
                    modifier = Modifier.padding(innerPadding),
                )
            } else {
                TrackedLazyColumn(
                    state = listState,
                    contentPadding = innerPadding,
                    modifier = Modifier.fillMaxSize().readableWidth(),
                ) {
                    feedRowItems(
                        count = albums.size,
                        columns = feedColumns,
                        keyPrefix = "local-history-",
                        keyOf = { index -> albums[index].albumId },
                    ) { index ->
                        val album = albums[index]
                        AlbumHistoryCard(
                            album = album,
                            dateFormat = dateFormat,
                            onResume = { onResume(album) },
                            onOpenDetail = { onOpenDetail(album.albumId) },
                            onDelete = { onDelete(album) },
                        )
                    }
                    item(key = "local-pagination-footer") {
                        if (clickPaging) {
                            PagerBar(
                                page = feed.page,
                                hasMore = feed.hasMore,
                                enabled = !pageBusy,
                                onPageChange = onJumpPage,
                            )
                        } else {
                            LoadMoreFooter(feed = feed, onLoadMore = onLoadMore)
                        }
                    }
                }
            }
        }
    }
}

/**
 * 本地记录紧凑行卡：整卡点击进作品详情（与云端 Tab 行为统一），尾部两个图标按钮承接续读与删除，
 * 不再在正文槽位堆叠双 TextButton 撑爆 96dp 封面行高。
 */
@Composable
private fun AlbumHistoryCard(
    album: HistoryAlbum,
    dateFormat: DateTimeFormatter,
    onResume: () -> Unit,
    onOpenDetail: () -> Unit,
    onDelete: () -> Unit,
) {
    WorkRowCard(
        coverUrl = album.latest.coverUrl,
        title = album.latest.title.ifBlank { "#${album.albumId}" },
        onClick = onOpenDetail,
        albumId = album.albumId,
        subtitle = "共读 ${album.chapters} 话 · ${formatEpochMillis(album.latest.updatedAt, dateFormat)}",
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        textEndPadding = 4.dp,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onResume) {
                    Icon(imageVector = MiuixIcons.Play, contentDescription = "继续阅读")
                }
                IconButton(onClick = onDelete) {
                    Icon(imageVector = MiuixIcons.Delete, contentDescription = "删除该作品记录")
                }
            }
        },
    )
}

/** 云端观看记录行卡：与本地记录共用同一套 WorkRowCard 紧凑比例。 */
@Composable
private fun CloudWatchHistoryCard(
    item: SearchResult,
    deleting: Boolean,
    onOpenDetail: () -> Unit,
    onDelete: () -> Unit,
) {
    WorkRowCard(
        coverUrl = item.coverUrl,
        title = item.title,
        onClick = onOpenDetail,
        albumId = item.id,
        subtitle = item.authors.authorNames(),
        category = item.category,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        textEndPadding = 4.dp,
        trailing = {
            IconButton(
                onClick = onDelete,
                enabled = !deleting,
            ) {
                Icon(imageVector = MiuixIcons.Delete, contentDescription = "删除观看记录")
            }
        },
    )
}
