package com.jm3.core

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.jm3.core.model.SearchPage
import com.jm3.core.model.SearchResult
import io.github.jukomu.jmcomic.api.exception.ParseResponseException
import kotlin.math.ceil

/**
 * `/categories/filter`、`/search`、`/latest` 与 `/random_recommend` 响应解析。
 *
 * 上游库 `ApiParser` 会忽略 `update_at` 且原样放行 `update_at = 0` 或占位 ID 的未发布条目；
 * 这里直接基于原始 JSON 解析并过滤无效与未发布条目，同时与 [SerializationParser] 共享节点读取逻辑。
 */
internal object SearchListParser {

    /** 搜索与分类列表服务端每页固定上限，与上游 `JmConstants.PAGE_SIZE_SEARCH` 一致。 */
    private const val PAGE_SIZE = 80

    fun parseSearchPage(
        json: String,
        page: Int,
        covers: CoverResolver = CoverResolver.Unready,
    ): SearchPage {
        try {
            val root = JsonParser.parseString(json).asJsonObject
            root.nonBlankErrorOrNull()?.let { throw ParseResponseException("API returned error: $it") }

            val redirectAid = root.stringOrNull("redirect_aid")?.trim().orEmpty()
            if (redirectAid.isNotEmpty()) {
                val validRedirect = normalizeAlbumId(redirectAid)
                    ?: return SearchPage(currentPage = 1, totalPages = 0, totalItems = 0, items = emptyList())
                return SearchPage(
                    currentPage = 1,
                    totalPages = 1,
                    totalItems = 1,
                    items = listOf(
                        SearchResult(
                            id = validRedirect,
                            title = "",
                            authors = emptyList(),
                            tags = emptyList(),
                            coverUrl = covers.resolve(validRedirect).urlOrNull,
                        ),
                    ),
                )
            }

            val rawTotal = root.intOrZero("total").coerceAtLeast(0)
            val contentArray = root.arrayOrNull("content") ?: JsonArray()
            val items = contentArray.mapNotNull { element ->
                if (!element.isJsonObject) return@mapNotNull null
                element.asJsonObject.toParsedSearchResultOrNull(covers)
            }
            val allFilteredOut = items.isEmpty() && contentArray.size() >= rawTotal
            val totalItems = if (allFilteredOut) 0 else rawTotal
            val totalPages = if (totalItems <= 0) 0 else ceil(totalItems / PAGE_SIZE.toDouble()).toInt()
            return SearchPage(
                currentPage = page,
                totalPages = totalPages,
                totalItems = totalItems,
                items = items,
            )
        } catch (e: ParseResponseException) {
            throw e
        } catch (e: Exception) {
            throw ParseResponseException("Failed to parse search API JSON", e)
        }
    }

    fun parseLatestPage(
        json: String,
        page: Int,
        covers: CoverResolver = CoverResolver.Unready,
    ): SearchPage {
        try {
            val array = parseRootArrayOrThrowError(json)
            val rawCount = array.size()
            val items = array.mapNotNull { element ->
                if (!element.isJsonObject) return@mapNotNull null
                element.asJsonObject.toParsedSearchResultOrNull(covers)
            }
            val totalPages = when {
                rawCount >= PAGE_SIZE -> maxOf(1, page + 1)
                items.isEmpty() -> 0
                else -> maxOf(1, ceil(items.size / PAGE_SIZE.toDouble()).toInt())
            }
            return SearchPage(
                currentPage = page,
                totalPages = totalPages,
                totalItems = items.size,
                items = items,
            )
        } catch (e: ParseResponseException) {
            throw e
        } catch (e: Exception) {
            throw ParseResponseException("Failed to parse latest list API JSON", e)
        }
    }

    fun parseAlbumList(
        json: String,
        covers: CoverResolver = CoverResolver.Unready,
    ): List<SearchResult> {
        try {
            val array = parseRootArrayOrThrowError(json)
            return array.mapNotNull { element ->
                if (!element.isJsonObject) return@mapNotNull null
                element.asJsonObject.toParsedSearchResultOrNull(covers)
            }
        } catch (e: ParseResponseException) {
            throw e
        } catch (e: Exception) {
            throw ParseResponseException("Failed to parse album list API JSON", e)
        }
    }

    private fun parseRootArrayOrThrowError(json: String): JsonArray {
        val root = JsonParser.parseString(json)
        if (root.isJsonObject) {
            root.asJsonObject.nonBlankErrorOrNull()?.let { throw ParseResponseException("API returned error: $it") }
        }
        return root.asJsonArray
    }
}

/**
 * 解析并校验列表中的单部作品条目。
 *
 * 丢弃占位编号（如 `"0"`、`"-1"`）以及显式带有非正 `update_at`（如 `0`，对应服务端未发布占位稿件）。
 */
internal fun JsonObject.toParsedSearchResultOrNull(covers: CoverResolver): SearchResult? {
    val id = normalizeAlbumId(stringOrNull("id")) ?: return null
    if (hasNonPositiveUpdateAt()) return null
    val title = stringOrNull("name")?.trim()
        ?.ifEmpty { null }
        ?: stringOrNull("title")?.trim().orEmpty()
    val authors = parseJsonAuthors(get("author"))
    val category = categoryTitleOrNull("category") ?: categoryTitleOrNull("category_sub")
    return SearchResult(
        id = id,
        title = title,
        authors = authors,
        tags = emptyList(),
        coverUrl = covers.resolve(id).urlOrNull,
        category = category,
    )
}

internal fun JsonObject.nonBlankErrorOrNull(): String? =
    stringOrNull("error")?.trim()?.takeIf { it.isNotEmpty() }

internal fun JsonObject.hasNonPositiveUpdateAt(): Boolean {
    val el = get("update_at") ?: return false
    if (el.isJsonNull || !el.isJsonPrimitive) return false
    val prim = el.asJsonPrimitive
    val updatedAt = if (prim.isNumber) prim.asLong else prim.asString.trim().toLongOrNull()
    return updatedAt != null && updatedAt <= 0L
}

internal fun parseJsonAuthors(element: JsonElement?): List<String> {
    if (element == null || element.isJsonNull) return emptyList()
    if (element.isJsonPrimitive && element.asJsonPrimitive.isString) {
        return element.asString.trim().takeIf { it.isNotEmpty() }?.let(::listOf) ?: emptyList()
    }
    if (element.isJsonArray) {
        return element.asJsonArray.mapNotNull { item ->
            if (item.isJsonNull || !item.isJsonPrimitive) null
            else item.asString.trim().takeIf { it.isNotEmpty() }
        }
    }
    return emptyList()
}

internal fun JsonObject.categoryTitleOrNull(key: String): String? {
    val el = get(key) ?: return null
    if (!el.isJsonObject) return null
    return el.asJsonObject.stringOrNull("title")?.trim()?.takeIf { it.isNotEmpty() }
}

internal fun JsonObject.stringOrNull(key: String): String? {
    val el = get(key) ?: return null
    if (el.isJsonNull || !el.isJsonPrimitive) return null
    return el.asString
}

internal fun JsonObject.intOrZero(key: String): Int {
    val el = get(key) ?: return 0
    if (el.isJsonNull || !el.isJsonPrimitive) return 0
    val prim = el.asJsonPrimitive
    return if (prim.isNumber) prim.asInt else prim.asString.trim().toIntOrNull() ?: 0
}

internal fun JsonObject.arrayOrNull(key: String): JsonArray? {
    val el = get(key) ?: return null
    return if (el.isJsonArray) el.asJsonArray else null
}
