package com.jm3.core

import io.github.jukomu.jmcomic.api.exception.ParseResponseException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class SearchListParserTest {

    @Test
    fun `categories_filter 过滤 update_at 为 0 的占位条目并保留有效作品`() {
        val json = """{
            "search_query": "",
            "total": 10000,
            "content": [
                {"id":"1497677","author":"","name":"zq","image":"","category":{"id":"1","title":"同人"},"update_at":0},
                {"id":"1497676","author":"","name":"zq","image":"","category":{"id":"1","title":"同人"},"update_at":0},
                {"id":"-1","author":"X","name":"无效ID","update_at":1797003000},
                {"id":"0","author":"X","name":"零号ID","update_at":1797003000},
                {"id":"1466480","author":"pagong","name":"正常作品A","category":{"id":"5","title":"韓漫"},"category_sub":{"id":null,"title":null},"update_at":1797003498},
                {"id":"1114751","author":["作者甲","作者乙"],"name":"正常作品B","category":{"id":"0","title":""},"category_sub":{"id":"1","title":"子分类"},"update_at":"1797001554"}
            ]
        }"""

        val page = SearchListParser.parseSearchPage(json, page = 1, covers = CoverResolver.of("cdn.example"))

        assertEquals(1, page.currentPage)
        assertEquals(10000, page.totalItems)
        assertEquals(125, page.totalPages)
        assertEquals(listOf("1466480", "1114751"), page.items.map { it.id })
        assertEquals("正常作品A", page.items[0].title)
        assertEquals(listOf("pagong"), page.items[0].authors)
        assertEquals("韓漫", page.items[0].category)
        assertEquals("https://cdn.example/media/albums/1466480_3x4.jpg", page.items[0].coverUrl)
        assertEquals(listOf("作者甲", "作者乙"), page.items[1].authors)
        assertEquals("子分类", page.items[1].category)
    }

    @Test
    fun `整页均为未发布条目且无更多数据时总条数与总页数归零`() {
        val json = """{
            "total": 2,
            "content": [
                {"id":"1497677","author":"","name":"zq","update_at":0},
                {"id":"1497676","author":"","name":"zq","update_at":0}
            ]
        }"""

        val page = SearchListParser.parseSearchPage(json, page = 1)

        assertEquals(emptyList(), page.items)
        assertEquals(0, page.totalItems)
        assertEquals(0, page.totalPages)
    }

    @Test
    fun `redirect_aid 有效时返回单条重定向结果，无效时返回空页`() {
        val valid = SearchListParser.parseSearchPage(
            """{"redirect_aid":"123456"}""",
            page = 1,
            covers = CoverResolver.of("cdn.example"),
        )
        assertEquals(1, valid.totalPages)
        assertEquals(listOf("123456"), valid.items.map { it.id })
        assertEquals("https://cdn.example/media/albums/123456_3x4.jpg", valid.items.single().coverUrl)

        val invalid = SearchListParser.parseSearchPage("""{"redirect_aid":"-1"}""", page = 1)
        assertEquals(0, invalid.totalPages)
        assertEquals(emptyList(), invalid.items)
    }

    @Test
    fun `接口返回 error 时抛出 ParseResponseException`() {
        val ex = assertFailsWith<ParseResponseException> {
            SearchListParser.parseSearchPage("""{"error":"參數錯誤"}""", page = 1)
        }
        assertEquals(true, ex.message?.contains("參數錯誤") == true)
    }

    @Test
    fun `latest 过滤占位条目后仍按原始满页条数保留下一页`() {
        val items = (1..80).joinToString(",") { i ->
            val upd = if (i <= 2) 0 else 1797000000 + i
            """{"id":"${2000 + i}","name":"作品$i","update_at":$upd}"""
        }
        val page = SearchListParser.parseLatestPage("[$items]", page = 1)

        assertEquals(78, page.items.size)
        assertEquals(2, page.totalPages)
    }

    @Test
    fun `random_recommend 过滤 update_at 为 0 与未提供作者的无效边界分清`() {
        val json = """[
            {"id":"1497677","author":"","name":"zq","update_at":0},
            {"id":"139177","author":"","name":"无作者正常CG","update_at":1591777801}
        ]"""
        val items = SearchListParser.parseAlbumList(json)

        assertEquals(listOf("139177"), items.map { it.id })
        assertEquals(emptyList(), items.single().authors)
        assertNull(items.single().category)
    }
}
