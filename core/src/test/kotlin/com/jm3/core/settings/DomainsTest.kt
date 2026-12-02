package com.jm3.core.settings

import kotlin.test.Test
import kotlin.test.assertEquals

class DomainsTest {

    @Test
    fun 去除空白项与首尾空白() {
        assertEquals(listOf("a.com", "b.com"), Domains.normalize(listOf(" a.com ", "  ", "b.com", "")))
    }

    @Test
    fun 去除协议头与尾部斜杠() {
        assertEquals(
            listOf("www.example.com", "cdn.example.com"),
            Domains.normalize(listOf("https://www.example.com/", "http://cdn.example.com")),
        )
    }

    @Test
    fun 同项去重且保留首次出现顺序() {
        assertEquals(
            listOf("a.com", "b.com"),
            Domains.normalize(listOf("a.com", "https://a.com/", "b.com")),
        )
    }

    @Test
    fun 域名后跟路径时只留域名() {
        assertEquals(
            listOf("cdn.example.com"),
            Domains.normalize(listOf("https://cdn.example.com/media/albums/1.jpg")),
        )
    }

    @Test
    fun 全部非法输入返回空表() {
        assertEquals(emptyList(), Domains.normalize(listOf("  ", "https://", "", "...")))
    }

    @Test
    fun 去除大小写协议头和端口与前导点() {
        assertEquals(
            listOf("a.example", "b.example"),
            Domains.normalize(listOf("HTTPS://a.example:443/api", ".b.example/")),
        )
    }

    @Test
    fun 过滤包含空格或中文或非法字符的无效域名() {
        assertEquals(
            listOf("valid.example", "sub.valid-1.org"),
            Domains.normalize(listOf("bad host.com", "中文域名.com", "valid.example", "bad<host>.com", "sub.valid-1.org")),
        )
    }

    @Test
    fun 单域名归一化统一转为小写且同域名忽略大小写去重() {
        assertEquals("api.example.com", Domains.normalizeSingle("https://API.Example.COM/path"))
        assertEquals(
            listOf("api.example.com"),
            Domains.normalize(listOf("API.Example.COM", "api.example.com", "https://api.example.com/")),
        )
    }
}
