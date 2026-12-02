package com.jm3.app.miuix.ui

import com.jm3.app.miuix.ui.skin.skinTokensFor
import com.jm3.core.settings.UiSkin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AlbumHeroHostTest {

    // 用 ColorOS 的 18dp 作为飞行测试值：任何一端误写成 HyperOS 16dp 都能被断言捕获
    private val cardCorner = skinTokensFor(UiSkin.COLOROS).shapes.cardCorner.value
    private val coverRect = HeroRect(left = 100f, top = 200f, width = 60f, height = 80f)
    private val headerRect = HeroRect(left = 20f, top = 50f, width = 120f, height = 160f)
    private val albumId = "album_123"
    private val coverUrl = "https://example.com/cover.jpg"

    @Test
    fun albumCoverMemoryKey正常提取并忽略空白() {
        val key = albumCoverMemoryKey("https://example.com/cover.jpg")
        assertNotNull(key)
        assertEquals("https://example.com/cover.jpg", key.key)

        assertNull(albumCoverMemoryKey(null))
        assertNull(albumCoverMemoryKey(""))
        assertNull(albumCoverMemoryKey("   "))
    }

    @Test
    fun 封面登记与注销正确维护状态() {
        val host = AlbumHeroHost()
        host.registerCover(albumId, coverUrl, coverRect, cardCorner)
        assertEquals(coverRect, host.coverRect(albumId))

        // 相同参数重复登记应防抖安全跳过
        host.registerCover(albumId, coverUrl, coverRect, cardCorner)
        assertEquals(coverRect, host.coverRect(albumId))

        // 注销封面
        host.unregisterCover(albumId, coverRect)
        assertNull(host.coverRect(albumId))
    }

    @Test
    fun 头图登记记录最新矩形与历史快照() {
        val host = AlbumHeroHost()
        host.registerHeader(albumId, coverUrl, headerRect, cardCorner)
        assertEquals(headerRect, host.headerRect(albumId))

        // 相同参数重复登记防抖
        host.registerHeader(albumId, coverUrl, headerRect, cardCorner)
        assertEquals(headerRect, host.headerRect(albumId))

        // 注销当前头图，当前矩形清空
        host.unregisterHeader(albumId, headerRect)
        assertNull(host.headerRect(albumId))
    }

    @Test
    fun 正向飞行准备阶段登记并记录待飞() {
        val host = AlbumHeroHost()
        host.registerCover(albumId, coverUrl, coverRect, cardCorner)

        val started = host.startForward(albumId, coverUrl, cardCorner)
        assertTrue(started)
        val pending = host.pending
        assertNotNull(pending)
        assertEquals(albumId, pending.albumId)
        assertEquals(coverUrl, pending.url)
        assertEquals(coverRect, pending.from)
        assertEquals(cardCorner, pending.cornerFromDp)

        // 起飞前飞行计划为空，封面与头图均不隐藏
        assertNull(host.flight)
        assertFalse(host.isCoverHidden(albumId))
        assertFalse(host.isHeaderHidden(albumId))
    }

    @Test
    fun 封面矩形无效或未登记时不触发正向待飞() {
        val host = AlbumHeroHost()
        // 未登记封面直接启动正向飞行
        assertFalse(host.startForward(albumId, coverUrl, cardCorner))
        assertNull(host.pending)

        // 登记非法宽高矩形
        val zeroRect = coverRect.copy(width = 0f)
        host.registerCover(albumId, coverUrl, zeroRect, cardCorner)
        assertFalse(host.startForward(albumId, coverUrl, cardCorner))
        assertNull(host.pending)
    }

    @Test
    fun 详情头图测量完成后正向起飞并锁定两端隐藏与圆角契约() {
        val host = AlbumHeroHost()
        host.registerCover(albumId, coverUrl, coverRect, cardCorner)
        host.startForward(albumId, coverUrl, cardCorner)

        host.registerHeader(albumId, coverUrl, headerRect, cardCorner)
        val resolved = host.resolvePending()
        assertTrue(resolved)

        // pending 必须清空
        assertNull(host.pending)

        // flight 属性闭环校验
        val flight = host.flight
        assertNotNull(flight)
        assertEquals(coverRect, flight.from)
        assertEquals(headerRect, flight.to)
        assertEquals(cardCorner, flight.cornerFromDp)
        assertEquals(cardCorner, flight.cornerToDp)
        assertEquals(coverUrl, flight.url)

        // 覆盖层首帧还没画出来：两端必须保持可见，否则原位会露出背景空洞
        assertFalse(host.isCoverHidden(albumId))
        assertFalse(host.isHeaderHidden(albumId))

        // 覆盖层画出首帧后才让位
        host.markOverlayReady(flight.id)
        assertTrue(host.isCoverHidden(albumId))
        assertTrue(host.isHeaderHidden(albumId))
    }

    @Test
    fun 正向飞行结束落位后两端恢复可见() {
        val host = AlbumHeroHost()
        host.registerCover(albumId, coverUrl, coverRect, cardCorner)
        host.startForward(albumId, coverUrl, cardCorner)
        host.registerHeader(albumId, coverUrl, headerRect, cardCorner)
        host.resolvePending()

        val flightId = host.flight!!.id
        host.markOverlayReady(flightId)
        assertTrue(host.isCoverHidden(albumId))
        host.finishFlight(flightId)

        assertNull(host.flight)
        assertFalse(host.isCoverHidden(albumId))
        assertFalse(host.isHeaderHidden(albumId))
    }

    @Test
    fun 待飞超时取消后待飞记录清空且两端保持可见() {
        val host = AlbumHeroHost()
        host.registerCover(albumId, coverUrl, coverRect, cardCorner)
        host.startForward(albumId, coverUrl, cardCorner)
        assertNotNull(host.pending)

        host.cancelPending()
        assertNull(host.pending)
        assertNull(host.flight)
        assertFalse(host.isCoverHidden(albumId))
        assertFalse(host.isHeaderHidden(albumId))
    }

    @Test
    fun 退栈时触发反向飞行且起止矩形圆角对调() {
        val host = AlbumHeroHost()
        host.registerCover(albumId, coverUrl, coverRect, cardCorner)
        host.startForward(albumId, coverUrl, cardCorner)
        host.registerHeader(albumId, coverUrl, headerRect, cardCorner)
        host.resolvePending()
        host.finishFlight(host.flight!!.id)

        val backwardStarted = host.startBackward(albumId)
        assertTrue(backwardStarted)

        val flight = host.flight
        assertNotNull(flight)
        // 反向起止端点与圆角严格对调
        assertEquals(headerRect, flight.from)
        assertEquals(coverRect, flight.to)
        assertEquals(cardCorner, flight.cornerFromDp)
        assertEquals(cardCorner, flight.cornerToDp)
        assertEquals(coverUrl, flight.url)

        // 反向飞行起点进度为 0：覆盖层尚未参与绘制，两端封面必须先显示自己
        assertFalse(host.isCoverHidden(albumId))
        assertFalse(host.isHeaderHidden(albumId))
        host.setBackwardProgress(flight.id, 0.35f)
        host.markOverlayReady(flight.id)
        assertTrue(host.isCoverHidden(albumId))
        assertTrue(host.isHeaderHidden(albumId))
    }

    @Test
    fun 反向飞行结束落位后完整复原状态() {
        val host = AlbumHeroHost()
        host.registerCover(albumId, coverUrl, coverRect, cardCorner)
        host.startForward(albumId, coverUrl, cardCorner)
        host.registerHeader(albumId, coverUrl, headerRect, cardCorner)
        host.resolvePending()
        host.finishFlight(host.flight!!.id)

        host.startBackward(albumId)
        host.finishFlight(host.flight!!.id)

        assertNull(host.flight)
        assertFalse(host.isCoverHidden(albumId))
        assertFalse(host.isHeaderHidden(albumId))
    }

    @Test
    fun 非列表卡片进入的相册退栈时不触发反向飞行() {
        val host = AlbumHeroHost()
        host.registerCover(albumId, coverUrl, coverRect, cardCorner)
        host.registerHeader(albumId, coverUrl, headerRect, cardCorner)

        // 未调用 startForward，不在 heroOrigins 集合内
        val backwardStarted = host.startBackward(albumId)
        assertFalse(backwardStarted)
        assertNull(host.flight)
    }

    @Test
    fun 头图注销后退栈能降级使用历史测量快照触发反向飞行() {
        val host = AlbumHeroHost()
        host.registerCover(albumId, coverUrl, coverRect, cardCorner)
        host.startForward(albumId, coverUrl, cardCorner)
        host.registerHeader(albumId, coverUrl, headerRect, cardCorner)
        host.resolvePending()
        host.finishFlight(host.flight!!.id)

        // 详情退栈时页面先销毁注销头图
        host.unregisterHeader(albumId, headerRect)
        assertNull(host.headerRect(albumId))

        // 依然能降级历史快照成功触发反向飞行
        val backwardStarted = host.startBackward(albumId)
        assertTrue(backwardStarted)
        val flight = host.flight
        assertNotNull(flight)
        assertEquals(headerRect, flight.from)
        assertEquals(coverRect, flight.to)
    }

    @Test
    fun 正向飞行启动时记录相册标题与封面并在注销前可查() {
        val host = AlbumHeroHost()
        host.registerCover(albumId, coverUrl, coverRect, cardCorner)
        val title = "测试相册标题"
        host.startForward(albumId, coverUrl, cardCorner, title)

        assertEquals(coverUrl, host.coverUrl(albumId))
        assertEquals(title, host.albumTitle(albumId))

        host.unregisterCover(albumId, coverRect)
        assertNull(host.coverUrl(albumId))
        assertNull(host.albumTitle(albumId))
    }

    @Test
    fun rememberAlbum与带title的registerCover均能正确持久化缓存并在header注销后依然有效() {
        val host = AlbumHeroHost()
        val title = "预存相册标题"
        host.rememberAlbum(albumId, title = title, coverUrl = coverUrl)
        assertEquals(title, host.albumTitle(albumId))
        assertEquals(coverUrl, host.coverUrl(albumId))

        // 通过带 title 的 registerCover 登记
        val anotherAlbumId = "album_456"
        val anotherTitle = "另一个标题"
        val anotherUrl = "https://example.com/another.jpg"
        host.registerCover(anotherAlbumId, anotherUrl, coverRect, cardCorner, anotherTitle)
        assertEquals(anotherTitle, host.albumTitle(anotherAlbumId))
        assertEquals(anotherUrl, host.coverUrl(anotherAlbumId))
    }

    @Test
    fun 覆盖层就绪前两端封面保持可见() {
        val host = AlbumHeroHost()
        host.registerCover(albumId, coverUrl, coverRect, cardCorner)
        host.startForward(albumId, coverUrl, cardCorner)
        host.registerHeader(albumId, coverUrl, headerRect, cardCorner)
        assertTrue(host.resolvePending())

        // 起飞瞬间覆盖层还是空白的；此时隐藏两端封面会露出一帧空洞，正是"闪一下"的来源
        assertNotNull(host.flight)
        assertFalse(host.isCoverHidden(albumId))
        assertFalse(host.isHeaderHidden(albumId))
    }

    @Test
    fun 覆盖层画出首帧后两端封面隐藏() {
        val host = AlbumHeroHost()
        host.registerCover(albumId, coverUrl, coverRect, cardCorner)
        host.startForward(albumId, coverUrl, cardCorner)
        host.registerHeader(albumId, coverUrl, headerRect, cardCorner)
        host.resolvePending()

        val flightId = host.flight!!.id
        host.markOverlayReady(flightId)

        assertTrue(host.isCoverHidden(albumId))
        assertTrue(host.isHeaderHidden(albumId))
        // 只对当前飞行生效，别的相册不受影响
        assertFalse(host.isCoverHidden("album_other"))
    }

    @Test
    fun 就绪标记只认当前飞行id() {
        val host = AlbumHeroHost()
        host.registerCover(albumId, coverUrl, coverRect, cardCorner)
        host.startForward(albumId, coverUrl, cardCorner)
        host.registerHeader(albumId, coverUrl, headerRect, cardCorner)
        host.resolvePending()

        val flightId = host.flight!!.id
        // 过期的飞行回调不得把封面藏起来
        host.markOverlayReady(flightId + 1)
        assertFalse(host.isCoverHidden(albumId))
        assertFalse(host.isHeaderHidden(albumId))

        host.markOverlayReady(flightId)
        assertTrue(host.isCoverHidden(albumId))
    }

    @Test
    fun 飞行结束后就绪标记清空且下一段飞行重新等待() {
        val host = AlbumHeroHost()
        host.registerCover(albumId, coverUrl, coverRect, cardCorner)
        host.startForward(albumId, coverUrl, cardCorner)
        host.registerHeader(albumId, coverUrl, headerRect, cardCorner)
        host.resolvePending()
        host.markOverlayReady(host.flight!!.id)

        host.finishFlight(host.flight!!.id)
        assertNull(host.flight)
        assertFalse(host.isCoverHidden(albumId))

        // 反向飞行是新的 id，必须重新等覆盖层画出首帧，不能沿用上一段的就绪标记
        assertTrue(host.startBackward(albumId))
        assertFalse(host.isCoverHidden(albumId))
        assertFalse(host.isHeaderHidden(albumId))

        host.setBackwardProgress(host.flight!!.id, 0.2f)
        host.markOverlayReady(host.flight!!.id)
        assertTrue(host.isCoverHidden(albumId))
    }

    @Test
    fun 待飞阶段详情头图保持可见() {
        val host = AlbumHeroHost()
        host.registerCover(albumId, coverUrl, coverRect, cardCorner)
        host.startForward(albumId, coverUrl, cardCorner)

        // 待飞阶段覆盖层还没开始画，头图必须先显示，否则详情页头图位置会空一段
        assertNotNull(host.pending)
        assertNull(host.flight)
        assertFalse(host.isHeaderHidden(albumId))
        assertFalse(host.isCoverHidden(albumId))
    }

    @Test
    fun 没有飞行时标记就绪不产生副作用() {
        val host = AlbumHeroHost()
        host.registerCover(albumId, coverUrl, coverRect, cardCorner)

        host.markOverlayReady(1)
        assertNull(host.flight)
        assertFalse(host.isCoverHidden(albumId))
        assertFalse(host.isHeaderHidden(albumId))
    }

    @Test
    fun 追踪与云端观看记录行以缩略图契约圆角起飞并完成反向飞行() {
        val host = AlbumHeroHost()
        host.registerCover(albumId, coverUrl, coverRect, HERO_THUMB_CORNER_DP)
        val started = host.startForward(albumId, coverUrl, HERO_THUMB_CORNER_DP, "测试作品")
        assertTrue(started)
        assertEquals(HERO_THUMB_CORNER_DP, host.pending?.cornerFromDp)
        assertEquals("测试作品", host.albumTitle(albumId))

        host.registerHeader(albumId, coverUrl, headerRect, cardCorner)
        assertTrue(host.resolvePending())
        assertEquals(HERO_THUMB_CORNER_DP, host.flight?.cornerFromDp)
        assertEquals(cardCorner, host.flight?.cornerToDp)

        val flightId = host.flight!!.id
        host.markOverlayReady(flightId)
        host.finishFlight(flightId)

        // 反向飞行落回追踪与观看记录缩略图契约圆角
        assertTrue(host.startBackward(albumId))
        assertEquals(cardCorner, host.flight?.cornerFromDp)
        assertEquals(HERO_THUMB_CORNER_DP, host.flight?.cornerToDp)
        host.finishFlight(host.flight!!.id)
    }

    @Test
    fun 反向飞行进度为0时两端封面保持可见且进度恢复后重新让位() {
        val host = AlbumHeroHost()
        host.registerCover(albumId, coverUrl, coverRect, cardCorner)
        host.startForward(albumId, coverUrl, cardCorner)
        host.registerHeader(albumId, coverUrl, headerRect, cardCorner)
        host.resolvePending()
        host.finishFlight(host.flight!!.id)

        assertTrue(host.startBackward(albumId))
        val flightId = host.flight!!.id
        // 进度 0 时覆盖层与头图完全重合，由两端封面自己显示，覆盖层不参与绘制
        host.markOverlayReady(flightId)
        assertFalse(host.isCoverHidden(albumId))
        assertFalse(host.isHeaderHidden(albumId))

        // 手势推开后才让位
        host.setBackwardProgress(flightId, 0.5f)
        assertTrue(host.isCoverHidden(albumId))
        assertTrue(host.isHeaderHidden(albumId))

        // 回弹回起点：覆盖层退场，两端封面恢复可见，不残留
        host.setBackwardProgress(flightId, 0f)
        assertFalse(host.isCoverHidden(albumId))
        assertFalse(host.isHeaderHidden(albumId))
    }

    @Test
    fun 反向飞行取消后恢复origin并允许再次起飞() {
        val host = AlbumHeroHost()
        host.registerCover(albumId, coverUrl, coverRect, cardCorner)
        host.startForward(albumId, coverUrl, cardCorner)
        host.registerHeader(albumId, coverUrl, headerRect, cardCorner)
        host.resolvePending()
        host.finishFlight(host.flight!!.id)

        assertTrue(host.startBackward(albumId))
        val flightId = host.flight!!.id
        host.setBackwardProgress(flightId, 0.4f)
        // 取消回弹到静息：收场并把 origin 放回去
        host.finishFlight(flightId)
        host.restoreOrigin(albumId)
        assertNull(host.flight)

        // 下一次返回仍要能起飞
        assertTrue(host.startBackward(albumId))
        assertEquals(headerRect, host.flight?.from)
        assertEquals(coverRect, host.flight?.to)
    }

    @Test
    fun 主列表销毁后从阅读器返回详情再退栈仍可使用首飞快照反向飞行() {
        val host = AlbumHeroHost()
        host.registerCover(albumId, coverUrl, coverRect, cardCorner)
        host.startForward(albumId, coverUrl, cardCorner)
        host.registerHeader(albumId, coverUrl, headerRect, cardCorner)
        host.resolvePending()
        host.finishFlight(host.flight!!.id)

        // 进入阅读器后导航栈销毁主列表与详情页；返回详情后主列表仍在栈下未挂载
        host.unregisterCover(albumId, coverRect)
        host.unregisterHeader(albumId, headerRect)
        host.registerHeader(albumId, coverUrl, headerRect, cardCorner)

        // 实时封面坐标已注销但外部可查询合约保持 null
        assertNull(host.coverRect(albumId))

        // 退出详情回到未曾挂回的主列表时，仍能用首飞记录的卡片矩形与圆角完成反向飞行
        val backwardStarted = host.startBackward(albumId)
        assertTrue(backwardStarted)
        val flight = host.flight
        assertNotNull(flight)
        assertEquals(headerRect, flight.from)
        assertEquals(coverRect, flight.to)
        assertEquals(cardCorner, flight.cornerFromDp)
        assertEquals(cardCorner, flight.cornerToDp)
        assertEquals(coverUrl, flight.url)
    }

    @Test
    fun 列表销毁后取消一次返回手势再次返回仍能反向飞行() {
        val host = AlbumHeroHost()
        host.registerCover(albumId, coverUrl, coverRect, cardCorner)
        host.startForward(albumId, coverUrl, cardCorner)
        host.registerHeader(albumId, coverUrl, headerRect, cardCorner)
        host.resolvePending()
        host.finishFlight(host.flight!!.id)
        host.unregisterCover(albumId, coverRect)

        assertTrue(host.startBackward(albumId))
        val firstFlightId = host.flight!!.id
        host.setBackwardProgress(firstFlightId, 0.3f)
        // 先归还 origin 再结束手势（与详情页退栈效应同序）
        host.restoreOrigin(albumId)
        host.finishFlight(firstFlightId)

        assertTrue(host.startBackward(albumId))
        assertEquals(coverRect, host.flight?.to)
    }

    @Test
    fun 两端均销毁后退栈仍凭首飞封面图完成反向飞行并在完成后不再重复触发() {
        val host = AlbumHeroHost()
        host.registerCover(albumId, coverUrl, coverRect, cardCorner)
        host.startForward(albumId, coverUrl, cardCorner)
        host.registerHeader(albumId, coverUrl, headerRect, cardCorner)
        host.resolvePending()
        host.finishFlight(host.flight!!.id)

        host.unregisterCover(albumId, coverRect)
        host.unregisterHeader(albumId, headerRect)

        assertNull(host.coverUrl(albumId))
        assertTrue(host.startBackward(albumId))
        val flight = host.flight
        assertNotNull(flight)
        assertEquals(coverUrl, flight.url)
        assertEquals(headerRect, flight.from)
        assertEquals(coverRect, flight.to)

        host.finishFlight(flight.id)
        assertFalse(host.startBackward(albumId))
    }

    @Test
    fun 非共享封面进入的作品详情不使用Hero转场且退栈失败后降级() {
        val host = AlbumHeroHost()
        // 评论链接等无封面入口未触发 startForward
        assertFalse(host.usesHeroTransition(albumId))

        // 卡片进入并起飞后整个进退栈周期均为 true
        host.registerCover(albumId, coverUrl, coverRect, cardCorner)
        assertTrue(host.startForward(albumId, coverUrl, cardCorner))
        assertTrue(host.usesHeroTransition(albumId))

        host.registerHeader(albumId, coverUrl, headerRect, cardCorner)
        assertTrue(host.resolvePending())
        assertTrue(host.usesHeroTransition(albumId))

        host.finishFlight(host.flight!!.id)
        assertTrue(host.usesHeroTransition(albumId))

        // 反向飞行启动后依然维持 Hero 转场直到退场清理
        assertTrue(host.startBackward(albumId))
        assertTrue(host.usesHeroTransition(albumId))
        host.finishFlight(host.flight!!.id)
        assertFalse(host.usesHeroTransition(albumId))
    }

    @Test
    fun 空白封面地址不会启动无效正向飞行() {
        val host = AlbumHeroHost()
        host.registerCover(albumId, "   ", coverRect, cardCorner)
        assertFalse(host.startForward(albumId, "   ", cardCorner))
        assertNull(host.pending)
        assertFalse(host.usesHeroTransition(albumId))
    }

    @Test
    fun 详情页转场模式按进出栈锁存并在回到上层静息后同步() {
        val host = AlbumHeroHost()
        // 1. 卡片进入 A（有共享封面）
        host.registerCover("a1", coverUrl, coverRect, cardCorner)
        assertTrue(host.startForward("a1", coverUrl, cardCorner))
        host.latchDetailTransition("a1")
        assertTrue(host.detailUsesHero)

        // 2. 在 A 内通过评论文字链接进入 B（无共享封面）
        host.latchDetailTransition("b1")
        assertFalse(host.detailUsesHero)

        // 3. B 退栈回到 A：退栈锁存保持 false 供 B 播完侧滑退场，A 回到静息后恢复为 true
        assertFalse(host.startBackward("b1"))
        host.latchDetailTransition("b1")
        assertFalse(host.detailUsesHero)

        host.syncSettledDetail("a1")
        assertTrue(host.detailUsesHero)
    }

    @Test
    fun `rememberAlbum 传入空白封面或标题时不覆盖已有有效缓存`() {
        val host = AlbumHeroHost()
        host.rememberAlbum(albumId, title = "原标题", coverUrl = coverUrl)

        host.rememberAlbum(albumId, title = "   ", coverUrl = "")

        assertEquals("原标题", host.albumTitle(albumId))
        assertEquals(coverUrl, host.coverUrl(albumId))
    }

    @Test
    fun `同屏多张相同作品卡片注销其一时回填存活卡片坐标`() {
        val host = AlbumHeroHost()
        val rectA = HeroRect(left = 10f, top = 20f, width = 60f, height = 80f)
        val rectB = HeroRect(left = 100f, top = 20f, width = 60f, height = 80f)

        host.registerCover(albumId, sourceKey = "cardA", url = coverUrl, rect = rectA, cornerDp = cardCorner, title = "卡片A")
        host.registerCover(albumId, sourceKey = "cardB", url = "https://example.com/b.jpg", rect = rectB, cornerDp = cardCorner, title = "卡片B")
        assertEquals(rectB, host.coverRect(albumId))

        host.unregisterCover(albumId, sourceKey = "cardB", rect = rectB)
        assertEquals(rectA, host.coverRect(albumId))
        assertEquals(coverUrl, host.coverUrl(albumId))

        host.unregisterCover(albumId, sourceKey = "cardA", rect = rectA)
        assertNull(host.coverRect(albumId))
        assertNull(host.coverUrl(albumId))
    }

    @Test
    fun `嵌套同作品详情头图注销顶层时不误清存活层与备份`() {
        val host = AlbumHeroHost()
        val outerHeader = HeroRect(left = 16f, top = 40f, width = 120f, height = 160f)
        val innerHeader = HeroRect(left = 24f, top = 60f, width = 120f, height = 160f)

        host.registerCover(albumId, sourceKey = "listCard", url = coverUrl, rect = coverRect, cornerDp = cardCorner)
        assertTrue(host.startForward(albumId, coverUrl, cardCorner))
        host.registerHeader(albumId, sourceKey = "outer", url = coverUrl, rect = outerHeader, cornerDp = cardCorner)
        host.registerHeader(albumId, sourceKey = "inner", url = coverUrl, rect = innerHeader, cornerDp = cardCorner)
        assertTrue(host.resolvePending())
        val forwardId = assertNotNull(host.flight).id
        host.finishFlight(forwardId)

        // 模拟列表卡片滑出视野并注销实时封面，且 inner 层退场；outer 仍在 headerSources 中，releaseBackup 不得清空备份
        host.unregisterCover(albumId, sourceKey = "listCard", rect = coverRect)
        host.unregisterHeader(albumId, sourceKey = "inner", rect = innerHeader)
        host.releaseBackup(albumId)

        assertEquals(outerHeader, host.headerRect(albumId))
        assertTrue(host.startBackward(albumId))
        val backwardId = assertNotNull(host.flight).id
        host.finishFlight(backwardId)

        // outer 也离场后释放备份；此时即使重放 origin，因实时与备份矩形均已清除，不再起飞
        host.unregisterHeader(albumId, sourceKey = "outer", rect = outerHeader)
        host.releaseBackup(albumId)
        host.restoreOrigin(albumId)
        assertNull(host.headerRect(albumId))
        assertFalse(host.startBackward(albumId))
    }

    @Test
    fun `latchDetailTransitionMode 直接锁存转场模式`() {
        val host = AlbumHeroHost()
        assertFalse(host.detailUsesHero)

        host.latchDetailTransitionMode(true)
        assertTrue(host.detailUsesHero)

        host.latchDetailTransitionMode(false)
        assertFalse(host.detailUsesHero)
    }

    @Test
    fun `同屏多张相同作品卡片点击前卡时精准从前卡起飞且仅隐藏被点卡片`() {
        val host = AlbumHeroHost()
        val rectA = HeroRect(left = 10f, top = 20f, width = 60f, height = 80f)
        val rectB = HeroRect(left = 100f, top = 20f, width = 60f, height = 80f)
        val sourceA = Any()
        val sourceB = Any()

        host.registerCover(albumId, sourceKey = sourceA, url = coverUrl, rect = rectA, cornerDp = cardCorner, title = "卡片A")
        host.registerCover(albumId, sourceKey = sourceB, url = "https://example.com/b.jpg", rect = rectB, cornerDp = 12f, title = "卡片B")

        assertTrue(host.startForward(albumId, coverUrl, cardCorner, "卡片A", sourceKey = sourceA))
        assertEquals(rectA, host.pending?.from)

        host.registerHeader(albumId, coverUrl, headerRect, cardCorner)
        assertTrue(host.resolvePending())
        val forwardId = assertNotNull(host.flight).id
        host.markOverlayReady(forwardId)

        assertTrue(host.isCoverHidden(albumId, sourceA))
        assertFalse(host.isCoverHidden(albumId, sourceB))
        assertTrue(host.isHeaderHidden(albumId))

        host.finishFlight(forwardId)
        assertFalse(host.isCoverHidden(albumId, sourceA))
        assertFalse(host.isCoverHidden(albumId, sourceB))

        // 反向飞行回到原起飞卡片 rectA，且同样仅隐藏 sourceA
        assertTrue(host.startBackward(albumId))
        val backwardFlight = assertNotNull(host.flight)
        assertEquals(rectA, backwardFlight.to)
        host.markOverlayReady(backwardFlight.id)
        host.setBackwardProgress(backwardFlight.id, 0.5f)
        assertTrue(host.isCoverHidden(albumId, sourceA))
        assertFalse(host.isCoverHidden(albumId, sourceB))
        host.finishFlight(backwardFlight.id)
        assertFalse(host.isCoverHidden(albumId, sourceA))

        // 原卡片已反注册时，反向飞行安全降级到仍存活的同作品卡片 rectB
        host.restoreOrigin(albumId)
        host.unregisterCover(albumId, sourceKey = sourceA, rect = rectA)
        assertTrue(host.startBackward(albumId))
        assertEquals(rectB, host.flight?.to)
    }

    @Test
    fun `cancelPending 清理激活的源标记且不残留隐藏`() {
        val host = AlbumHeroHost()
        val sourceA = Any()
        val rectA = HeroRect(left = 10f, top = 20f, width = 60f, height = 80f)
        host.registerCover(albumId, sourceKey = sourceA, url = coverUrl, rect = rectA, cornerDp = cardCorner)

        assertTrue(host.startForward(albumId, coverUrl, cardCorner, sourceKey = sourceA))
        host.cancelPending()
        assertNull(host.pending)
        assertFalse(host.isCoverHidden(albumId, sourceA))
    }

    @Test
    fun `原起飞卡片销毁后降级飞向同屏另一张存活卡片时仅隐藏落点卡片不误隐其余卡片`() {
        val host = AlbumHeroHost()
        val rectA = HeroRect(left = 10f, top = 20f, width = 60f, height = 80f)
        val rectB = HeroRect(left = 100f, top = 20f, width = 60f, height = 80f)
        val rectC = HeroRect(left = 190f, top = 20f, width = 60f, height = 80f)
        val sourceA = Any()
        val sourceB = Any()
        val sourceC = Any()

        host.registerCover(albumId, sourceKey = sourceA, url = coverUrl, rect = rectA, cornerDp = cardCorner)
        host.registerCover(albumId, sourceKey = sourceB, url = coverUrl, rect = rectB, cornerDp = cardCorner)
        host.registerCover(albumId, sourceKey = sourceC, url = coverUrl, rect = rectC, cornerDp = cardCorner)
        assertTrue(host.startForward(albumId, coverUrl, cardCorner, sourceKey = sourceA))
        host.registerHeader(albumId, coverUrl, headerRect, cardCorner)
        assertTrue(host.resolvePending())
        host.finishFlight(assertNotNull(host.flight).id)

        // 原起飞卡 A 滑出销毁，但同屏仍有 B 与 C 两张同作品卡片存活
        host.unregisterCover(albumId, sourceKey = sourceA, rect = rectA)
        assertTrue(host.startBackward(albumId))
        val backwardFlight = assertNotNull(host.flight)
        assertEquals(rectC, backwardFlight.to)
        host.markOverlayReady(backwardFlight.id)
        host.setBackwardProgress(backwardFlight.id, 0.5f)
        assertTrue(host.isCoverHidden(albumId, sourceC))
        assertFalse(host.isCoverHidden(albumId, sourceB), "降级落点为 C 时不得同时隐藏同屏卡片 B")
    }

    @Test
    fun `嵌套同作品详情退栈时内层不覆写外层起飞源键与落点`() {
        val host = AlbumHeroHost()
        val rectOuter = HeroRect(left = 10f, top = 20f, width = 60f, height = 80f)
        val rectInner = HeroRect(left = 120f, top = 240f, width = 70f, height = 96f)
        val outerHeader = HeroRect(left = 20f, top = 40f, width = 120f, height = 160f)
        val innerHeader = HeroRect(left = 30f, top = 50f, width = 120f, height = 160f)
        val sourceOuter = Any()
        val sourceInner = Any()

        host.registerCover(albumId, sourceKey = sourceOuter, url = coverUrl, rect = rectOuter, cornerDp = cardCorner)
        assertTrue(host.startForward(albumId, coverUrl, cardCorner, sourceKey = sourceOuter))
        host.registerHeader(albumId, sourceKey = "outerDetail", url = coverUrl, rect = outerHeader, cornerDp = cardCorner)
        assertTrue(host.resolvePending())
        host.finishFlight(assertNotNull(host.flight).id)

        // 从外层详情里的同作品卡片嵌套进入第二层详情
        host.registerCover(albumId, sourceKey = sourceInner, url = coverUrl, rect = rectInner, cornerDp = 12f)
        assertTrue(host.startForward(albumId, coverUrl, 12f, sourceKey = sourceInner))
        host.registerHeader(albumId, sourceKey = "innerDetail", url = coverUrl, rect = innerHeader, cornerDp = cardCorner)
        assertTrue(host.resolvePending())
        host.finishFlight(assertNotNull(host.flight).id)

        // 先退内层详情：应精准飞回 sourceInner，不隐藏 sourceOuter
        assertTrue(host.startBackward(albumId))
        val innerBack = assertNotNull(host.flight)
        assertEquals(rectInner, innerBack.to)
        host.markOverlayReady(innerBack.id)
        host.setBackwardProgress(innerBack.id, 0.5f)
        assertTrue(host.isCoverHidden(albumId, sourceInner))
        assertFalse(host.isCoverHidden(albumId, sourceOuter))
        host.finishFlight(innerBack.id)
        host.unregisterHeader(albumId, sourceKey = "innerDetail", rect = innerHeader)
        host.unregisterCover(albumId, sourceKey = sourceInner, rect = rectInner)

        // 再退外层详情：外层起飞源键 sourceOuter 应完好保留，精准飞回 rectOuter
        assertTrue(host.startBackward(albumId))
        val outerBack = assertNotNull(host.flight)
        assertEquals(rectOuter, outerBack.to)
        host.markOverlayReady(outerBack.id)
        host.setBackwardProgress(outerBack.id, 0.5f)
        assertTrue(host.isCoverHidden(albumId, sourceOuter))
    }
}
