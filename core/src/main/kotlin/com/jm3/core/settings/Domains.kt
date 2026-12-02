package com.jm3.core.settings

import com.jm3.core.CoverLocator
import okhttp3.HttpUrl

/** 线路域名归一化：去空白项、去协议头、去尾部斜杠、校验合法 host、同项去重保序。 */
object Domains {

    /**
     * 兜底官方镜像：库内线路裁决在冷启动时还没就绪，首批请求也要能带上会话。
     *
     * 只此一处定义：网关铺 Cookie 与库内登录域兜底都从这里取，改一处就够。
     */
    val FALLBACK_MIRRORS: List<String> = listOf("18comic.vip", "18comic.org")

    /**
     * 单条线路域名归一化与合法 host 校验：
     * 经过 [CoverLocator.hostOf] 去协议/路径/端口/前导点后，要求仅含合法 ASCII 域名字符且可通过 OkHttp [HttpUrl] 校验，
     * 防止含空格、中文或非法符号的输入导致底层 `domainLatency()` 整轮抛出 `IllegalArgumentException`。
     */
    fun normalizeSingle(raw: String?): String? {
        val host = CoverLocator.hostOf(raw)
        if (host.isEmpty()) return null
        if (!host.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '.' || it == '-' }) {
            return null
        }
        val valid = runCatching {
            HttpUrl.Builder().scheme("https").host(host).build().host.isNotEmpty()
        }.getOrDefault(false)
        return if (valid) host else null
    }

    fun normalize(raw: List<String>): List<String> =
        raw.asSequence()
            .mapNotNull(::normalizeSingle)
            .distinct()
            .toList()

    /** 落盘文本解码：一行一条，逐行归一（旧数据里的协议头、空行、重复项在这一步收敛）。 */
    fun decode(raw: String?): List<String> = normalize(raw?.split('\n') ?: emptyList())

    /** 落盘文本编码：先归一再拼接，保证 `decode(encode(x))` 与 `normalize(x)` 一致。 */
    fun encode(domains: List<String>): String = normalize(domains).joinToString("\n")
}
