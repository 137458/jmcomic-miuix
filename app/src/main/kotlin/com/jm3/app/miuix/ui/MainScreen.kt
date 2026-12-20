package com.jm3.app.miuix.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import com.jm3.app.miuix.ScreenDeps
import com.jm3.app.miuix.ui.glass.IosLiquidGlassNavigationBar
import com.jm3.app.miuix.ui.glass.LocalFloatingBarContentPadding
import com.jm3.app.miuix.ui.glass.LocalGlassBottomBarTokens
import com.jm3.app.miuix.ui.glass.layerBackdropSource
import com.jm3.app.miuix.ui.mainscreen.MainTab
import com.jm3.app.miuix.ui.mainscreen.MainTabBadge
import com.jm3.app.miuix.ui.mainscreen.mainContentWidthDp
import com.jm3.app.miuix.ui.mainscreen.mainTabBadge
import com.jm3.app.miuix.ui.mainscreen.rememberMainScaffoldState
import com.jm3.app.miuix.ui.mainscreen.resolveMainBarLayout
import com.jm3.app.miuix.ui.route.AppRoutes
import com.jm3.app.miuix.ui.glass.rememberBlurBackdrop
import com.jm3.core.settings.BottomBarForm

import com.jm3.core.download.activeDownloadCount
import com.jm3.core.session.UnreadBadge
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.NavigationItem
import top.yukonga.miuix.kmp.basic.NavigationRail
import top.yukonga.miuix.kmp.basic.NavigationRailItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.rememberNavigationRailState
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Contacts
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.HomeScreen
import top.yukonga.miuix.kmp.icon.symbol.Playlist
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.toImageVector
import kotlin.math.roundToInt

/** 分页图标属于皮肤视觉，不进共享骨架。 */
private fun tabIcon(tab: MainTab): VariableSymbol = when (tab) {
    MainTab.HOME -> MiuixIcons.Symbol.HomeScreen
    MainTab.CATEGORY -> MiuixIcons.Symbol.GridView
    MainTab.RANK -> MiuixIcons.Symbol.Playlist
    MainTab.MINE -> MiuixIcons.Symbol.Contacts
}

@Composable
internal fun MainScreen(
    deps: ScreenDeps,
    unreadBadge: UnreadBadge,
    snackbarHostState: SnackbarHostState,
    nav: AppRoutes,
) {
    // 选页与启动接线（拉起下载队列、登录态变化刷未读）都在共享骨架里
    val state = rememberMainScaffoldState(deps = deps, unreadBadge = unreadBadge)
    val tab = state.tab
    val tabIcons = remember { MainTab.entries.map { tabIcon(it).toImageVector() } }
    // 下载队列进度在“我的”页可见，底栏用角标提示在途任务；在途判定只由 :core 的状态语义给出
    val downloads by deps.downloadManager.queue.updates.collectAsState()
    val activeDownloads = downloads.activeDownloadCount()
    val unread by unreadBadge.count.collectAsState()

    // 未读优先显示数字；无未读时用圆点提示在途下载
    fun badgeFor(item: MainTab): (@Composable () -> Unit)? = when (
        val badge = mainTabBadge(tab = item, unread = unread, activeDownloads = activeDownloads)
    ) {
        MainTabBadge.None -> null
        is MainTabBadge.Unread -> {
            { Badge { Text(text = badge.text) } }
        }
        MainTabBadge.Downloads -> {
            { Badge() }
        }
    }

    // 弹窗层必须压在悬浮底栏之上：Miuix 的 Overlay* 默认注册到最外层 Scaffold 的弹窗层，
    // 而底栏画在 Scaffold 之后。这里套一层只承载弹窗层的 Scaffold，容器与内边距都不参与布局。
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { _ ->
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val widthDp = maxWidth.toLayoutDpInt()
            val heightDp = maxHeight.toLayoutDpInt()
            // 宽屏导航偏好与底栏 token 同源：600dp 以下设置项不可见，布局一律按底栏渲染；
            // 宽高都达 600dp 时未设置默认侧栏，矮横屏或用户显式选底栏时回落底栏。
            val barLayout = remember(
                deps.wideScreenNavigation,
                deps.bottomBarSize,
                deps.bottomBarForm,
                widthDp,
                heightDp,
            ) {
                resolveMainBarLayout(
                    wideScreenNavigation = deps.wideScreenNavigation,
                    explicitSize = deps.bottomBarSize,
                    explicitForm = deps.bottomBarForm,
                    widthDp = widthDp,
                    heightDp = heightDp,
                )
            }
            val barTokens = barLayout.tokens
            // 侧栏只占横向空间，底部净空留给系统栏；底栏（含宽屏）按 token 扣除
            val useRail = barLayout.useRail
            // 侧栏展开/收起由库的连续动画驱动，占宽随时变化。正文的限宽留白必须按侧栏之外的
            // 剩余宽度推导：直接拿窗口宽度算，限宽后的内容列会在窗口里整体右偏半个侧栏。
            // 这里量一次侧栏实际宽度（dp）再下发，页面本身不需要知道侧栏存在。
            val density = LocalDensity.current
            var railWidthDp by remember { mutableIntStateOf(0) }
            val contentLayout = railAwareWideLayout(
                availableWidthDp = mainContentWidthDp(
                    widthDp = widthDp,
                    useRail = useRail,
                    railWidthDp = railWidthDp,
                ),
            )
            // 底栏玻璃采样源：设备不支持 RuntimeShader 时返回 null，底栏自动降级为实色
            val backdrop = rememberBlurBackdrop()
            // 主框架展示底栏时给列表提供底部净空，内容其余部分穿透底栏持续被采样；
            // 侧栏归零与底栏按 token 让位的判定收敛在 BottomSpacing，主屏与 GlassScaffold 不再各算一套
            CompositionLocalProvider(
                LocalFloatingBarContentPadding provides
                    mainBottomBarClearanceDp(useRail, barTokens.contentPadding.value).dp,
                LocalGlassBottomBarTokens provides barTokens,
                LocalWideLayout provides contentLayout,
            ) {
                Scaffold(
                    snackbarHost = { GlassSnackbarHost(state = snackbarHostState, backdrop = backdrop) },
                ) { innerPadding ->
                    // 顶栏玻璃要采样状态栏背后的内容：这里只让出手势条与侧边安全区，状态栏高度
                    // 不由外层让位，改由各页 TopAppBar 自己补（对应的 inset 也不能消费）。
                    // 否则内容整体下移一个状态栏高度，状态栏那条只剩外层 Surface 实色，玻璃会出现硬边。
                    val layoutDirection = LocalLayoutDirection.current
                    val tabContentPadding = PaddingValues(
                        start = innerPadding.calculateStartPadding(layoutDirection),
                        end = innerPadding.calculateEndPadding(layoutDirection),
                        bottom = innerPadding.calculateBottomPadding(),
                    )
                    // 消费父 Scaffold 的非顶部内边距，避免各 tab 自己的 Scaffold 重复应用系统栏 insets。
                    Row(
                        modifier = Modifier.fillMaxSize()
                            .padding(tabContentPadding)
                            .consumeWindowInsets(tabContentPadding),
                    ) {
                        if (useRail) {
                            // 可展开/收起侧栏：展开宽度由库的连续动画驱动，收起时只留图标
                            val railState = rememberNavigationRailState()
                            NavigationRail(
                                modifier = Modifier.onSizeChanged {
                                    railWidthDp = (it.width / density.density).roundToInt()
                                },
                                state = railState,
                                header = {
                                    IconButton(
                                        onClick = { railState.toggle() },
                                        minWidth = 48.dp,
                                        minHeight = 48.dp,
                                    ) {
                                        val railToggleIcon = remember(railState.isExpanded) {
                                            if (railState.isExpanded) {
                                                MiuixIcons.Symbol.ChevronBackward.toImageVector()
                                            } else {
                                                MiuixIcons.Symbol.ChevronForward.toImageVector()
                                            }
                                        }
                                        Icon(
                                            imageVector = railToggleIcon,
                                            contentDescription = if (railState.isExpanded) "收起侧栏" else "展开侧栏",
                                        )
                                    }
                                },
                            ) {
                                MainTab.entries.forEachIndexed { index, item ->
                                    NavigationRailItem(
                                        selected = tab == index,
                                        onClick = { state.selectTab(index) },
                                        icon = tabIcons[index],
                                        label = item.label,
                                        badge = badgeFor(item),
                                    )
                                }
                            }
                        }
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            // 内容层同时是玻璃采样源；列表经 contentPadding 让出底栏，其余内容可滚到胶囊下方
                            // 各页的 rememberSaveable 状态（例如列表滚动位置）会随组合销毁在切页时丢失，
                            // 先按 tab 交给 state holder 保管，切回来时再还原。
                            val saveableStateHolder = rememberSaveableStateHolder()
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .layerBackdropSource(backdrop),
                            ) {
                                AnimatedContent(
                                    targetState = tab,
                                    transitionSpec = {
                                        fadeIn(animationSpec = tween(180, easing = LinearEasing)) +
                                            scaleIn(initialScale = 0.98f, animationSpec = tween(220, easing = FastOutSlowInEasing)) togetherWith
                                            fadeOut(animationSpec = tween(140, easing = LinearEasing))
                                    },
                                    label = "MainTabTransition",
                                    modifier = Modifier.fillMaxSize(),
                                ) { currentTab ->
                                    // 键直接取 targetState 的 tab 索引，两处同源；转场期间新旧两页并存时键也唯一
                                    saveableStateHolder.SaveableStateProvider(currentTab) {
                                        when (currentTab) {
                                            0 -> HomeScreen(
                                                deps = deps,
                                                nav = nav,
                                            )
                                            1 -> BrowseScreen(
                                                deps = deps,
                                                mode = BrowseMode.CATEGORY,
                                                nav = nav,
                                            )
                                            2 -> BrowseScreen(
                                                deps = deps,
                                                mode = BrowseMode.RANK,
                                                nav = nav,
                                            )
                                            else -> MineScreen(
                                                deps = deps,
                                                unreadBadge = unreadBadge,
                                                snackbarHostState = snackbarHostState,
                                                nav = nav,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (!useRail) {
                    if (barTokens.form == BottomBarForm.DOCKED) {
                        MiuixDockedNavigationBar(
                            items = MainTab.entries.mapIndexed { index, item ->
                                MiuixDockedNavItem(label = item.label, icon = tabIcons[index])
                            },
                            selectedIndex = tab,
                            onSelect = state::selectTab,
                            badge = { index -> MainTab.entries.getOrNull(index)?.let(::badgeFor) },
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    } else {
                        // 液态玻璃胶囊底栏：浮在内容之上以采样页面背景，宽度由内容与官方规范上限决定。
                        // 必须与内容同处 token provider：三层渲染与图标字号都读 LocalGlassBottomBarTokens，
                        // 放到 provider 之外只会永远拿到默认 StandardFloating，尺寸/形态档全部失效。
                        IosLiquidGlassNavigationBar(
                            items = MainTab.entries.mapIndexed { index, item ->
                                NavigationItem(label = item.label, icon = tabIcons[index])
                            },
                            selectedIndex = tab,
                            onItemClick = state::selectTab,
                            backdrop = backdrop,
                            modifier = Modifier.align(Alignment.BottomCenter),
                            badge = { index -> MainTab.entries.getOrNull(index)?.let(::badgeFor) },
                        )
                    }
                }
            }
        }
    }
}
