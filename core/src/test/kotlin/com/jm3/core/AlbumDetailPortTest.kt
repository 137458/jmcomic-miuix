package com.jm3.core

import com.jm3.core.model.AlbumDetail
import com.jm3.core.model.CommentPage
import com.jm3.core.model.FavoriteFolderAction
import com.jm3.core.model.FavoritePage
import com.jm3.core.model.FolderOperation
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AlbumDetailPortTest {

    @Test
    fun `albumDetailPort 每次调用实时读取当前网关，切线替换实例后不再打向旧网关`() {
        val oldCalls = mutableListOf<String>()
        val newCalls = mutableListOf<String>()
        val oldGateway = recordingGateway("old", oldCalls)
        val newGateway = recordingGateway("new", newCalls)

        var activeGateway = oldGateway
        val port = albumDetailPort { activeGateway }

        assertEquals("old:100", port.album("100").title)
        assertTrue(port.isTracking("100"))
        assertEquals(listOf("album", "isTracking"), oldCalls)
        assertTrue(newCalls.isEmpty())

        // 模拟切线重建网关：后续所有详情方法都必须转发至新实例
        activeGateway = newGateway
        assertEquals("new:200", port.album("200").title)
        assertEquals(2, port.comments("200", page = 2).total)
        port.postComment("200", "hi")
        port.replyComment("200", "re", "c1")
        port.toggleLike("200")
        assertFalse(port.isTracking("200"))
        port.setTracking("200")
        assertEquals(1, port.favorites(1).currentPage)
        assertEquals("new", port.manageFavoriteFolder(FavoriteFolderAction.MOVE, "1", "", "200").message)
        port.toggleFavorite("200", "1")

        assertEquals(listOf("album", "isTracking"), oldCalls, "切线后旧网关不应再收到任何调用")
        assertEquals(
            listOf(
                "album",
                "comments",
                "postComment",
                "replyComment",
                "toggleLike",
                "isTracking",
                "setTracking",
                "favorites",
                "manageFavoriteFolder",
                "toggleFavorite",
            ),
            newCalls,
        )
    }

    private fun recordingGateway(tag: String, log: MutableList<String>): Jm3Gateway =
        Proxy.newProxyInstance(
            Jm3Gateway::class.java.classLoader,
            arrayOf(Jm3Gateway::class.java),
        ) { _, method, args ->
            log += method.name
            when (method.name) {
                "album" -> AlbumDetail(
                    id = args[0] as String,
                    title = "$tag:${args[0]}",
                    description = "",
                    authors = emptyList(),
                    tags = emptyList(),
                    works = emptyList(),
                    actors = emptyList(),
                    likes = null,
                    views = null,
                    coverUrl = null,
                    chapters = emptyList(),
                    favorited = false,
                )
                "comments" -> CommentPage(
                    total = args[1] as Int,
                    items = emptyList(),
                )
                "isTracking" -> tag == "old"
                "favorites" -> FavoritePage(
                    currentPage = args[0] as Int,
                    totalPages = 1,
                    items = emptyList(),
                    folders = emptyMap(),
                )
                "manageFavoriteFolder" -> FolderOperation(ok = true, message = tag)
                else -> Unit
            }
        } as Jm3Gateway
}
