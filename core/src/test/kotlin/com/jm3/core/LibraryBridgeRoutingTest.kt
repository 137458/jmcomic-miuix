package com.jm3.core

import com.jm3.core.model.CookieSnapshot
import com.jm3.core.model.Jm3Session
import com.jm3.core.model.Jm3User
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 网关与库内私有状态之间的调用面：restoreSession/primeCredentials/forgetCredentials/currentCookies
 * 必须全部经过 [LibraryBridge]，网关自己不再反射库成员、不再广播 Cookie。
 */
class LibraryBridgeRoutingTest {

    private class FakeBridge : LibraryBridge {
        var cookieStoreResult: List<CookieSnapshot> = emptyList()
        var restored: Pair<Jm3Session, Set<String>>? = null
        var primed: Pair<String, String?>? = null
        var forgotCount = 0
        var serializationResult: String? = null
        var serializationRequest: Triple<String, Int, Int>? = null

        override fun cookieStoreCookies(client: Any): List<CookieSnapshot> = cookieStoreResult

        override fun restoreSession(client: Any, session: Jm3Session, targetDomains: Set<String>) {
            restored = session to targetDomains
        }

        override fun primeCredentials(client: Any, username: String, password: String?) {
            primed = username to password
        }

        override fun forgetCredentials(client: Any) {
            forgotCount++
        }

        override fun serializationJson(client: Any, type: String, date: Int, page: Int): String? {
            serializationRequest = Triple(type, date, page)
            return serializationResult
        }
    }

    private class FakeDomainControls(private val domains: List<String>) : DomainControls {
        override fun usedDomain(): String? = null
        override fun domainsReady(): Boolean = true
        override fun candidateDomains(): List<String> = domains
        override fun coverHost(): String? = null
        override fun domainLatency(): Map<String, Int> = emptyMap()
        override fun reprobeDomains() = Unit
        override fun close() = Unit
    }

    private fun libraryClient(): io.github.jukomu.jmcomic.core.client.impl.JmApiClient {
        val config = io.github.jukomu.jmcomic.core.config.JmConfiguration.Builder().build()
        val context = io.github.jukomu.jmcomic.core.net.OkHttpBuilder.build(config)
        return io.github.jukomu.jmcomic.core.client.impl.JmApiClient(
            config, context.client, context.cookieManager, context.domainManager,
        )
    }

    private fun gateway(bridge: LibraryBridge, domains: List<String> = listOf("a.example")): Jm3GatewayImpl {
        val client = libraryClient()
        return Jm3GatewayImpl(
            clientProvider = { client },
            domainControlsProvider = { FakeDomainControls(domains) },
            bridge = bridge,
        )
    }

    private val cookie = CookieSnapshot(name = "AVS", value = "s1", domain = ".18comic.vip", path = "/")

    private fun session() = Jm3Session(
        user = Jm3User(
            uid = "1", username = "u", email = null, emailVerified = false, photoUrl = null,
            coin = 0, albumFavorites = 0, maxAlbumFavorites = 100, level = 1, levelName = null,
            nextLevelExp = 0L, currentExp = 0L, expPercent = 0,
        ),
        cookies = listOf(cookie),
    )

    @Test
    fun restoreSession把会话与目标域名交给bridge() {
        val bridge = FakeBridge()
        gateway(bridge).restoreSession(session())

        val (forwarded, domains) = bridge.restored ?: error("restoreSession 未经过 bridge")
        assertEquals(listOf(cookie), forwarded.cookies, "Cookie 广播是 bridge 的事，网关只转交原始会话")
        assertTrue("a.example" in domains, "候选域名要参与目标域名，实际 $domains")
        assertTrue("18comic.vip" in domains, "官方镜像要兜底，实际 $domains")
        assertTrue("18comic.org" in domains, "官方镜像要兜底，实际 $domains")
    }

    @Test
    fun restoreSession在候选域名读取失败时仍然交给bridge() {
        val bridge = FakeBridge()
        val client = libraryClient()
        val gw = Jm3GatewayImpl(
            clientProvider = { client },
            domainControlsProvider = { throw IllegalStateException("域名能力未就绪") },
            bridge = bridge,
        )
        gw.restoreSession(session())

        val domains = bridge.restored?.second ?: error("restoreSession 未经过 bridge")
        assertTrue("18comic.vip" in domains && "18comic.org" in domains, "镜像兜底不应依赖域名能力，实际 $domains")
    }

    @Test
    fun primeCredentials把用户名密码交给bridge() {
        val bridge = FakeBridge()
        gateway(bridge).primeCredentials(SavedCredentials(username = "u", password = "p"))

        assertEquals("u" to "p", bridge.primed)
    }

    @Test
    fun forgetCredentials交给bridge() {
        val bridge = FakeBridge()
        gateway(bridge).forgetCredentials()

        assertEquals(1, bridge.forgotCount)
    }

    @Test
    fun currentCookies在客户端直读为空时用bridge的CookieStore并清洗域名() {
        val bridge = FakeBridge().apply {
            cookieStoreResult = listOf(CookieSnapshot(name = "AVS", value = "s1", domain = ".18comic.vip", path = ""))
        }
        val got = gateway(bridge).currentCookies()

        assertEquals(listOf("AVS" to "18comic.vip"), got.map { it.name to it.domain })
        assertEquals("/", got.single().path, "空路径要补成 /")
    }

    @Test
    fun currentCookies在两条来源都为空时给空表() {
        assertTrue(gateway(FakeBridge()).currentCookies().isEmpty())
    }

    @Test
    fun serialization通过bridge拉取并解析连载列表() {
        val offlineConfig = io.github.jukomu.jmcomic.core.config.JmConfiguration.Builder()
            .apiDomains(listOf("127.0.0.1"))
            .timeout(java.time.Duration.ofMillis(100))
            .retryTimes(0)
            .domainProbeTimeoutMs(100)
            .build()
        val offlineContext = io.github.jukomu.jmcomic.core.net.OkHttpBuilder.build(offlineConfig)
        val offlineClient = io.github.jukomu.jmcomic.core.client.impl.JmApiClient(
            offlineConfig, offlineContext.client, offlineContext.cookieManager, offlineContext.domainManager,
        )
        val bridge = FakeBridge().apply {
            serializationResult = """{"list":[{"id":"1233370","name":"Junk? Junk!","author":"ohrozi moseoli","category":{"id":"5","title":"韓漫"},"category_sub":{"id":"0","title":null}}],"total":238}"""
        }
        val gw = Jm3GatewayImpl(
            clientProvider = { offlineClient },
            domainControlsProvider = { FakeDomainControls(emptyList()) },
            bridge = bridge,
        )
        val page = gw.serialization(page = 1)

        assertEquals(Triple("all", 0, 1), bridge.serializationRequest)
        assertEquals(listOf("1233370"), page.items.map { it.id })
        assertEquals(238, page.totalItems)
    }

    @Suppress("unused")
    private class BrokenSerializationTarget {
        fun brokenBuilder(): okhttp3.HttpUrl.Builder = throw IllegalStateException("builder failed")
    }

    @Test
    fun `invokeSerializationBuilder 捕获 InvocationTargetException 与 IllegalAccessException 并记录警告`() {
        val originalSink = Jm3Log.sink
        val warnings = mutableListOf<String>()
        Jm3Log.sink = { tag, message, _ -> warnings += "$tag:$message" }
        try {
            val target = BrokenSerializationTarget()
            val throwingMethod = BrokenSerializationTarget::class.java.getDeclaredMethod("brokenBuilder")
            assertNull(ReflectiveLibraryBridge.invokeSerializationBuilder(throwingMethod, target))

            val inaccessibleMethod = Any::class.java.getDeclaredMethod("clone")
            assertNull(ReflectiveLibraryBridge.invokeSerializationBuilder(inaccessibleMethod, Any()))
            assertEquals(2, warnings.size)
            assertTrue(warnings[0].contains("newHttpUrlBuilder") && warnings[0].contains("IllegalStateException"))
            assertTrue(warnings[1].contains("newHttpUrlBuilder") && warnings[1].contains("IllegalAccessException"))
        } finally {
            Jm3Log.sink = originalSink
        }
    }

    @Test
    fun `网关 close 会触发 onClose 清理回调`() {
        var closed = 0
        val client = libraryClient()
        val gw = Jm3GatewayImpl(
            clientProvider = { client },
            domainControlsProvider = { FakeDomainControls(emptyList()) },
            bridge = FakeBridge(),
            onClose = { closed++ },
        )
        gw.close()
        assertEquals(1, closed)
    }

    @Test
    fun `restoreSession 保留库内占位 loginHost 以维持自动故障转移`() {
        val client = libraryClient()
        ReflectiveLibraryBridge.restoreSession(client, session(), setOf("a.example", "18comic.vip"))

        val loginHost = LibraryReflection.fieldOf(
            io.github.jukomu.jmcomic.core.client.AbstractJmClient::class.java,
            "loginHost",
        )?.get(client) as? String
        assertEquals("jm-placeholder.domain.com", loginHost)
    }

    @Test
    fun `resetLoginHost 将被改写的 loginHost 复位回占位域名`() {
        val client = libraryClient()
        val field = LibraryReflection.fieldOf(
            io.github.jukomu.jmcomic.core.client.AbstractJmClient::class.java,
            "loginHost",
        ) ?: error("缺少 loginHost 字段")
        field.set(client, "locked.example")

        ReflectiveLibraryBridge.resetLoginHost(client)

        assertEquals("jm-placeholder.domain.com", field.get(client))
    }

    @Test
    fun `login 在复位 loginHost 后将拿到的 Cookie 广播到全部候选域与兜底镜像`() {
        val bridge = FakeBridge().apply {
            cookieStoreResult = listOf(cookie)
        }
        val client = libraryClient()
        val gw = Jm3GatewayImpl(
            clientProvider = { client },
            domainControlsProvider = { FakeDomainControls(listOf("a.example", "b.example")) },
            bridge = bridge,
            loginInvoker = { _, _, _ ->
                io.github.jukomu.jmcomic.api.model.JmUserInfo(
                    "1", "u", null, false, null, null, null, null,
                    0, 0, 1, null, 0L, 0L, 0.0, 100,
                )
            },
        )

        val session = gw.login("u", "p")

        assertEquals("u", session.user.username)
        val (forwarded, domains) = bridge.restored ?: error("login 后未广播 Cookie")
        assertEquals(listOf(cookie.copy(domain = "18comic.vip")), forwarded.cookies)
        assertTrue("a.example" in domains && "b.example" in domains)
        assertTrue("18comic.vip" in domains && "18comic.org" in domains)
    }
}