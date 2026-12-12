package com.jm3.core

import com.jm3.core.download.PhotoSource
import com.jm3.core.model.AlbumDetail
import com.jm3.core.model.BrowseFilter
import com.jm3.core.model.BrowseOrder
import com.jm3.core.model.BrowseTime
import com.jm3.core.model.CategoryTree
import com.jm3.core.model.CommentPage
import com.jm3.core.model.CookieSnapshot
import com.jm3.core.model.CreatorAuthorWorks
import com.jm3.core.model.CreatorPage
import com.jm3.core.model.CreatorWork
import com.jm3.core.model.CreatorWorkPage
import com.jm3.core.model.DailyCheckInStatus
import com.jm3.core.model.FavoriteFolderAction
import com.jm3.core.model.FavoritePage
import com.jm3.core.model.FolderOperation
import com.jm3.core.model.ForumScope
import com.jm3.core.model.Jm3Session
import com.jm3.core.model.NotificationPage
import com.jm3.core.model.NovelChapter
import com.jm3.core.model.NovelDetail
import com.jm3.core.model.NovelPage
import com.jm3.core.model.PageImage
import com.jm3.core.model.PhotoPages
import com.jm3.core.model.SearchPage
import com.jm3.core.model.SearchResult
import com.jm3.core.model.SearchScope
import com.jm3.core.model.TagFavorite
import com.jm3.core.model.TaskFilter
import com.jm3.core.model.TaskPage
import com.jm3.core.model.TaskType
import com.jm3.core.model.TrackingPage
import com.jm3.core.model.UserProfile
import com.jm3.core.model.WeeklyPicks
import com.jm3.core.model.WeeklyPicksDetail
import com.jm3.core.settings.Domains
import io.github.jukomu.jmcomic.api.enums.ForumMode
import io.github.jukomu.jmcomic.api.exception.AlbumNotFoundException
import io.github.jukomu.jmcomic.api.model.ForumQuery
import io.github.jukomu.jmcomic.api.model.JmAlbum
import io.github.jukomu.jmcomic.api.model.JmFavoritePage
import io.github.jukomu.jmcomic.api.model.JmUserInfo
import io.github.jukomu.jmcomic.core.JmComic
import io.github.jukomu.jmcomic.core.client.AbstractJmClient
import io.github.jukomu.jmcomic.core.client.impl.JmApiClient
import io.github.jukomu.jmcomic.core.config.JmConfiguration


/**
 * 线路可观测面：现在走哪条线路、探活结果如何、什么时候该换线路。
 *
 * 与内容接口分开，是因为关心点不同：设置页只想知道哪条线路快、点一下重探，
 * 任务页与详情页只想在请求前拿到当前线路名做展示——它们不需要认识内容方法。
 */
interface DomainRoutes {
    /** 当前实际使用的 API 域名；域名未就绪时为 null。 */
    fun usedDomain(): String?

    /** 当前候选 API 域名列表（有序，不阻塞）。 */
    fun candidateDomains(): List<String>

    /** 域名管理器是否已就绪（READY）。未就绪时首个请求会阻塞在库的初始化链上，调用方应等待后再发。 */
    fun domainsReady(): Boolean

    /** 各域名延迟（毫秒）；空表表示尚未探测。 */
    fun domainLatency(): Map<String, Int>

    /** 重新探测全部域名。阻塞调用。 */
    fun reprobeDomains()
}

/**
 * 图片地址面：只关心「去哪取图」的屏幕用这一面。
 *
 * 与内容接口分开，是因为关心点不同：书架、任务页与阅读器只要图片域名和一个相册的封面地址，
 * 不必认识搜索、评论、收藏这些内容方法；实现仍是同一个网关对象，消费侧却可以只依赖这一面。
 */
interface ImageAddressing {
    /** 封面地址；域名未就绪等场景返回 null。 */
    fun coverUrl(albumId: String, size: String = "_3x4"): String?

    /** 图片域名（媒体与 API 同域），用于拼接勋章图等相对路径；未就绪时返回空串。阻塞调用。 */
    fun imageHost(): String
}

interface Jm3Gateway : SessionAuth, PhotoSource, DomainRoutes, ImageAddressing {
    /** 搜索。scope 对应原版搜索类型（站内/作品/作者/标签/登场人物），time 由服务端过滤时间范围。阻塞调用。 */
    fun search(
        text: String,
        page: Int,
        order: BrowseOrder = BrowseOrder.LATEST,
        scope: SearchScope = SearchScope.SITE,
        time: BrowseTime = BrowseTime.ALL,
    ): SearchPage

    /** 最新上架列表。阻塞调用。 */
    fun latest(page: Int): SearchPage

    /** 热门搜索标签；接口不可用时返回空表。阻塞调用。 */
    fun hotTags(): List<String>

    /** 随机推荐。阻塞调用。 */
    fun randomRecommend(): List<SearchResult>

    /** 分类筛选/榜单浏览（categories/filter 接口）。阻塞调用。 */
    fun browse(filter: BrowseFilter, page: Int): SearchPage

    /** 连载更新列表（原版「每周连载更新」域）。阻塞调用。 */
    fun serialization(page: Int): SearchPage

    /** 分类树（一级分类 + 子分类 + 标签区块）。阻塞调用。 */
    fun categoriesList(): CategoryTree

    /** 相册详情（含章节列表）。阻塞调用。 */
    fun album(albumId: String): AlbumDetail

    /** 上报云端观看记录（对应 comic_read）。阻塞调用。 */
    fun recordComicRead(albumId: String)

    /** 相册评论区（只读，一页）。阻塞调用。 */
    fun comments(albumId: String, page: Int = 1): CommentPage

    /** 发表本子评论。阻塞调用。 */
    fun postComment(albumId: String, text: String)

    /** 回复某条评论。阻塞调用。 */
    fun replyComment(albumId: String, text: String, parentCommentId: String)

    /** 论坛列表：全站/漫画评论/闲聊三档。阻塞调用。 */
    fun forum(scope: ForumScope, page: Int = 1): CommentPage

    /** 切换本子点赞（平台不支持取消）。阻塞调用。 */
    fun toggleLike(albumId: String)

    /** 连载追踪状态。阻塞调用。 */
    fun isTracking(albumId: String): Boolean

    /** 切换连载追踪。阻塞调用。 */
    fun setTracking(albumId: String)

    // 鉴权面（login/logout/restoreSession/primeCredentials/forgetCredentials/currentCookies）
    // 由父接口 SessionAuth 声明，见 core/src/main/kotlin/com/jm3/core/SessionAuth.kt。

    /** 收藏列表（folderId=0 全部收藏）。阻塞调用。 */
    fun favorites(page: Int): FavoritePage

    /** 指定收藏夹的收藏列表页。阻塞调用。 */
    fun favorites(folderId: Int, page: Int): FavoritePage

    /** 签到状态（含记录扁平统计）。阻塞调用。 */
    fun dailyCheckInStatus(userId: String): DailyCheckInStatus

    /** 执行当日签到。阻塞调用。 */
    fun dailyCheckIn(userId: String, dailyId: Int)

    /** 每周必看期数列表。阻塞调用。 */
    fun weeklyPicks(): WeeklyPicks

    /** 每周必看某一期的作品集合（接口一次返回全部）。阻塞调用。 */
    fun weeklyPicksDetail(categoryId: String): WeeklyPicksDetail

    /** 站内通知/信箱列表。阻塞调用。 */
    fun notifications(): NotificationPage

    /** 标记单条通知已读/未读。阻塞调用。 */
    fun markNotification(id: String, read: Boolean)

    /** 连载追踪列表。阻塞调用。 */
    fun trackingList(page: Int): TrackingPage

    /** 成就/任务列表（type=称号/勋章，filter=我的/全部）。阻塞调用。 */
    fun tasks(type: TaskType, filter: TaskFilter): TaskPage

    /**
     * 切换当前佩戴的称号或勋章。成功返回 null，失败返回服务端提示。阻塞调用。
     *
     * 对应原版 POST tasks：`{ type, uid, task_id }`，称号与勋章共用同一入口。
     */
    fun claimTask(type: TaskType, uid: String, taskId: String): String?

    /** 个人资料。阻塞调用。 */
    fun userProfile(uid: String): UserProfile

    /** 编辑个人资料并返回更新后的资料。阻塞调用。 */
    fun editUserProfile(uid: String, fields: Map<String, String>): UserProfile

    /** 服务端观看记录（一页）。阻塞调用。 */
    fun watchHistory(page: Int): List<SearchResult>

    /** 删除一条服务端观看记录。阻塞调用。 */
    fun deleteWatchHistory(id: String)

    /** 收藏标签列表。阻塞调用。 */
    fun tagsFavorite(): List<TagFavorite>

    /** 增加收藏标签。阻塞调用。 */
    fun addFavoriteTags(tags: List<String>)

    /** 移除收藏标签。阻塞调用。 */
    fun removeFavoriteTags(tags: List<String>)

    /** 收藏夹管理（新建/重命名/移动/删除）。阻塞调用。 */
    fun manageFavoriteFolder(
        action: FavoriteFolderAction,
        folderId: String = "",
        name: String = "",
        albumId: String = "",
    ): FolderOperation

    /** 释放底层客户端资源（退出或切换线路时调用）。 */
    fun close()

    /** 切换收藏状态（已收藏则取消）；folderId 指定加入的收藏夹，默认「全部」。阻塞调用。 */
    fun toggleFavorite(albumId: String, folderId: String = "0")

    /** 小说列表；order 为原版排序值（空串=全部，mr=最新，mv=最多点阅，mp=最多章节，tf=最多爱心）。阻塞调用。 */
    fun novelList(order: String, page: Int = 1): NovelPage

    /** 小说关键词搜索。阻塞调用。 */
    fun searchNovels(query: String): NovelPage

    /** 小说详情（含章节列表与相关作品）。阻塞调用。 */
    fun novelDetail(novelId: String): NovelDetail

    /** 小说章节正文；lang 为 tw/cn。阻塞调用。 */
    fun novelChapter(chapterId: String, lang: String = "tw"): NovelChapter

    /** 小说点赞（平台不支持取消）。阻塞调用。 */
    fun toggleNovelLike(novelId: String)

    /** 切换小说收藏（已收藏则取消）。阻塞调用。 */
    fun toggleNovelFavorite(novelId: String)

    /** 小说评论区（整部作品）。阻塞调用。 */
    fun novelComments(novelId: String, page: Int = 1): CommentPage

    /** 发表小说评论；chapterId 为空表示评论整部作品。阻塞调用。 */
    fun postNovelComment(novelId: String, text: String, chapterId: String = "")

    /** 回复小说评论。阻塞调用。 */
    fun replyNovelComment(
        novelId: String,
        text: String,
        parentCommentId: String,
        chapterId: String = "",
    )

    /** 创作者列表（原版书库「创作者」Tab）。阻塞调用。 */
    fun creatorAuthors(page: Int = 1, query: String = ""): CreatorPage

    /** 创作者作品列表；lang/source 为空表示全部。阻塞调用。 */
    fun creatorWorks(
        page: Int = 1,
        query: String = "",
        lang: String = "",
        source: String = "",
    ): CreatorWorkPage

    /** 作者主页（头像/背景/赞助入口/作品集合）。阻塞调用。 */
    fun creatorAuthorWorks(
        creatorId: String,
        lang: String = "",
        source: String = "",
        page: Int = 1,
    ): CreatorAuthorWorks

    /** 作品详情（描述 + 整页图片 + 相关作品）。阻塞调用。 */
    fun creatorWork(workId: String): CreatorWork
}

class Jm3GatewayImpl internal constructor(
    private val clientProvider: () -> JmApiClient,
    private val domainControlsProvider: () -> DomainControls?,
    private val bridge: LibraryBridge = ReflectiveLibraryBridge,
    private val onClose: () -> Unit = {},
    private val comicReadInvoker: (JmApiClient, String) -> Unit = { apiClient, id -> apiClient.getComicRead(id) },
    private val loginInvoker: (JmApiClient, String, String) -> JmUserInfo = { apiClient, u, p -> apiClient.login(u, p) },
    private val albumInvoker: (JmApiClient, String) -> JmAlbum = { apiClient, id -> apiClient.getAlbum(id) },
) : Jm3Gateway {

    private val client: JmApiClient by lazy(clientProvider)

    /**
     * 域名能力可能整体缺失：库客户端未必派生自 AbstractJmClient（库版本漂移），注入方也可能拿不到能力。
     * 缺失时统一折成空能力，与 LibraryReflection「缺成员只降级」的取向一致，界面不必区分两种缺失。
     */
    private val domainControls: DomainControls? by lazy {
        runCatching { domainControlsProvider() }.onFailure {
            Jm3Log.warn(TAG, "域名能力初始化失败（" + it.javaClass.name + "），按空能力降级", it)
        }.getOrNull()
    }

    @Volatile
    private var serializationPageSize: Int? = null

    companion object {
        private const val TAG = "Jm3Gateway"

        /**
         * 生产装配：同一个库客户端既当请求入口又当域名能力来源。
         *
         * clientProvider 每次调用都会新建库客户端，而库客户端的首次使用要跑完整初始化
         * （分发服务器请求 + 全域名探活）。两边各调一次会让一个网关里躺着两个客户端、
         * 冷启动凭空翻倍，所以这里只求值一次并共用。
         */
        fun production(clientProvider: () -> JmApiClient): Jm3GatewayImpl =
            production(clientProvider = clientProvider, onClose = {})

        internal fun production(
            clientProvider: () -> JmApiClient,
            onClose: () -> Unit,
            customDomains: List<String> = emptyList(),
            fetchOfficial: () -> List<String> = { officialApiDomains() },
        ): Jm3GatewayImpl {
            val lazyClient = lazy(clientProvider)
            return Jm3GatewayImpl(
                clientProvider = { lazyClient.value },
                domainControlsProvider = {
                    // v1.1.12 的 JmApiClient 派生自 AbstractJmClient（字节码已核实），域名能力挂在其 domainManager 上；
                    // 若库版本漂移导致该前提不成立，就交出空能力，网关整体降级而不是让调用方收到异常。
                    (lazyClient.value as? AbstractJmClient)?.let { client ->
                        LibraryDomainControls(
                            client = client,
                            customDomains = customDomains,
                            fetchOfficial = fetchOfficial,
                        )
                    }
                },
                onClose = onClose,
            )
        }


    }

    override fun search(
        text: String,
        page: Int,
        order: BrowseOrder,
        scope: SearchScope,
        time: BrowseTime,
    ): SearchPage {
        val covers = covers()
        val mainTag = scope.toMainTag()
        val rawJson = bridge.searchJson(
            client = client,
            mainTag = mainTag.value,
            text = text,
            orderCode = order.apiValue,
            timeCode = time.apiValue,
            page = page,
        )
        return if (rawJson != null) {
            SearchListParser.parseSearchPage(rawJson, page, covers)
        } else {
            client.search(searchQuery(text, page, mainTag, order, time)).toPage(covers)
        }
    }

    override fun latest(page: Int): SearchPage {
        val covers = covers()
        val rawJson = bridge.latestJson(client, page)
        return if (rawJson != null) {
            SearchListParser.parseLatestPage(rawJson, page, covers)
        } else {
            client.getLatest(page).toPage(covers)
        }
    }

    override fun hotTags(): List<String> = runCatching { client.getHotTags() }.getOrDefault(emptyList())

    override fun randomRecommend(): List<SearchResult> {
        val covers = covers()
        val rawJson = bridge.randomRecommendJson(client)
        return if (rawJson != null) {
            SearchListParser.parseAlbumList(rawJson, covers)
        } else {
            client.getRandomRecommend().mapNotNull { it.toSearchResultOrNull(covers) }
        }
    }

    override fun browse(filter: BrowseFilter, page: Int): SearchPage {
        val covers = covers()
        val rawJson = bridge.categoriesFilterJson(
            client = client,
            category = filter.category.apiValue,
            orderCode = filter.toCategoriesFilterOrderCode(),
            page = page,
        )
        return if (rawJson != null) {
            SearchListParser.parseSearchPage(rawJson, page, covers)
        } else {
            client.getCategories(filter.toSearchQuery(page)).toPage(covers)
        }
    }

    override fun serialization(page: Int): SearchPage {
        val covers = covers()
        val rawJson = bridge.serializationJson(client, page = page)
        return if (rawJson != null) {
            val parsed = SerializationParser.parse(
                json = rawJson,
                page = page,
                covers = covers,
                knownPageSize = if (page <= 1) null else serializationPageSize,
            )
            if (page == 1 && parsed.items.isNotEmpty() && parsed.items.size < parsed.totalItems) {
                serializationPageSize = parsed.items.size
            }
            parsed
        } else {
            client.getSerialization(page).toPage(covers)
        }
    }

    override fun categoriesList(): CategoryTree = client.getCategoriesList().toCategoryTree()

    override fun album(albumId: String): AlbumDetail {
        val raw = albumInvoker(client, albumId)
        if (normalizeAlbumId(raw.id()) == null) {
            throw AlbumNotFoundException(albumId)
        }
        return raw.toAlbumDetail(covers())
    }

    override fun comments(albumId: String, page: Int): CommentPage {
        val query = ForumQuery.album(albumId).mode(ForumMode.ALL).page(page).build()
        return client.getComments(query).toCommentPage(covers())
    }

    override fun postComment(albumId: String, text: String) {
        client.postComment(albumId, text)
    }

    override fun replyComment(albumId: String, text: String, parentCommentId: String) {
        client.replyToComment(albumId, text, parentCommentId)
    }

    override fun forum(scope: ForumScope, page: Int): CommentPage {
        val mode = when (scope) {
            ForumScope.ALL -> ForumMode.ALL
            ForumScope.MANHUA -> ForumMode.MANHUA
            ForumScope.CHAT -> ForumMode.CHAT
        }
        // 库的 ForumQuery 强制要求实体 ID（entityId 为空直接抛异常），而原版全站论坛请求不带 aid。
        // 以 "0" 作为无实体占位，服务端按 mode 返回；若接口不支持则表现为空列表，由页面空态兜底。
        val query = ForumQuery.album("0").mode(mode).page(page).build()
        return client.getComments(query).toCommentPage(covers())
    }

    override fun toggleLike(albumId: String) = client.toggleAlbumLike(albumId)

    override fun isTracking(albumId: String): Boolean = client.getAlbumSertracking(albumId)

    override fun setTracking(albumId: String) = client.setAlbumSertracking(albumId)

    override fun photo(photoId: String): PhotoPages = client.getPhoto(photoId).toPhotoPages()

    override fun recordComicRead(albumId: String) {
        val target = normalizeAlbumId(albumId) ?: return
        comicReadInvoker(client, target)
    }

    override fun imageBytes(image: PageImage): ByteArray = client.fetchImageBytes(image.toJmImage())

    override fun coverUrl(albumId: String, size: String): String? =
        runCatching { client.getAlbumCoverUrl(albumId, size) }.getOrNull()

    override fun login(username: String, password: String): Jm3Session {
        val info = loginInvoker(client, username, password)
        val session = Jm3Session(user = info.toUser(), cookies = currentCookies())
        // login() 会将重定向域名写入 loginHost；复位为占位符以维持自动选路与故障转移，
        // 并立即把刚拿到的 Cookie 广播到全部候选域与兜底镜像，避免切域后丢登录态。
        bridge.resetLoginHost(client)
        if (session.cookies.isNotEmpty()) restoreSession(session)
        return session
    }

    /**
     * 客户端此刻持有的会话 Cookie。
     *
     * 库在请求内自动重登后会刷新自己的 cookieJar，本地持久化的那份随即成为旧快照，需要按此回写。
     * 优先读当前请求域的 Cookie，库返回空表时退回整个 CookieStore（与登录时同一套兜底）。
     */
    override fun currentCookies(): List<CookieSnapshot> {
        // 两条来源（客户端直读 / CookieStore 兜底）在这里合成一份，统一清洗域名与空路径。
        val direct = client.cookies.map { it.toSnapshot() }
        val cookies = direct.ifEmpty { bridge.cookieStoreCookies(client) }
        return cookies.map {
            it.copy(
                domain = sanitizeDomain(it.domain),
                path = it.path.ifBlank { "/" },
            )
        }
    }

    override fun logout() = client.logout()

    override fun restoreSession(session: Jm3Session) {
        // 线路由库在每次启动后重新裁决，登录域未必再被选中：Cookie 需铺满当前全部候选域名与常用镜像。
        val targetDomains = linkedSetOf<String>()
        // 域名能力取不到就没法把 Cookie 铺满全部候选域名，首批请求可能漏带会话
        quietly(TAG, "读取候选域名") { targetDomains.addAll(domainControls?.candidateDomains().orEmpty()) }
        for (c in session.cookies) {
            targetDomains.add(c.domain)
        }
        // 兜底官方镜像，确保冷启动在探活未完全就绪时发出的首批请求也能带上会话
        targetDomains.addAll(Domains.FALLBACK_MIRRORS)

        // 广播、okhttp Cookie 构造与库内登录态写入都是 bridge 的私事，网关只交线路清单。
        bridge.restoreSession(client, session, targetDomains)
    }

    /**
     * 只恢复身份：会话 Cookie 已在，库不会自动重登；拿到本地凭据后再由 [primeCredentials] 补上，
     * 库内「失效 → 重登 → 重放」才会生效。
     */
    override fun primeCredentials(credentials: SavedCredentials) {
        bridge.primeCredentials(client, credentials.username, credentials.password)
    }

    override fun forgetCredentials() {
        bridge.forgetCredentials(client)
    }

    override fun favorites(page: Int): FavoritePage = favorites(0, page)

    override fun favorites(folderId: Int, page: Int): FavoritePage =
        client.getFavorites(favoritesQuery(folderId, page)).toFavoritePage(covers())

    override fun dailyCheckInStatus(userId: String): DailyCheckInStatus =
        client.getDailyCheckInStatus(userId).toDailyCheckInStatus()

    override fun dailyCheckIn(userId: String, dailyId: Int) = client.doDailyCheckin(userId, dailyId.toString())

    override fun weeklyPicks(): WeeklyPicks = client.getWeeklyPicksList().toWeeklyPicks()

    override fun weeklyPicksDetail(categoryId: String): WeeklyPicksDetail =
        client.getWeeklyPicksDetail(categoryId).toWeeklyPicksDetail(covers())

    override fun notifications(): NotificationPage = client.getNotifications().toNotificationPage()

    override fun markNotification(id: String, read: Boolean) =
        client.markNotification(id, if (read) 1 else 0)

    override fun trackingList(page: Int): TrackingPage = client.getAlbumTrackingList(page).toTrackingPage()

    override fun tasks(type: TaskType, filter: TaskFilter): TaskPage =
        client.getTasks(type.apiValue, filter.apiValue).toTaskPage()

    override fun claimTask(type: TaskType, uid: String, taskId: String): String? =
        claimTaskFailure(
            client.claimTask(
                mapOf(
                    "type" to type.apiValue,
                    "uid" to uid,
                    "task_id" to taskId,
                ),
            ),
        )

    override fun imageHost(): String = domainControls?.coverHost().orEmpty()

    override fun userProfile(uid: String): UserProfile = client.getUserProfile(uid).toUserProfile()

    override fun editUserProfile(uid: String, fields: Map<String, String>): UserProfile =
        client.editUserProfile(uid, fields).toUserProfile()

    override fun watchHistory(page: Int): List<SearchResult> {
        val covers = covers()
        return client.getWatchHistory(page).orEmpty().mapNotNull { it.toSearchResultOrNull(covers) }
    }

    override fun deleteWatchHistory(id: String) = client.deleteWatchHistory(id)

    override fun tagsFavorite(): List<TagFavorite> =
        client.getTagsFavorite().orEmpty().map { it.toTagFavorite() }

    override fun addFavoriteTags(tags: List<String>) = client.addFavoriteTags(tags)

    override fun removeFavoriteTags(tags: List<String>) = client.removeFavoriteTags(tags)

    override fun manageFavoriteFolder(
        action: FavoriteFolderAction,
        folderId: String,
        name: String,
        albumId: String,
    ): FolderOperation = client.manageFavoriteFolder(
        action.toFavoriteFolderType(),
        folderId,
        name,
        albumId,
    ).toFolderOperation()

    override fun usedDomain(): String? = domainControls?.usedDomain()?.takeIf { it.isNotBlank() }

    override fun candidateDomains(): List<String> = domainControls?.candidateDomains().orEmpty()

    override fun domainsReady(): Boolean = domainControls?.domainsReady() ?: false

    override fun domainLatency(): Map<String, Int> = domainControls?.domainLatency().orEmpty()

    override fun reprobeDomains() {
        domainControls?.reprobeDomains()
    }

    override fun close() {
        // 自身的清理先跑：域名能力缺失不该连累注入方的收尾逻辑
        onClose()
        domainControls?.close()
    }

    override fun toggleFavorite(albumId: String, folderId: String) =
        client.toggleAlbumFavorite(albumId, folderId)

    override fun novelList(order: String, page: Int): NovelPage =
        client.getNovelList(order, page).toNovelPage(covers())

    override fun searchNovels(query: String): NovelPage =
        client.searchNovels(query).toNovelPage(covers())

    override fun novelDetail(novelId: String): NovelDetail =
        client.getNovelDetail(novelId).toNovelDetail(covers())

    override fun novelChapter(chapterId: String, lang: String): NovelChapter =
        client.getNovelChapter(chapterId, lang).toNovelChapter()

    override fun toggleNovelLike(novelId: String) = client.toggleNovelLike(novelId)

    override fun toggleNovelFavorite(novelId: String) = client.toggleNovelFavorite(novelId)

    override fun novelComments(novelId: String, page: Int): CommentPage {
        val query = ForumQuery.novel(novelId).mode(ForumMode.ALL).page(page).build()
        return client.getComments(query).toCommentPage(covers())
    }

    override fun postNovelComment(novelId: String, text: String, chapterId: String) {
        client.postNovelComment(novelId, text, chapterId)
    }

    override fun replyNovelComment(
        novelId: String,
        text: String,
        parentCommentId: String,
        chapterId: String,
    ) {
        client.replyToNovelComment(novelId, text, parentCommentId, chapterId)
    }

    override fun creatorAuthors(page: Int, query: String): CreatorPage =
        client.getCreatorAuthors(page, query).toCreatorPage(covers())

    override fun creatorWorks(page: Int, query: String, lang: String, source: String): CreatorWorkPage =
        client.getCreatorWorks(page, query, lang, source).toCreatorWorkPage(covers())

    override fun creatorAuthorWorks(
        creatorId: String,
        lang: String,
        source: String,
        page: Int,
    ): CreatorAuthorWorks =
        client.getCreatorAuthorWorks(creatorId, lang, source, page)
            .toCreatorAuthorWorks(covers())

    override fun creatorWork(workId: String): CreatorWork {
        // 弹窗信息（标题/作者/相关作品）失败不阻塞整页正文
        val info = runCatching { client.getCreatorWorkInfo(workId) }.getOrNull()
        return toCreatorWork(info, client.getCreatorWorkDetail(workId), covers())
    }

    /**
     * 封面与图片地址的唯一入口：域名取库的线路裁决（库把封面挂到 bestDomain；登录域在自动线路下恒为空，
     * 不能作域名来源）。每次调用只裁决一次，页内所有封面走纯拼接，不再借首项封面地址猜域名。
     */
    private fun covers(): CoverResolver = CoverResolver.of(domainControls?.coverHost())

    private fun io.github.jukomu.jmcomic.api.model.JmSearchPage.toPage(covers: CoverResolver): SearchPage =
        SearchPage(
            currentPage = currentPage(),
            totalPages = totalPages(),
            totalItems = totalItems(),
            items = content().orEmpty().mapNotNull { it.toSearchResultOrNull(covers) },
        )

    private fun okhttp3.Cookie.toSnapshot(): CookieSnapshot =
        CookieSnapshot(name = name, value = value, domain = domain, path = path)
}

/**
 * 域名裁决与资源释放能力：对应库 [AbstractJmClient] 的公开方法。
 * JmApiClient 是 final class，单测无法伪造，抽成接口注入以便验证转发。
 */
internal interface DomainControls {
    fun usedDomain(): String?

    /** 域名管理器是否已进入 READY（初始化链跑完或由缓存池直接预置）。 */
    fun domainsReady(): Boolean

    /** 当前线路候选域名（有序）。 */
    fun candidateDomains(): List<String>

    /** 封面域名：与库的封面地址构造共用同一裁决；未就绪时为 null。 */
    fun coverHost(): String?

    fun domainLatency(): Map<String, Int>

    fun reprobeDomains()

    fun close()
}

/** 取封面域名裁决用的占位本子号：只参与字符串拼接，不产生请求。 */
private const val COVER_PROBE_ALBUM_ID = "1"

/**
 * 解析切换佩戴的响应：`status=ok` 视为成功，其余取服务端提示。
 *
 * 库已把响应的 `data` 解析成 Map；业务失败仍是 HTTP 200，只能靠 status 判定，
 * 不能把"接口没报错"当成"佩戴成功"。
 */
internal fun claimTaskFailure(payload: Map<*, *>): String? {
    if (payload["status"]?.toString() == "ok") return null
    val message = payload["errorMsg"] ?: payload["msg"]
    return message?.toString()?.takeIf { it.isNotBlank() } ?: "切换失败"
}

/** [DomainControls] 的生产实现：直接委托库客户端。 */
private class LibraryDomainControls(
    private val client: AbstractJmClient,
    private val customDomains: List<String> = emptyList(),
    private val fetchOfficial: () -> List<String> = { officialApiDomains() },
) : DomainControls {

    override fun usedDomain(): String? {
        val explicit = client.usedDomain?.takeIf { it.isNotBlank() }
        if (explicit != null) return explicit
        val manager = domainManagerOf(client) ?: return null
        if (!manager.isInitialized) return null
        return runCatching { manager.bestDomain }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    override fun domainsReady(): Boolean = runCatching { domainManagerOf(client)?.isInitialized == true }.getOrDefault(false)

    /** 候选域名直接读域名管理器，避免触发 getDomainStates() 阻塞。 */
    override fun candidateDomains(): List<String> = runCatching {
        domainManagerOf(client)?.domains?.toList().orEmpty().filter { it.isNotBlank() }.distinct()
    }.getOrDefault(emptyList())

    override fun coverHost(): String? = runCatching {
        // 封面地址是纯字符串拼接，不发请求；本子号只作占位，只为取库的域名裁决结果。
        CoverLocator.of(client.getAlbumCoverUrl(COVER_PROBE_ALBUM_ID, "_3x4")).host
    }.getOrNull()?.takeIf { it.isNotBlank() }

    override fun domainLatency(): Map<String, Int> {
        val manager = domainManagerOf(client)
        if (manager != null) {
            val current = Domains.normalize(manager.domains.toList())
            if (current.isEmpty()) {
                val seeded = Domains.normalize(
                    customDomains + runCatching { fetchOfficial() }.getOrDefault(emptyList()),
                )
                if (seeded.isNotEmpty()) primeDomainManager(manager, seeded)
            } else if (customDomains.any { it !in current }) {
                // 上次后台刷新探活偶发超时可能临时剔除了自定义域名，按需测速前补回候选列表。
                manager.updateDomains(Domains.normalize(customDomains + current))
            }
        }
        return client.domainLatency.orEmpty()
    }

    override fun reprobeDomains() = client.reprobeDomains()

    override fun close() = client.close()
}
