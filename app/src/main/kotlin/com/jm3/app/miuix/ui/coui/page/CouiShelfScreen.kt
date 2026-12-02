// SPDX-License-Identifier: Apache-2.0

package com.jm3.app.miuix.ui.coui.page

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogPlacement
import com.itos.coui.dialog.Dialog
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.scroll.rememberCouiOverscrollEffect
import com.itos.coui.theme.CouiTheme as CouiKitTheme
import com.jm3.app.miuix.ScreenDeps
import com.jm3.app.miuix.data.download.textRes
import com.jm3.app.miuix.ui.LocalWideLayout
import com.jm3.app.miuix.ui.coui.component.CouiEmptyGroup
import com.jm3.app.miuix.ui.coui.component.CouiLoadMoreFooter
import com.jm3.app.miuix.ui.coui.component.CouiLoadingGroup
import com.jm3.app.miuix.ui.coui.component.CouiMinTouchTarget
import com.jm3.app.miuix.ui.coui.component.CouiScreenScaffold
import com.jm3.app.miuix.ui.coui.component.CouiWorkCardTokens
import com.jm3.app.miuix.ui.coui.component.CouiWorkGridCard
import com.jm3.app.miuix.ui.coui.component.couiDestructiveConfirmAction
import com.jm3.app.miuix.ui.coui.component.couiDialogMaterial
import com.jm3.app.miuix.ui.coui.component.couiPressable
import com.jm3.app.miuix.ui.coui.component.rememberCouiScreenScrollBehavior
import com.jm3.app.miuix.ui.coui.component.rememberRetainedTarget
import com.jm3.app.miuix.ui.coui.icon.CouiIcons
import com.jm3.app.miuix.ui.coui.theme.CouiTheme
import com.jm3.app.miuix.ui.readableWidth
import com.jm3.app.miuix.ui.route.AppRoutes
import com.jm3.app.miuix.ui.shelf.SHELF_DELETE_CONFIRM
import com.jm3.app.miuix.ui.shelf.SHELF_DELETE_DISMISS
import com.jm3.app.miuix.ui.shelf.SHELF_DELETE_TITLE
import com.jm3.app.miuix.ui.shelf.SHELF_TITLE
import com.jm3.app.miuix.ui.shelf.rememberShelfScaffoldState
import com.jm3.app.miuix.ui.shelf.shelfAlbumId
import com.jm3.app.miuix.ui.shelf.shelfDeleteMessage
import com.jm3.app.miuix.ui.shelf.shelfSummary
import com.jm3.core.CoverLocator
import com.jm3.core.download.DownloadRow
import com.jm3.core.download.presentRow
import top.yukonga.miuix.kmp.basic.Icon

/**
 * 本地书架（COUI 栅格版）：参数与旧 Miuix 页一比一，数据完全来自本机下载管理器，
 * 队列更新事件驱动刷新，封面域名整屏只取一次。
 *
 * 下载列表是本机全量快照、没有分页，页脚固定为「已经到底了」，
 * 主操作按 presentRow 的判定收敛为整卡点击（打开 / 暂停 / 续传 / 重试）。
 */
@Composable
internal fun CouiShelfScreen(
    deps: ScreenDeps,
    onBack: () -> Unit,
    nav: AppRoutes,
) {
    CouiTheme {
        val listState = rememberLazyListState()
        val columns = LocalWideLayout.current.gridColumns

        // 账本订阅、封面域名、主操作分派与删除确认都在共享骨架上；这里只读状态、只画卡片
        val shelf = rememberShelfScaffoldState(deps)
        val records = shelf.records
        val pendingDeleteRecord = shelf.pendingDeleteRecord
        val imageHost = shelf.imageHost
        // 首帧还没拿到下载快照：先给加载态，避免空列表一闪
        val loaded = shelf.loaded

        val scrollBehavior = rememberCouiScreenScrollBehavior(
            canScroll = { listState.canScrollForward || listState.canScrollBackward },
        )

        CouiScreenScaffold(
            title = SHELF_TITLE,
            onBack = onBack,
            scrollBehavior = scrollBehavior,
        ) { innerPadding ->
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .readableWidth()
                    .consumeWindowInsets(innerPadding),
                contentPadding = innerPadding,
                overscrollEffect = rememberCouiOverscrollEffect(),
            ) {
                when {
                    !loaded -> item(key = "coui-shelf-loading") {
                        CouiLoadingGroup(modifier = Modifier.fillMaxWidth().padding(top = 24.dp))
                    }

                    records.isEmpty() -> item(key = "coui-shelf-empty") {
                        CouiEmptyGroup(
                            text = "暂无下载，在详情页点下载按钮，章节会出现在这里",
                            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                        )
                    }

                    else -> {
                        val rowCount = (records.size + columns - 1) / columns
                        items(
                            count = rowCount,
                            key = { rowIndex -> "coui-shelf-row-" + records[rowIndex * columns].photoId },
                        ) { rowIndex ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = CouiPageDefaults.horizontalMargin,
                                        end = CouiPageDefaults.horizontalMargin,
                                        bottom = CouiWorkCardTokens.GridSpacing,
                                    ),
                                horizontalArrangement = Arrangement.spacedBy(CouiWorkCardTokens.GridSpacing),
                            ) {
                                for (col in 0 until columns) {
                                    val idx = rowIndex * columns + col
                                    Box(modifier = Modifier.weight(1f)) {
                                        if (idx < records.size) {
                                            val record = records[idx]
                                            val albumId = shelfAlbumId(record)
                                            val coverUrl = remember(albumId, imageHost) {
                                                albumId?.let { CoverLocator.of(imageHost).cover(it, "_3x4") }
                                            }
                                            // 标签、进度条口径与主操作全部由 :core 的 presentRow 判定，这里只做渲染
                                            val row = presentRow(record)
                                            val label = stringResource(row.label.textRes())
                                            CouiShelfCard(
                                                title = record.title.ifBlank { record.photoId },
                                                coverUrl = coverUrl,
                                                albumId = albumId,
                                                row = row,
                                                subtitle = shelfSummary(record, row, label),
                                                onClick = {
                                                    if (shelf.performPrimaryAction(record, row)) {
                                                        nav.reader(record.photoId, albumId)
                                                    }
                                                },
                                                onDelete = { shelf.requestDelete(record) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        item(key = "coui-shelf-footer") {
                            // 本机快照无分页，页脚只表达「已到底」这一态
                            CouiLoadMoreFooter(
                                loading = false,
                                error = null,
                                endReached = true,
                                onRetry = {},
                            )
                        }
                    }
                }
            }
        }

        val toDelete = rememberRetainedTarget(pendingDeleteRecord)
        if (toDelete != null) {
            Dialog(
                onDismissRequest = { shelf.dismissDelete() },
                visible = pendingDeleteRecord != null,
                material = couiDialogMaterial(),
                title = SHELF_DELETE_TITLE,
                message = shelfDeleteMessage(toDelete),
                placement = CouiDialogPlacement.Center,
                confirmAction = couiDestructiveConfirmAction(
                    text = SHELF_DELETE_CONFIRM,
                    onClick = { shelf.confirmDelete() },
                ),
                dismissAction = CouiDialogAction(
                    text = SHELF_DELETE_DISMISS,
                    onClick = { shelf.dismissDelete() },
                ),
            )
        }
    }
}

/** 书架卡：整卡点击执行 presentRow 判定的主操作，右上角角标删除，未完成显示进度条；禁用 Hero 避免污染详情飞行源表。 */
@Composable
private fun CouiShelfCard(
    title: String,
    coverUrl: String?,
    albumId: String?,
    row: DownloadRow,
    subtitle: String,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = CouiKitTheme.colorScheme
    CouiWorkGridCard(
        title = title,
        coverUrl = coverUrl,
        onClick = onClick,
        albumId = albumId,
        enableHero = false,
        coverContentDescription = title,
        subtitle = subtitle,
        badge = {
            CouiShelfDeleteBadge(
                contentDescription = "删除 " + title,
                onClick = onDelete,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(CouiWorkCardTokens.BadgeInset),
            )
        },
        footer = {
            if (row.showsProgressBar) {
                CouiShelfProgress(
                    donePages = row.donePages,
                    total = row.total,
                    container = scheme.container,
                    accent = scheme.accent,
                )
            }
        },
    )
}

/** 下载进度：3dp 细条，比例按 presentRow 夹取过的页码算。 */
@Composable
private fun ColumnScope.CouiShelfProgress(
    donePages: Int,
    total: Int,
    container: androidx.compose.ui.graphics.Color,
    accent: androidx.compose.ui.graphics.Color,
) {
    val fraction = if (total > 0) (donePages.toFloat() / total).coerceIn(0f, 1f) else 0f
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp)
            .height(3.dp)
            .clip(CircleShape)
            .background(container),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .fillMaxHeight()
                .background(accent),
        )
    }
}

/** 栅格格卡右上角的删除角标：落在封面点击区里，自己消费点击，不触发整卡主操作。 */
@Composable
private fun CouiShelfDeleteBadge(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = CouiKitTheme.colorScheme
    Box(
        modifier = modifier
            .couiPressable(
                shape = CircleShape,
                backgroundColor = scheme.container,
                minTouchTarget = CouiMinTouchTarget,
                onClick = onClick,
            )
            .size(28.dp),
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
