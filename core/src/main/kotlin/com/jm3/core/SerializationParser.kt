package com.jm3.core

import com.google.gson.JsonArray
import com.google.gson.JsonParser
import com.jm3.core.model.SearchPage
import io.github.jukomu.jmcomic.api.exception.ParseResponseException

/**
 * `/serialization` 响应解析。
 *
 * 库内 `JmApiClient.getSerialization` 调了 `parseSearchPage`，只认 `content` 字段并按每页 80 条算总页数，
 * 与服务端实际返回的 `list` + `total` 结构不一致；这里按真实结构解析。
 */
internal object SerializationParser {

    /** 每页兜底条数，与网页端/接口常见分页一致；第 1 页实际不足 total 时优先用当页条数推算。 */
    private const val FALLBACK_PAGE_SIZE = 30

    fun parse(
        json: String,
        page: Int,
        covers: CoverResolver = CoverResolver.Unready,
        knownPageSize: Int? = null,
    ): SearchPage {
        try {
            val root = JsonParser.parseString(json).asJsonObject
            root.nonBlankErrorOrNull()?.let { throw ParseResponseException("API returned error: $it") }

            val totalItems = root.intOrZero("total").coerceAtLeast(0)
            val listArray = root.arrayOrNull("list") ?: JsonArray()
            val items = listArray.mapNotNull { element ->
                if (!element.isJsonObject) return@mapNotNull null
                element.asJsonObject.toParsedSearchResultOrNull(covers)
            }
            val pageSize = inferPageSize(page, items.size, totalItems, knownPageSize)
            val totalPages = when {
                totalItems <= 0 && items.isEmpty() -> 0
                items.isEmpty() -> page
                totalItems <= 0 -> page
                page == 1 && items.size >= totalItems -> 1
                knownPageSize != null && knownPageSize > 0 && items.size < knownPageSize -> page
                else -> maxOf(page, ((totalItems.toLong() + pageSize - 1) / pageSize).toInt())
            }
            return SearchPage(
                currentPage = page,
                totalPages = totalPages,
                totalItems = totalItems,
                items = items,
            )
        } catch (e: ParseResponseException) {
            throw e
        } catch (e: Exception) {
            throw ParseResponseException("Failed to parse serialization API JSON", e)
        }
    }

    private fun inferPageSize(page: Int, itemCount: Int, totalItems: Int, knownPageSize: Int?): Int {
        if (knownPageSize != null && knownPageSize > 0) {
            return if (itemCount > knownPageSize && page.toLong() * itemCount < totalItems) {
                itemCount
            } else {
                knownPageSize
            }
        }
        if (page == 1 && itemCount in 1 until totalItems) return itemCount
        if (page >= 2 && itemCount in 1 until totalItems) {
            val isFallbackLastPage = itemCount < FALLBACK_PAGE_SIZE &&
                (page - 1).toLong() * FALLBACK_PAGE_SIZE + itemCount == totalItems.toLong()
            if (!isFallbackLastPage && page.toLong() * itemCount < totalItems) {
                return itemCount
            }
        }
        return FALLBACK_PAGE_SIZE
    }
}
