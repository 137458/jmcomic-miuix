package com.jm3.core

import io.github.jukomu.jmcomic.core.net.provider.DomainProbe
import io.github.jukomu.jmcomic.core.net.provider.JmDomainManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CustomDomainPoolTest {

    private class FakeProbe(private val reachable: Set<String>) : DomainProbe {
        override fun isReachable(domain: String): Boolean = domain in reachable
    }

    @Test
    fun `自定义线路排在缓存池之前`() {
        assertEquals(
            listOf("a.example", "b.example", "c.example"),
            startupDomainPool(listOf("a.example"), listOf("b.example", "c.example")),
        )
    }

    @Test
    fun `跨组重复只保留首次出现的位置`() {
        assertEquals(
            listOf("a.example", "b.example", "c.example"),
            startupDomainPool(listOf("a.example", "b.example"), listOf("b.example", "c.example")),
        )
    }

    @Test
    fun `带协议头与尾斜杠的线路归一化成裸域名`() {
        assertEquals(
            listOf("a.example", "b.example"),
            startupDomainPool(listOf("https://a.example/"), listOf("b.example/")),
        )
    }

    @Test
    fun `手动固定线路排在自定义与缓存池之前`() {
        assertEquals(
            listOf("pinned.example", "custom.example", "cached.example"),
            startupDomainPool(
                custom = listOf("custom.example"),
                cached = listOf("cached.example", "pinned.example"),
                selectedDomain = "pinned.example",
            ),
        )
    }

    @Test
    fun `两组都为空时返回空表`() {
        assertEquals(emptyList(), startupDomainPool(emptyList(), emptyList()))
    }

    @Test
    fun `探活只保留可达线路`() {
        assertEquals(
            listOf("a.example", "c.example"),
            probeDomainPool(
                listOf("a.example", "b.example", "c.example"),
                FakeProbe(setOf("a.example", "c.example")),
            ),
        )
    }

    @Test
    fun `全部探不通返回空表`() {
        assertEquals(
            emptyList(),
            probeDomainPool(listOf("a.example", "b.example"), FakeProbe(emptySet())),
        )
    }

    @Test
    fun `空候选表不产生探活结果`() {
        assertEquals(
            emptyList(),
            probeDomainPool(emptyList(), FakeProbe(setOf("a.example"))),
        )
    }

    @Test
    fun `先探活再把可达线路整体替换进管理器`() {
        val manager = JmDomainManager(listOf("old.example"))
        val probed = mutableListOf<List<String>>()

        val pool = refreshDomainPool(
            manager = manager,
            custom = listOf("custom.example"),
            fetchOfficial = { listOf("official.example", "dead.example") },
            probe = { candidate ->
                probed += candidate
                candidate.filter { it != "dead.example" }
            },
        )

        assertEquals(listOf(listOf("custom.example", "official.example", "dead.example", "old.example")), probed)
        assertEquals(listOf("custom.example", "official.example", "old.example"), pool)
        assertEquals(pool, manager.domains)
    }

    @Test
    fun `刷新落盘回调只交回官方可达域名且不包含自定义域名`() {
        val manager = JmDomainManager(listOf("old-custom.example"))
        val persisted = mutableListOf<List<String>>()

        val pool = refreshDomainPool(
            manager = manager,
            custom = listOf("custom.example"),
            fetchOfficial = { listOf("official.example", "dead.example") },
            probe = { candidate -> candidate.filter { it != "dead.example" } },
            onOfficialRefreshed = { persisted += it },
        )

        assertEquals(listOf("custom.example", "official.example", "old-custom.example"), pool)
        assertEquals(listOf(listOf("official.example")), persisted)
    }

    @Test
    fun `手动固定线路在官方探测未命中时仍保留在管理器中`() {
        val manager = JmDomainManager(listOf("pinned.example"))
        val persisted = mutableListOf<List<String>>()

        val pool = refreshDomainPool(
            manager = manager,
            custom = emptyList(),
            fetchOfficial = { listOf("official.example") },
            probe = { listOf("official.example") },
            onOfficialRefreshed = { persisted += it },
            pinned = listOf("pinned.example"),
        )

        assertEquals(listOf("pinned.example", "official.example"), pool)
        assertEquals(listOf("pinned.example", "official.example"), manager.domains)
        assertEquals(listOf(listOf("official.example")), persisted)
    }

    @Test
    fun `拉表为空时不动现有池也不探活`() {
        val manager = JmDomainManager(listOf("old.example"))

        val pool = refreshDomainPool(
            manager = manager,
            custom = listOf("custom.example"),
            fetchOfficial = { emptyList() },
            probe = { error("没有候选池，不应探活") },
        )

        assertNull(pool)
        assertEquals(listOf("old.example"), manager.domains)
    }

    @Test
    fun `拉表返回未归一化官方域名时仍能正确触发官方缓存落盘`() {
        val manager = JmDomainManager(listOf("old.example"))
        val persisted = mutableListOf<List<String>>()

        val pool = refreshDomainPool(
            manager = manager,
            custom = listOf("custom.example"),
            fetchOfficial = { listOf(" https://official.example/ ") },
            probe = { candidate -> candidate },
            onOfficialRefreshed = { persisted += it },
        )

        assertEquals(listOf("custom.example", "official.example", "old.example"), pool)
        assertEquals(listOf(listOf("official.example")), persisted)
    }

    @Test
    fun `全部探不通时不动现有池`() {
        val manager = JmDomainManager(listOf("old.example"))

        val pool = refreshDomainPool(
            manager = manager,
            custom = listOf("custom.example"),
            fetchOfficial = { listOf("dead.example") },
            probe = { emptyList() },
        )

        assertNull(pool)
        assertEquals(listOf("old.example"), manager.domains)
    }

    @Test
    fun `反射字段不存在时降级返回 null 并记录成员名与异常类`() {
        val originalSink = Jm3Log.sink
        val warnings = mutableListOf<String>()
        Jm3Log.sink = { tag, message, _ -> warnings += "$tag:$message" }
        try {
            val field = findDeclaredField(Any::class.java, "domainManager")
            assertNull(field)
            assertEquals(1, warnings.size)
            assertEquals(true, warnings.single().contains("domainManager"))
            assertEquals(true, warnings.single().contains("NoSuchFieldException"))
        } finally {
            Jm3Log.sink = originalSink
        }
    }

    @Test
    fun `取消后台线路池刷新句柄后不再拉取官方线路`() {
        var fetched = false
        val config = io.github.jukomu.jmcomic.core.config.JmConfiguration.Builder().build()
        val context = io.github.jukomu.jmcomic.core.net.OkHttpBuilder.build(config)
        val client = io.github.jukomu.jmcomic.core.client.impl.JmApiClient(
            config, context.client, context.cookieManager, context.domainManager,
        )
        val cancel = refreshDomainPoolInBackground(
            client = client,
            custom = emptyList(),
            fetchOfficial = {
                fetched = true
                listOf("a.example")
            },
            delayMs = 200L,
        )
        cancel()
        Thread.sleep(300L)
        assertEquals(false, fetched)
    }

    @Test
    fun `persistDomainPool 仅落盘管理器中的域名`() {
        val config = io.github.jukomu.jmcomic.core.config.JmConfiguration.Builder().build()
        val context = io.github.jukomu.jmcomic.core.net.OkHttpBuilder.build(config)
        primeDomainManager(context.domainManager, listOf("official-a.example", "https://official-b.example/"))
        val client = io.github.jukomu.jmcomic.core.client.impl.JmApiClient(
            config, context.client, context.cookieManager, context.domainManager,
        )
        val persisted = mutableListOf<List<String>>()

        persistDomainPool(client) { persisted += it }

        assertEquals(listOf(listOf("official-a.example", "official-b.example")), persisted)
    }

    @Test
    fun `后台刷新与落盘失败时通过 Jm3Log 记录警告而不吞异常`() {
        val originalSink = Jm3Log.sink
        val warnings = mutableListOf<String>()
        Jm3Log.sink = { tag, message, _ -> warnings += "$tag:$message" }
        try {
            val config = io.github.jukomu.jmcomic.core.config.JmConfiguration.Builder().build()
            val context = io.github.jukomu.jmcomic.core.net.OkHttpBuilder.build(config)
            val client = io.github.jukomu.jmcomic.core.client.impl.JmApiClient(
                config, context.client, context.cookieManager, context.domainManager,
            )
            val done = java.util.concurrent.CountDownLatch(1)
            refreshDomainPoolInBackground(
                client = client,
                custom = emptyList(),
                fetchOfficial = {
                    try {
                        throw IllegalStateException("official list failed")
                    } finally {
                        done.countDown()
                    }
                },
                delayMs = 0L,
            )
            done.await(3, java.util.concurrent.TimeUnit.SECONDS)
            Thread.sleep(100L)

            persistDomainPool(
                client = client,
                onPoolRefreshed = { throw IllegalArgumentException("persist failed") },
            )

            val badProbeMethod = String::class.java.getDeclaredMethod("length")
            assertNull(domainProbeOf(client, probeMethod = badProbeMethod))

            assertEquals(true, warnings.any { it.contains("createDomainProbe") && it.contains("IllegalArgumentException") })
            assertEquals(true, warnings.any { it.contains("IllegalStateException") })
            assertEquals(true, warnings.any { it.contains("IllegalArgumentException") })
        } finally {
            Jm3Log.sink = originalSink
        }
    }
}
