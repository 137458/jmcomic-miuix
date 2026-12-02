package com.jm3.app.miuix.ui.settings

import androidx.compose.runtime.mutableStateOf
import com.jm3.app.miuix.ui.ReaderSettingsState
import com.jm3.app.miuix.ui.route.AppRoutes
import com.jm3.core.session.SessionOutcome
import com.jm3.core.settings.BottomBarForm
import com.jm3.core.settings.BottomBarSize
import com.jm3.core.settings.InMemorySettingsRepository
import com.jm3.core.settings.PaginationMode
import com.jm3.core.settings.WideScreenNavigation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

/**
 * 设置页共享骨架的状态机与路线编排测试。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsScaffoldTest {

    @Test
    fun 初始诊断状态无错误且可重试() {
        val state = SettingsDiagnostics()

        assertFalse(state.probing)
        assertNull(state.errorMessage)
        assertNull(state.usedDomain)
        assertTrue(state.latency.isEmpty())
        assertTrue(state.canRetry)
    }

    @Test
    fun 读回成功写入实际线路并清空错误() {
        val latency = listOf(DomainLatency("api.example.com", 42), DomainLatency("cdn.example.com", 118))
        val state = SettingsDiagnostics().failed("旧错误").succeeded(usedDomain = "api.example.com", latency = latency)

        assertEquals(latency, state.latency)
        assertEquals("api.example.com", state.usedDomain)
        assertNull(state.errorMessage)
    }

    @Test
    fun 失败时保留旧延迟行且错误单独给出() {
        val previous = SettingsDiagnostics().succeeded(
            usedDomain = "api.example.com",
            latency = listOf(DomainLatency("api.example.com", 42)),
        )

        val state = previous.failed("探活超时")

        assertEquals("探活超时", state.errorMessage)
        assertEquals(previous.latency, state.latency)
        assertEquals("api.example.com", state.usedDomain)
    }

    @Test
    fun 重试开始时拒绝重复发起() {
        val probing = SettingsDiagnostics().probingStarted()

        assertTrue(probing.probing)
        assertFalse(probing.canRetry)
        assertEquals(probing, probing.probingStarted())
    }

    @Test
    fun 探活期间保留旧的延迟行() {
        val content = SettingsDiagnostics().succeeded(
            usedDomain = "api.example.com",
            latency = listOf(DomainLatency("api.example.com", 42)),
        )

        val probing = content.probingStarted()

        assertEquals(content.latency, probing.latency)
    }

    @Test
    fun 探活结束只解锁按钮不动延迟与错误() {
        val probing = SettingsDiagnostics(
            probing = true,
            errorMessage = "探活超时",
            usedDomain = "api.example.com",
            latency = listOf(DomainLatency("api.example.com", 42)),
        )

        val finished = probing.probingFinished()

        assertFalse(finished.probing)
        assertTrue(finished.canRetry)
        assertEquals(probing.latency, finished.latency)
        assertEquals("探活超时", finished.errorMessage)
    }

    @Test
    fun 重新读回清掉错误且保留已有延迟行() {
        val content = SettingsDiagnostics(
            errorMessage = "网络超时，请稍后重试",
            usedDomain = "api.example.com",
            latency = listOf(DomainLatency("api.example.com", 42)),
        )

        val reloading = content.reloading()

        assertEquals(content.latency, reloading.latency)
        assertNull(reloading.errorMessage)
    }

    @Test
    fun `sortDomainLatencies 将可用节点按毫秒升序排前且超时负值沉底`() {
        val sorted = sortDomainLatencies(
            mapOf(
                "dead1.example" to -1,
                "slow.example" to 210,
                "fast.example" to 38,
                "dead2.example" to -1,
            ),
        )

        assertEquals(
            listOf(
                DomainLatency("fast.example", 38),
                DomainLatency("slow.example", 210),
                DomainLatency("dead1.example", -1),
                DomainLatency("dead2.example", -1),
            ),
            sorted,
        )
        assertTrue(sorted[0].isReachable)
        assertFalse(sorted[2].isReachable)
    }

    @Test
    fun `buildLineCandidates 合并去重候选节点并按延迟状态稳定排序`() {
        val nodes = buildLineCandidates(
            candidates = listOf("official1.example", "official2.example", "custom.example"),
            customDomains = listOf("custom.example"),
            selectedDomain = null,
            latency = listOf(
                DomainLatency("official1.example", -1),
                DomainLatency("official2.example", 65),
            ),
        )

        assertEquals(
            listOf(
                LineNodeOption("official2.example", isCustom = false, latencyMs = 65),
                LineNodeOption("custom.example", isCustom = true, latencyMs = null),
                LineNodeOption("official1.example", isCustom = false, latencyMs = -1),
            ),
            nodes,
        )
    }

    @Test
    fun `buildLineCandidates 不会因陈旧测速记录复活已删除的自定义域名`() {
        val nodes = buildLineCandidates(
            candidates = listOf("official.example"),
            customDomains = emptyList(),
            selectedDomain = null,
            latency = listOf(
                DomainLatency("deleted-custom.example", 15),
                DomainLatency("official.example", 60),
            ),
        )

        assertEquals(
            listOf(LineNodeOption("official.example", isCustom = false, latencyMs = 60)),
            nodes,
        )
    }

    @Test
    fun `buildLineCandidates 对未预先归一化的自定义域名与延迟记录也能正确匹配`() {
        val nodes = buildLineCandidates(
            candidates = listOf("custom.example"),
            customDomains = listOf("https://custom.example/"),
            selectedDomain = null,
            latency = listOf(DomainLatency("https://custom.example/", 33)),
        )

        assertEquals(
            listOf(LineNodeOption("custom.example", isCustom = true, latencyMs = 33)),
            nodes,
        )
    }

    @Test
    fun `settingsDiagnosticLines 呈现线路模式与超时文案`() {
        val lines = settingsDiagnosticLines(
            packageName = "com.jm3.app",
            versionName = "2.0.0",
            versionCode = 20000L,
            manufacturer = "Google",
            model = "Pixel",
            release = "15",
            sdkInt = 35,
            selectedDomain = "cdn1.example",
            usedDomain = "cdn1.example",
            activeDomains = "",
            latency = listOf(DomainLatency("cdn1.example", 42), DomainLatency("dead.example", -1)),
            paginationMode = com.jm3.core.settings.PaginationMode.INFINITE,
            themeMode = com.jm3.core.settings.ThemeMode.SYSTEM,
            dynamicColorEffective = false,
        ).associate { it.label to it.value }

        assertEquals("手动固定（cdn1.example）", lines["线路模式"])
        assertEquals("cdn1.example", lines["当前生效线路"])
        assertEquals("cdn1.example · 42 ms\ndead.example · 超时", lines["线路测速"])
    }

    private class FakeSettingsPort(
        override val appScope: CoroutineScope,
    ) : SettingsScaffoldPort {
        val settings = InMemorySettingsRepository()
        override val paginationMode: PaginationMode = PaginationMode.INFINITE
        var used: String? = "official.example"
        var candidates: List<String> = listOf("official.example")
        var latencyHandler: () -> Map<String, Int> = { mapOf("official.example" to 40) }
        var applyDomainsHandler: suspend (List<String>, String?) -> Unit = { custom, selected ->
            candidates = (listOfNotNull(selected) + custom + "official.example").distinct()
            used = selected ?: candidates.firstOrNull()
        }
        val snackbars = mutableListOf<String>()
        val callEvents = mutableListOf<String>()

        override suspend fun apiDomains(): List<String> = settings.apiDomains()
        override suspend fun setApiDomains(domains: List<String>) = settings.setApiDomains(domains)
        override suspend fun selectedApiDomain(): String? = settings.selectedApiDomain()
        override suspend fun setSelectedApiDomain(domain: String?) = settings.setSelectedApiDomain(domain)
        override suspend fun applyDomains(apiDomains: List<String>, selectedDomain: String?) =
            applyDomainsHandler(apiDomains, selectedDomain)
        override suspend fun <T> callRoutes(block: () -> T): SessionOutcome<T> = SessionOutcome.Ok(block())
        override fun usedDomain(): String? {
            callEvents += "usedDomain"
            return used
        }
        override fun candidateDomains(): List<String> {
            callEvents += "candidateDomains"
            return candidates
        }
        override fun domainLatency(): Map<String, Int> {
            callEvents += "domainLatency"
            return latencyHandler()
        }
        override fun selectPaginationMode(mode: PaginationMode) = Unit
        override fun selectBottomBarSize(size: BottomBarSize) = Unit
        override fun selectBottomBarForm(form: BottomBarForm) = Unit
        override fun selectWideScreenNavigation(navigation: WideScreenNavigation) = Unit
        override suspend fun clearHistory() = Unit
        override suspend fun clearDownloads() = Unit
        override suspend fun showSnackbar(message: String) {
            snackbars += message
        }
    }

    private fun newFields() = SettingsScaffoldFields(
        domainsInput = mutableStateOf(""),
        customDomainsText = mutableStateOf(""),
        selectedDomain = mutableStateOf(null),
        candidateDomains = mutableStateOf(emptyList()),
        applying = mutableStateOf(false),
        diagnostics = mutableStateOf(SettingsDiagnostics()),
        linePickerVisible = mutableStateOf(false),
        customDomainsVisible = mutableStateOf(false),
        clearTarget = mutableStateOf(null),
        clearing = mutableStateOf(false),
        disclaimerVisible = mutableStateOf(false),
        diagnosticsVisible = mutableStateOf(false),
    )

    private fun newState(
        scope: CoroutineScope,
        port: SettingsScaffoldPort,
        readerSettings: com.jm3.core.settings.ReaderSettings = InMemorySettingsRepository(),
    ): SettingsScaffoldState =
        SettingsScaffoldState(
            port = port,
            scope = scope,
            nav = AppRoutes(push = {}, replaceTop = {}),
            onBackRef = mutableStateOf<() -> Unit>({}),
            failureDetailRef = mutableStateOf({ e -> e?.message ?: "失败" }),
            fields = newFields(),
            readerState = ReaderSettingsState(readerSettings),
            versionName = "2.0.0",
            versionCode = 20000L,
            packageName = "com.jm3.app",
        )

    @Test
    fun `删除已固定的自定义域名时同步解除固定并清空旧测速结果`() = runTest {
        val port = FakeSettingsPort(this)
        port.settings.setApiDomains(listOf("custom.example"))
        port.settings.setSelectedApiDomain("custom.example")
        val state = newState(this, port)
        state.enter()
        advanceUntilIdle()
        state.probeLatency()
        advanceUntilIdle()
        assertEquals("custom.example", state.selectedDomain.value)
        assertTrue(state.diagnostics.value.latency.isNotEmpty())

        state.openCustomDomainsEditor()
        state.domainsInput.value = ""
        state.saveCustomDomains()
        advanceUntilIdle()

        assertNull(state.selectedDomain.value)
        assertNull(port.settings.selectedApiDomain())
        assertTrue(state.customDomains.isEmpty())
        assertTrue(state.diagnostics.value.latency.isEmpty())
        assertFalse(state.customDomainsVisible.value)
        assertTrue(state.lineCandidates.none { it.domain == "custom.example" })
    }

    @Test
    fun `保存非法自定义域名时拒收且不改存储与网关`() = runTest {
        val port = FakeSettingsPort(this)
        port.settings.setApiDomains(listOf("keep.example"))
        val state = newState(this, port)
        state.enter()
        advanceUntilIdle()

        var applyCalled = false
        port.applyDomainsHandler = { _, _ -> applyCalled = true }
        state.openCustomDomainsEditor()
        state.domainsInput.value = "bad host.com\nvalid.example"
        state.saveCustomDomains()
        advanceUntilIdle()

        assertFalse(applyCalled)
        assertEquals(listOf("keep.example"), port.settings.apiDomains())
        assertTrue(state.customDomainsVisible.value)
        assertEquals("存在无效域名，请检查格式后重试", port.snackbars.last())
    }

    @Test
    fun `probeLatency 先测速再读候选列表且并发切线后旧测速不覆写新状态`() = runTest {
        val port = FakeSettingsPort(this)
        port.used = "old.example"
        port.candidates = listOf("old.example")
        val state = newState(this, port)
        // 先验证单次测速调用顺序：domainLatency 必须在 usedDomain 与 candidateDomains 之前
        port.callEvents.clear()
        state.probeLatency()
        advanceUntilIdle()
        assertEquals(listOf("domainLatency", "usedDomain", "candidateDomains"), port.callEvents)

        // 再验证测速挂起期间发起切线，旧测速完成后不覆写新状态
        val probeGate = CompletableDeferred<Unit>()
        var blockProbeOnce = true
        val concurrentPort = object : SettingsScaffoldPort by port {
            override suspend fun <T> callRoutes(block: () -> T): SessionOutcome<T> {
                if (blockProbeOnce) {
                    blockProbeOnce = false
                    probeGate.await()
                    return SessionOutcome.Ok(
                        Triple("old-stale.example", listOf("old-stale.example"), listOf(DomainLatency("old-stale.example", 99))) as T,
                    )
                }
                return SessionOutcome.Ok(block())
            }
        }
        val concurrentState = newState(this, concurrentPort)
        concurrentState.probeLatency()
        runCurrent()
        assertTrue(concurrentState.diagnostics.value.probing)

        concurrentState.selectLine("node2.example")
        advanceUntilIdle()
        assertFalse(concurrentState.diagnostics.value.probing)
        assertEquals("node2.example", concurrentState.selectedDomain.value)
        assertEquals("node2.example", concurrentState.diagnostics.value.usedDomain)

        probeGate.complete(Unit)
        advanceUntilIdle()
        // 旧测速唤醒后不得覆写新网关的 usedDomain、candidateDomains 或 latency
        assertEquals("node2.example", concurrentState.diagnostics.value.usedDomain)
        assertTrue(concurrentState.diagnostics.value.latency.isEmpty())
    }

    @Test
    fun `selectLine 在切线失败时不写盘且状态保持一致`() = runTest {
        val port = FakeSettingsPort(this)
        val state = newState(this, port)
        port.applyDomainsHandler = { _, _ -> throw IllegalStateException("切线异常") }

        state.selectLine("node2.example")
        advanceUntilIdle()

        assertNull(port.settings.selectedApiDomain())
        assertNull(state.selectedDomain.value)
        assertTrue(port.snackbars.last().startsWith("切换线路失败"))
        assertFalse(state.applying.value)
    }

    @Test
    fun `selectLine 写盘失败时回滚已切换的热网关并保持旧选定线路`() = runTest {
        val base = FakeSettingsPort(this)
        base.settings.setApiDomains(listOf("custom.example"))
        base.settings.setSelectedApiDomain("custom.example")
        val applyHistory = mutableListOf<Pair<List<String>, String?>>()
        val port = object : SettingsScaffoldPort by base {
            override suspend fun applyDomains(apiDomains: List<String>, selectedDomain: String?) {
                applyHistory += apiDomains to selectedDomain
                base.applyDomains(apiDomains, selectedDomain)
            }

            override suspend fun setSelectedApiDomain(domain: String?) {
                if (domain == "node2.example") throw IllegalStateException("写盘失败")
                base.setSelectedApiDomain(domain)
            }
        }
        val state = newState(this, port)
        state.enter()
        advanceUntilIdle()
        applyHistory.clear()

        state.selectLine("node2.example")
        advanceUntilIdle()

        assertEquals(
            listOf<Pair<List<String>, String?>>(
                listOf("custom.example") to "node2.example",
                listOf("custom.example") to "custom.example",
            ),
            applyHistory,
        )
        assertEquals("custom.example", base.settings.selectedApiDomain())
        assertEquals("custom.example", state.selectedDomain.value)
        assertEquals("custom.example", base.used)
        assertTrue(base.snackbars.last().startsWith("切换线路失败"))
        assertFalse(state.applying.value)
    }

    @Test
    fun `saveCustomDomains 在保存域名列表写盘失败时回滚热网关`() = runTest {
        val base = FakeSettingsPort(this)
        base.settings.setApiDomains(listOf("keep.example"))
        base.settings.setSelectedApiDomain("keep.example")
        val applyHistory = mutableListOf<Pair<List<String>, String?>>()
        val port = object : SettingsScaffoldPort by base {
            override suspend fun applyDomains(apiDomains: List<String>, selectedDomain: String?) {
                applyHistory += apiDomains to selectedDomain
                base.applyDomains(apiDomains, selectedDomain)
            }

            override suspend fun setApiDomains(domains: List<String>) {
                throw IllegalStateException("保存列表写盘失败")
            }
        }
        val state = newState(this, port)
        state.enter()
        advanceUntilIdle()
        applyHistory.clear()

        state.openCustomDomainsEditor()
        state.domainsInput.value = "new.example"
        state.saveCustomDomains()
        advanceUntilIdle()

        assertEquals(
            listOf<Pair<List<String>, String?>>(
                listOf("new.example") to null,
                listOf("keep.example") to "keep.example",
            ),
            applyHistory,
        )
        assertEquals(listOf("keep.example"), base.settings.apiDomains())
        assertEquals("keep.example", base.settings.selectedApiDomain())
        assertEquals("keep.example", state.selectedDomain.value)
        assertEquals("keep.example", base.used)
        assertTrue(base.snackbars.last().startsWith("保存域名失败"))
    }

    @Test
    fun `saveCustomDomains 在清理固定线路写盘失败时回滚已写入的域名列表与热网关`() = runTest {
        val base = FakeSettingsPort(this)
        base.settings.setApiDomains(listOf("keep.example"))
        base.settings.setSelectedApiDomain("keep.example")
        val applyHistory = mutableListOf<Pair<List<String>, String?>>()
        val port = object : SettingsScaffoldPort by base {
            override suspend fun applyDomains(apiDomains: List<String>, selectedDomain: String?) {
                applyHistory += apiDomains to selectedDomain
                base.applyDomains(apiDomains, selectedDomain)
            }

            override suspend fun setSelectedApiDomain(domain: String?) {
                throw IllegalStateException("清空固定线路写盘失败")
            }
        }
        val state = newState(this, port)
        state.enter()
        advanceUntilIdle()
        applyHistory.clear()

        state.openCustomDomainsEditor()
        state.domainsInput.value = "new.example"
        state.saveCustomDomains()
        advanceUntilIdle()

        assertEquals(
            listOf<Pair<List<String>, String?>>(
                listOf("new.example") to null,
                listOf("keep.example") to "keep.example",
            ),
            applyHistory,
        )
        assertEquals(listOf("keep.example"), base.settings.apiDomains())
        assertEquals("keep.example", base.settings.selectedApiDomain())
        assertEquals("keep.example", state.selectedDomain.value)
        assertEquals("keep.example", base.used)
        assertTrue(base.snackbars.last().startsWith("保存域名失败"))
    }
}
