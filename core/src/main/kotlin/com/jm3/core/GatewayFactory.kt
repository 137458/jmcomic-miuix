package com.jm3.core

import com.jm3.core.settings.Domains
import io.github.jukomu.jmcomic.core.client.impl.JmApiClient
import io.github.jukomu.jmcomic.core.config.JmConfiguration
import io.github.jukomu.jmcomic.core.net.OkHttpBuilder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * 按线路表构建网关。
 *
 * 启动期的域名只有两处来源：设置页填的自定义线路，以及上次刷新落盘的线路池。
 * 官方线路表不写进代码 —— 它由分发服务器下发（见 DomainTable.kt），随服务端变更而变；
 * 拉不到就沿用上次的池，池也没有时才回退到库自己的初始化链。
 */
object GatewayFactory {

    /**
     * 单域名探活超时。
     *
     * 库默认值偏大，而初始化链的探活要等全部域名返回（不是首个成功就放行），
     * 线路表里只要有一个死域名，冷启动就被钉住一个完整超时。
     */
    private const val DOMAIN_PROBE_TIMEOUT_MS = 1_500L

    /** 请求重试次数：库默认 5 次会让失效线路的重试链把首屏拖长。 */
    private const val RETRY_TIMES = 3

    /**
     * @param apiDomains 设置页的自定义线路，优先级最高。
     * @param cachedDomains 上次刷新落盘的官方线路池，供冷启动直接预置。
     * @param selectedDomain 用户手动固定的节点；null 表示自动选择最优线路。
     * @param onPoolRefreshed 刷新出新的官方线路池后回调，由调用方负责持久化（:core 不碰存储）。
     */
    fun create(
        apiDomains: List<String>,
        cachedDomains: List<String> = emptyList(),
        selectedDomain: String? = null,
        onPoolRefreshed: (List<String>) -> Unit = {},
    ): Jm3Gateway {
        val custom = Domains.normalize(apiDomains)
        val selected = Domains.normalizeSingle(selectedDomain)
        val pool = startupDomainPool(custom, Domains.normalize(cachedDomains), selected)
        val closed = AtomicBoolean(false)
        val cancelRefresh = AtomicReference<(() -> Unit)?>(null)
        return Jm3GatewayImpl.production(
            clientProvider = {
                val builder = JmConfiguration.Builder()
                    .domainProbeTimeoutMs(DOMAIN_PROBE_TIMEOUT_MS)
                    .retryTimes(RETRY_TIMES)
                if (custom.isNotEmpty()) builder.apiDomains(custom)
                val config = builder.build()
                val context = OkHttpBuilder.build(config)
                if (pool.isEmpty()) {
                    // 首次安装且没填自定义线路：没有可预置的池，只能走库的初始化链
                    // （拉分发服务器线路表 → 全域名探活 → setting，一次性约 3.5s），
                    // 跑完记住这次的池，下次冷启动就能零等待。
                    val client = JmApiClient(config, context.client, context.cookieManager, context.domainManager)
                    client.initializeAsync().whenComplete { _, _ ->
                        if (!closed.get()) persistDomainPool(client, onPoolRefreshed)
                    }
                    client
                } else {
                    // 库的 newApiClient 会立刻异步跑整条初始化，而请求侧的域名裁决
                    // （RetryAndDomainRedirectInterceptor → getBestDomain）要 blockUntilInitialized 等它跑完，
                    // 首屏因此固定多等 3.5-4.2s。这里自己装配客户端：先预置已知可用池并放行，
                    // 线路表的刷新推到首屏之后。
                    primeDomainManager(context.domainManager, pool)
                    val client = JmApiClient(config, context.client, context.cookieManager, context.domainManager)
                    if (selected != null) client.useDomain(selected)
                    if (!closed.get()) {
                        val cancel = refreshDomainPoolInBackground(
                            client = client,
                            custom = custom,
                            onPoolRefreshed = onPoolRefreshed,
                            selectedDomain = selected,
                        )
                        // 先发布句柄再核对 closed，避免 onClose 并发早于 set 执行导致调度器泄漏。
                        cancelRefresh.set(cancel)
                        if (closed.get()) cancelRefresh.getAndSet(null)?.invoke()
                    }
                    client
                }
            },
            onClose = {
                closed.set(true)
                cancelRefresh.getAndSet(null)?.invoke()
            },
            customDomains = custom,
        )
    }
}
