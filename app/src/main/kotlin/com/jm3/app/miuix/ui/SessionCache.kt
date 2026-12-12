package com.jm3.app.miuix.ui

import androidx.compose.runtime.mutableStateMapOf
import com.jm3.core.model.BrowseOrder
import com.jm3.core.model.BrowseTime
import com.jm3.core.model.DailyCheckInStatus
import com.jm3.core.model.SearchResult
import com.jm3.core.model.SearchScope
import com.jm3.core.paging.PagedFeed
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 一份列表的加载状态：首页发现流、首页搜索结果、浏览页结果共用同一套三态。
 *
 * 三处原本各写一份同形的 sealed 类型，判空分支也跟着各写一遍；合并成一个类型后，
 * 列表底部、错误页、加载态这些共用渲染只需要认这一种状态。
 */
internal sealed interface ListState {
    data object Loading : ListState
    data class Loaded(val feed: PagedFeed<SearchResult>) : ListState
    data class Failed(
        val message: String,
        val sessionExpired: Boolean = false,
    ) : ListState
}

/**
 * 列表在会话里的身份：缓存靠它判断「这次回来的是不是同一份结果」。
 *
 * 键只描述屏幕自己看得见的查询语义；账号维度由 [SessionCache] 在键前补一层，
 * 屏幕不需要（也不应该）知道当前是哪个账号在加载。
 *
 * 首页发现流与搜索结果各占一格；浏览页按筛选口径（[BrowsePageKey]）认人，
 * 同一模式换了筛选条件就是另一份结果，回来必须重新请求；独立搜索页按查询词、
 * 范围与排序口径认人。
 */
internal sealed interface SessionListKey {
    data object HomeFeed : SessionListKey
    data object HomeSearch : SessionListKey
    data class Browse(val pageKey: BrowsePageKey) : SessionListKey
    data class BrowseTag(val keyword: String, val order: BrowseOrder) : SessionListKey
    data object WeeklyUpdates : SessionListKey
    data class Search(
        val query: String,
        val scope: SearchScope,
        val order: BrowseOrder,
        val time: BrowseTime,
    ) : SessionListKey
}

/** 构造标签检索在 [SessionCache] 中的缓存键；空白检索词不入缓存。 */
internal fun browseTagCacheKey(keyword: String?, order: BrowseOrder): SessionListKey.BrowseTag? =
    normalizeBrowseTagKeyword(keyword)?.let { SessionListKey.BrowseTag(it, order) }

/**
 * 浏览页的筛选口径。
 *
 * 四个值直接取筛选条持有的原始值，不做 filter() 那套归一化：切页回来时它们会被 rememberSaveable 原样还原，
 * 缓存才命中；归一化抹平了两种模式真正关心的字段差异，反而更容易认错。
 */
internal data class BrowsePageKey(
    val mode: BrowseMode,
    val category: String,
    val order: String,
    val time: String,
)

/**
 * 首页侧栏数据：连载更新、热门标签、随便看看。
 *
 * 三份数据一起到达、一起清空，合成一份既少三个字段，也让「侧栏是否为空」只判一次。
 */
internal data class HomeSideData(
    val hotTags: List<String> = emptyList(),
    val serialUpdates: List<SearchResult> = emptyList(),
    val randomPicks: List<SearchResult> = emptyList(),
    val rankPicks: List<SearchResult> = emptyList(),
) {
    /** 四份都空时首屏不需要再请求侧栏。 */
    val isEmpty: Boolean
        get() = hotTags.isEmpty() && serialUpdates.isEmpty() && randomPicks.isEmpty() && rankPicks.isEmpty()
}

/**
 * 跨页共享的喜欢状态：阅读页与详情页读写同一份，避免一边切换后另一边仍显示旧值。
 *
 * 只在用户本进程内明确切换过时记值；未记过时调用方回落到服务端返回的 liked。
 * 用快照映射：详情页在组合期读取，值变化能直接驱动图标刷新。
 */
internal class AlbumEngagementStore {

    private val likedAlbums = mutableStateMapOf<String, Boolean>()

    fun likedOf(albumId: String): Boolean? = likedAlbums[albumId]

    fun setLiked(albumId: String, liked: Boolean) {
        likedAlbums[albumId] = liked
    }

    fun clear() {
        likedAlbums.clear()
    }
}

/**
 * 列表结果的会话级读写面：列表编排（[com.jm3.app.miuix.ui.list.SessionListLoader]）只认这四个动作，
 * 缓存怎么存、存哪里与它无关。
 *
 * 按条目类型参数化：缓存里只允许放已落定的分页快照（[SessionCache.remember] 的规矩），读面因此不给
 * Loading/Failed 留位置——写不进去，也就不会被读出来。参数 T 让「同一条目类型的 loader 才能拿这份缓存」
 * 在编译期成立；把 `PagedFeed<SearchResult>` 硬转成泛型 T 的那种写法在这里不成立。
 */
internal interface ListStateCache<T> {

    /** 该身份下已落定的分页快照；没有就返回 null。 */
    fun read(key: SessionListKey): PagedFeed<T>?

    /** 记一份已落定的快照；实现在这里抹掉在途/重试标记，页脚状态属于那一次请求，不进缓存。 */
    fun write(key: SessionListKey, feed: PagedFeed<T>)

    /** 作废该身份的结果。 */
    fun forget(key: SessionListKey)

    /** 该身份下是否已有可用结果。 */
    fun hasPage(key: SessionListKey): Boolean
}

/**
 * 真正的缓存条目身份：账号维度由缓存自己补，屏幕构造的键只描述查询语义。
 *
 * 未登录归入 uid 为 null 的那一仓，与任何登录账号都不互通。
 */
private data class AccountScopedKey(val uid: String?, val key: SessionListKey)

/**
 * 会话级列表缓存，全应用一个实例（由组装根持有，经屏幕依赖容器注入）。
 *
 * 页面数据是 remember 的：切 tab 或点进详情再回来，Compose 会销毁整棵页面，回来只剩一个 Loading 项，
 * LazyList 会把恢复的滚动索引钳到 0，用户就回到了列表顶部。这里按身份留一份已加载的结果，回来首帧就能铺满列表。
 *
 * 条目按「账号 + 键」分仓：换账号回来读到的必须是自己那一仓，上一账号的列表快照不能顶上来。
 * 账号读面由依赖容器在构造期绑定，每次读写都重新取当前值，账号切换后旧仓自然不再命中。
 *
 * 只留加载成功的结果：Loading 与 Failed 落进来，只会让下次回来先闪一下旧错误，不如让页面重新请求。
 * 页面自己的当前状态仍由 Composable 持有，失败态才显示得出来。
 */
internal class SessionCache : ListStateCache<SearchResult> {

    private var currentUid: () -> String? = { null }

    private val entries = mutableMapOf<AccountScopedKey, ListState>()

    /** 跨页喜欢状态；退出登录时与列表缓存一起作废。 */
    val engagement = AlbumEngagementStore()

    /** 首页侧栏数据；与分页列表无关，整份替换。 */
    var homeSide: HomeSideData = HomeSideData()

    /** 绑定当前账号读面：由依赖容器在构造期注入账号域的实时读值。 */
    fun bindAccount(readUid: () -> String?) {
        currentUid = readUid
    }

    private fun scoped(key: SessionListKey): AccountScopedKey =
        AccountScopedKey(uid = currentUid()?.trim()?.takeIf { it.isNotEmpty() }, key = key)

    /** 该账号当前会话缓存的签到状态与已确认签到日。 */
    data class CachedCheckInState(
        val status: DailyCheckInStatus?,
        val checkedInOn: LocalDate?,
        val fetchedOn: LocalDate? = checkedInOn,
    )

    private val checkInStates = mutableMapOf<String, CachedCheckInState>()

    fun checkInOf(uid: String): CachedCheckInState? =
        uid.trim().takeIf { it.isNotEmpty() }?.let { checkInStates[it] }

    /** 仅返回同一天内缓存的签到快照；跨过午夜后视为过期并返回 null。 */
    fun checkInForToday(uid: String, today: LocalDate): CachedCheckInState? =
        checkInOf(uid)?.takeIf { it.fetchedOn == today || it.checkedInOn == today }

    fun rememberCheckIn(
        uid: String,
        status: DailyCheckInStatus?,
        checkedInOn: LocalDate?,
        fetchedOn: LocalDate? = checkedInOn,
    ) {
        val normalizedUid = uid.trim()
        if (normalizedUid.isEmpty()) return
        if (status == null && checkedInOn == null) {
            checkInStates.remove(normalizedUid)
        } else {
            checkInStates[normalizedUid] = CachedCheckInState(
                status = status,
                checkedInOn = checkedInOn,
                fetchedOn = fetchedOn,
            )
        }
    }

    /** 该身份下已加载的结果；没有返回 null（首页用它区分「没搜过」与「搜出来是空的」）。 */
    fun stateOrNull(key: SessionListKey): ListState? = entries[scoped(key)]

    /** [ListStateCache.read]：只交出已落定的分页快照；返回 null 即「这个身份没加载过」。 */
    override fun read(key: SessionListKey): PagedFeed<SearchResult>? =
        (stateOrNull(key) as? ListState.Loaded)?.feed

    /** [ListStateCache.write]：成功落定才进缓存，Loading/Failed 的筛除与快照归一化都留在 [remember]。 */
    override fun write(key: SessionListKey, feed: PagedFeed<SearchResult>) {
        remember(key, ListState.Loaded(feed))
    }

    /** 该身份下是否已有可用结果。 */
    override fun hasPage(key: SessionListKey): Boolean = entries[scoped(key)] is ListState.Loaded

    /**
     * 只记加载成功的结果：其余状态落进来，下次回来只会先闪一下旧加载态或旧错误。
     *
     * 记的是稳定快照：在途/失败标记描述的是页面这一次请求，缓存下来只会在下次回来时永远转圈。
     */
    fun remember(key: SessionListKey, state: ListState) {
        val entry = scoped(key)
        if (state is ListState.Loaded) {
            entries[entry] = ListState.Loaded(state.feed.copy(loadingMore = false, loadMoreFailed = false))
        } else {
            entries.remove(entry)
        }
    }

    override fun forget(key: SessionListKey) {
        entries.remove(scoped(key))
    }

    /**
     * 分页模式变化后作废列表结果：旧模式下已追加的内容不能按新语义展示，所有账号仓一并作废；
     * 侧栏数据与此无关，保留。
     */
    fun forgetPages() {
        entries.clear()
    }

    /** 退出登录等场景整份清空。 */
    fun clear() {
        entries.clear()
        homeSide = HomeSideData()
        checkInStates.clear()
        engagement.clear()
    }

    private val _watchHistoryVersion = MutableStateFlow(0L)

    /** 云端观看记录成功上报后的递增版本号：通知云端页按需刷新，避免早于网络上报完成抢刷。 */
    val watchHistoryVersion: StateFlow<Long> = _watchHistoryVersion.asStateFlow()

    /** 标记云端观看记录已更新，唤醒激活态云端记录页按需刷新。 */
    fun markWatchHistoryUpdated() {
        _watchHistoryVersion.update { it + 1L }
    }
}
