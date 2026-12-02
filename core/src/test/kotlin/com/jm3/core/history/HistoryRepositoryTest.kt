package com.jm3.core.history

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HistoryRepositoryTest {

    private var now = 1000L

    private fun repo(): HistoryRepository = InMemoryHistoryRepository(clock = { now })

    private fun entry(id: String, albumId: String = "a$id") =
        HistoryEntry(photoId = id, albumId = albumId, title = "T$id", coverUrl = null, updatedAt = now)

    @Test
    fun 插入_按更新时间倒序返回() = runTest {
        val r = repo()
        now = 1L; r.upsert(entry("p1"))
        now = 2L; r.upsert(entry("p2"))
        now = 3L; r.upsert(entry("p3"))
        assertEquals(listOf("p3", "p2", "p1"), r.page(1, 10).map { it.photoId })
    }

    @Test
    fun 重复插入_同章节去重并置顶() = runTest {
        val r = repo()
        now = 1L; r.upsert(entry("p1"))
        now = 2L; r.upsert(entry("p2"))
        now = 3L; r.upsert(entry("p1", albumId = "a1"))
        val page = r.page(1, 10)
        assertEquals(listOf("p1", "p2"), page.map { it.photoId })
        assertEquals(3L, page[0].updatedAt)
    }

    @Test
    fun 分页_按页切割_越界返回空() = runTest {
        val r = repo()
        for (i in 1..5) {
            now = i.toLong()
            r.upsert(entry("p$i"))
        }
        assertEquals(listOf("p5", "p4", "p3"), r.page(1, 3).map { it.photoId })
        assertEquals(listOf("p2", "p1"), r.page(2, 3).map { it.photoId })
        assertTrue(r.page(3, 3).isEmpty())
        assertTrue(r.page(0, 3).isEmpty())
    }

    @Test
    fun 清空后分页返回空() = runTest {
        val r = repo()
        for (i in 1..3) {
            now = i.toLong()
            r.upsert(entry("p$i"))
        }
        r.clear()
        assertTrue(r.page(1, 10).isEmpty())
    }

    @Test
    fun 按作品查询_最近一次阅读与已读章节() = runTest {
        val r = repo()
        now = 1L; r.upsert(entry("p1", albumId = "a1"))
        now = 2L; r.upsert(entry("p2", albumId = "a1"))
        now = 3L; r.upsert(entry("p3", albumId = "a2"))

        assertEquals("p2", r.latestForAlbum("a1")?.photoId)
        assertEquals("p3", r.latestForAlbum("a2")?.photoId)
        assertEquals(setOf("p1", "p2"), r.readPhotoIds("a1"))
        assertEquals(setOf("p3"), r.readPhotoIds("a2"))
        assertTrue(r.readPhotoIds("missing").isEmpty())
    }

    @Test
    fun 按作品查询_无记录返回null() = runTest {
        val r = repo()
        assertEquals(null, r.latestForAlbum("a9"))
        assertTrue(r.readPhotoIds("a9").isEmpty())
    }

    @Test
    fun 清空后可继续写入() = runTest {
        val r = repo()
        now = 1L; r.upsert(entry("p1"))
        r.clear()
        now = 2L; r.upsert(entry("p2"))
        assertEquals(listOf("p2"), r.page(1, 10).map { it.photoId })
    }

    @Test
    fun 续页游标_前插新记录后不重复也不漏条() = runTest {
        val r = repo()
        for (i in 1..100) {
            now = i.toLong()
            r.upsert(entry("p$i"))
        }
        val firstPage = r.pageAfter(cursor = null, pageSize = 30)
        assertEquals("p100", firstPage.first().photoId)
        assertEquals("p71", firstPage.last().photoId)

        // 读者自己刚读了新章节：它被顶到列表最前，按页码换算的 OFFSET 会整体错位一条
        now = 101L
        r.upsert(entry("p101"))

        val cursor = HistoryCursor(updatedAt = firstPage.last().updatedAt, photoId = firstPage.last().photoId)
        val secondPage = r.pageAfter(cursor = cursor, pageSize = 30)
        assertEquals("p70", secondPage.first().photoId)
        assertEquals("p41", secondPage.last().photoId)
        assertTrue(secondPage.none { it.photoId in firstPage.map(HistoryEntry::photoId) })
    }

    @Test
    fun 续页游标_上方删条后不跳过() = runTest {
        val r = repo()
        for (i in 1..10) {
            now = i.toLong()
            r.upsert(entry("p$i"))
        }
        val firstPage = r.pageAfter(cursor = null, pageSize = 5)
        assertEquals(listOf("p10", "p9", "p8", "p7", "p6"), firstPage.map { it.photoId })

        r.delete("p10")
        r.delete("p9")

        val secondPage = r.pageAfter(
            cursor = HistoryCursor(updatedAt = firstPage.last().updatedAt, photoId = firstPage.last().photoId),
            pageSize = 5,
        )
        assertEquals(listOf("p5", "p4", "p3", "p2", "p1"), secondPage.map { it.photoId })
    }

    @Test
    fun 续页游标_同一时间戳按photoId定序不重不漏() = runTest {
        val r = repo()
        now = 7L
        for (id in listOf("p1", "p2", "p3", "p4", "p5")) r.upsert(entry(id))

        val firstPage = r.pageAfter(cursor = null, pageSize = 2)
        assertEquals(listOf("p1", "p2"), firstPage.map { it.photoId })
        val cursor = HistoryCursor(updatedAt = firstPage.last().updatedAt, photoId = firstPage.last().photoId)
        assertEquals(listOf("p3", "p4"), r.pageAfter(cursor = cursor, pageSize = 2).map { it.photoId })
    }

    @Test
    fun 续页游标_非法页大小返回空() = runTest {
        val r = repo()
        now = 1L; r.upsert(entry("p1"))
        assertTrue(r.pageAfter(cursor = null, pageSize = 0).isEmpty())
        assertTrue(r.pageAfter(cursor = null, pageSize = -3).isEmpty())
    }

    @Test
    fun 非法页大小或超大页码不溢出且返回空列表() = runTest {
        val r = repo()
        now = 1L; r.upsert(entry("p1"))

        assertTrue(r.page(1, 0).isEmpty())
        assertTrue(r.page(1, -5).isEmpty())
        assertTrue(r.page(Int.MAX_VALUE, 20).isEmpty())
    }

    @Test
    fun 版本号在增删清时正确递增且无命中不空增() = runTest {
        val r = repo()
        assertEquals(0L, r.version.value)

        now = 1L; r.upsert(entry("p1", albumId = "a1"))
        assertEquals(1L, r.version.value)

        r.delete("missing")
        assertEquals(1L, r.version.value)
        r.delete("p1")
        assertEquals(2L, r.version.value)

        now = 2L; r.upsert(entry("p2", albumId = "a2"))
        assertEquals(3L, r.version.value)
        r.deleteAlbum("a2")
        assertEquals(4L, r.version.value)

        r.clear()
        assertEquals(4L, r.version.value)
        now = 3L; r.upsert(entry("p3", albumId = "a3"))
        r.clear()
        assertEquals(6L, r.version.value)
    }
}
