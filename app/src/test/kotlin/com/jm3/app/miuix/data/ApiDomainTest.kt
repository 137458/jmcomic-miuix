package com.jm3.app.miuix.data

import android.content.Context
import android.content.ContextWrapper
import com.jm3.core.Jm3Gateway
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class ApiDomainTest {

    private lateinit var tempDir: File

    @AfterTest
    fun cleanUp() {
        if (::tempDir.isInitialized) tempDir.deleteRecursively()
    }

    private fun fakeContext(): Context {
        tempDir = Files.createTempDirectory("jm3-api-domain").toFile()
        return object : ContextWrapper(null) {
            override fun getApplicationContext(): Context = this
            override fun getFilesDir(): File = tempDir
        }
    }

    @Test
    fun `并发切换线路串行执行onSwitched且在迁移完成前不关闭旧网关`() = runTest {
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val closedOrder = mutableListOf<String>()
        val createdThreads = mutableListOf<String>()
        val domain = ApiDomain(fakeContext(), scope) { domains, _, _, _ ->
            createdThreads += Thread.currentThread().name
            val label = domains.joinToString(",")
            FakeGateway { closedOrder += label }
        }

        val firstSwitchedEntered = CompletableDeferred<Unit>()
        val releaseFirstSwitch = CompletableDeferred<Unit>()
        val activeCallbacks = AtomicInteger(0)
        val maxConcurrentCallbacks = AtomicInteger(0)

        val job1 = launch {
            domain.applyDomains(listOf("a.example.com"), selectedDomain = null) {
                val now = activeCallbacks.incrementAndGet()
                maxConcurrentCallbacks.updateAndGet { maxOf(it, now) }
                firstSwitchedEntered.complete(Unit)
                releaseFirstSwitch.await()
                // 迁移期间旧网关（此次为 null，不涉及）与当前网关都不得被并发关闭
                activeCallbacks.decrementAndGet()
            }
        }
        runCurrent()
        firstSwitchedEntered.await()

        val job2 = launch {
            domain.applyDomains(listOf("b.example.com"), selectedDomain = null) {
                val now = activeCallbacks.incrementAndGet()
                maxConcurrentCallbacks.updateAndGet { maxOf(it, now) }
                activeCallbacks.decrementAndGet()
            }
        }
        runCurrent()
        // 第一次切换的 onSwitched 尚未放行，第二次切换不得提前进入并关闭 a.example.com
        assertEquals(emptyList(), closedOrder, "第一次切换未完成时不得关闭旧网关")

        releaseFirstSwitch.complete(Unit)
        advanceUntilIdle()
        job1.join()
        job2.join()

        assertEquals(1, maxConcurrentCallbacks.get(), "onSwitched 必须严格串行执行")
        assertEquals(listOf("a.example.com"), closedOrder, "第二次切换完成后才关闭上一代网关")
        assertTrue(createdThreads.isNotEmpty())
        scope.cancel()
    }

    @Test
    fun `已初始化默认网关切到自定义线路时关闭旧默认网关且切回默认时重建实例`() = runTest {
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val closedLabels = mutableListOf<String>()
        val created = mutableListOf<Pair<String, Jm3Gateway>>()
        var seq = 0
        val domain = ApiDomain(fakeContext(), scope) { domains, _, _, _ ->
            seq++
            val label = if (domains.isEmpty()) "default-$seq" else domains.joinToString(",") + "-$seq"
            FakeGateway { closedLabels += label }.also { created += label to it }
        }

        // 冷启动先触发默认网关初始化
        val initialDefault = domain.gateway
        assertEquals(1, created.size)

        // 切到自定义线路：必须关闭已初始化的默认网关
        domain.applyDomains(listOf("custom.example.com"), selectedDomain = null) {}
        assertEquals(listOf("default-1"), closedLabels, "切换自定义线路后必须关闭旧默认网关")

        // 切回默认（空表）：必须重建默认网关实例，而非复用已被关闭的陈旧默认实例
        domain.applyDomains(emptyList(), selectedDomain = null) {}
        val restoredDefault = domain.gateway
        assertTrue(restoredDefault !== initialDefault, "切回默认线路必须重建新实例而非复用陈旧 defaultGateway")
        assertEquals(listOf("default-1", "custom.example.com-2"), closedLabels)
        assertEquals(3, created.size)
        scope.cancel()
    }

    @Test
    fun `切换手动固定线路时即使自定义列表未变也会重建网关并释放旧网关`() = runTest {
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val closedLabels = mutableListOf<String>()
        val selectedSeen = mutableListOf<String?>()
        var seq = 0
        val domain = ApiDomain(fakeContext(), scope) { _, _, selected, _ ->
            seq++
            selectedSeen += selected
            val label = (selected ?: "auto") + "-$seq"
            FakeGateway { closedLabels += label }
        }

        // 先切到固定节点
        domain.applyDomains(emptyList(), selectedDomain = "https://cdn1.example/") {}
        // 重复相同固定节点与空自定义列表：必须跳过
        domain.applyDomains(emptyList(), selectedDomain = "cdn1.example") {}
        // 切回自动模式：必须重建并关闭旧的固定节点网关
        domain.applyDomains(emptyList(), selectedDomain = null) {}

        assertEquals(listOf<String?>("cdn1.example", null), selectedSeen)
        assertEquals(listOf("cdn1.example-1"), closedLabels)
        scope.cancel()
    }
}
