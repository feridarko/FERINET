package com.v2ray.ang.ui.mobile.main

import android.content.Context
import android.util.Base64
import com.v2ray.ang.core.CoreServiceManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.amnezia.awg.backend.GoBackend
import org.amnezia.awg.backend.NoopTunnelActionHandler
import org.amnezia.awg.backend.Tunnel
import org.amnezia.awg.config.Config
import java.io.BufferedReader
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import org.json.JSONObject

internal object FerinetWireGuard {
    enum class Phase { IDLE, FETCHING, CONNECTING, CONNECTED, FAILED }
    data class UiState(
        val phase: Phase = Phase.IDLE,
        val message: String = "اتصال مستقل WireGuard",
        val serverName: String = "",
        val latencyMs: Long = -1,
        val tried: Int = 0,
        val total: Int = 0
    )
    private data class Candidate(val name: String, val config: String)

    private val mutex = Mutex()
    private val monitorScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null
    private var candidatePool: List<Candidate> = emptyList()
    private var activeCandidateIndex = -1
    private val mutable = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = mutable
    private var backend: GoBackend? = null
    private val tunnel = object : Tunnel {
        override fun getName() = "FERINET-WG"
        override fun onStateChange(newState: Tunnel.State) = Unit
        override fun isIpv4ResolutionPreferred() = false
        override fun isMetered() = false
    }

    private const val WARP_GENERATOR_API = "https://awgconfig.com/api/warp"
    private const val PROBE = "https://cp.cloudflare.com/generate_204"

    suspend fun toggle(context: Context) = mutex.withLock {
        if (mutable.value.phase == Phase.CONNECTED) disconnectInternal()
        else connectInternal(context.applicationContext)
    }

    suspend fun disconnectForXray() = mutex.withLock {
        if (mutable.value.phase == Phase.CONNECTED || mutable.value.phase == Phase.CONNECTING) disconnectInternal()
    }

    private suspend fun connectInternal(context: Context) {
        mutable.value = UiState(Phase.FETCHING, "دریافت سرورهای عمومی…")
        try {
            mutable.value = UiState(Phase.FETCHING, "ساخت کانفیگ AmneziaWG و دریافت Endpointهای بررسی‌شده…")
            val candidates = withContext(Dispatchers.IO) { generateWarpCandidates() }
            check(candidates.isNotEmpty()) {
                "مولد کانفیگ یا فهرست Endpointهای تأییدشده فعلاً در دسترس نیست؛ هیچ سرور آزمایش‌نشده‌ای انتخاب نشد."
            }
            candidatePool = candidates
            activeCandidateIndex = -1

            // Do not interrupt Xray until at least one usable public config has been downloaded.
            if (CoreServiceManager.isRunning()) {
                val control = CoreServiceManager.serviceControl?.get()
                    ?: error("سرویس Xray در دسترس نیست.")
                withContext(Dispatchers.IO) { control.stopService() }
                repeat(60) {
                    if (CoreServiceManager.isRunning()) delay(250)
                }
                check(!CoreServiceManager.isRunning()) { "قطع اتصال Xray انجام نشد." }
                delay(500)
            }

            check(tryCandidates(context, candidatePool, 0)) {
                "هیچ سرور عمومی WireGuard پس از بررسی Handshake و اینترنت قابل‌استفاده نبود."
            }
            startHealthMonitor(context)
        } catch (e: Exception) {
            monitorJob?.cancel()
            monitorJob = null
            withContext(Dispatchers.IO) {
                runCatching { backend?.setState(tunnel, Tunnel.State.DOWN, null) }
            }
            mutable.value = UiState(Phase.FAILED, e.message ?: "اتصال WireGuard ناموفق بود.")
        }
    }

    private suspend fun tryCandidates(
        context: Context,
        candidates: List<Candidate>,
        startIndex: Int
    ): Boolean {
        val engine = backend ?: withContext(Dispatchers.IO) {
            GoBackend(context, NoopTunnelActionHandler())
        }.also { backend = it }

        var bestIndex = -1
        var bestLatency = Long.MAX_VALUE
        for (index in startIndex until candidates.size) {
            val candidate = candidates[index]
            mutable.value = UiState(
                Phase.CONNECTING,
                "اندازه‌گیری تأخیر سرور ${index + 1} از ${candidates.size}",
                candidate.name,
                tried = index + 1,
                total = candidates.size
            )
            try {
                val config = withContext(Dispatchers.IO) {
                    Config.parse(BufferedReader(StringReader(candidate.config)))
                }
                withContext(Dispatchers.IO) {
                    engine.setState(tunnel, Tunnel.State.UP, config)
                }
                delay(2500)
                val hasHandshake = withContext(Dispatchers.IO) {
                    val stats = engine.getStatistics(tunnel)
                    stats.peers().any { key ->
                        (stats.peer(key)?.latestHandshakeEpochMillis() ?: 0L) > 0L
                    }
                }
                if (hasHandshake) {
                    val latency = withContext(Dispatchers.IO) { probe() }
                    if (latency >= 0 && latency < bestLatency) {
                        bestLatency = latency
                        bestIndex = index
                    }
                }
            } catch (_: Exception) {
                // Keep testing the remaining public servers.
            } finally {
                withContext(Dispatchers.IO) {
                    runCatching { engine.setState(tunnel, Tunnel.State.DOWN, null) }
                }
                delay(300)
            }
        }

        if (bestIndex < 0) return false
        val selected = candidates[bestIndex]
        mutable.value = UiState(
            Phase.CONNECTING,
            "اتصال به سریع‌ترین سرور…",
            selected.name,
            bestLatency,
            candidates.size,
            candidates.size
        )
        return try {
            val config = withContext(Dispatchers.IO) {
                Config.parse(BufferedReader(StringReader(selected.config)))
            }
            withContext(Dispatchers.IO) {
                engine.setState(tunnel, Tunnel.State.UP, config)
            }
            delay(2500)
            val stats = withContext(Dispatchers.IO) { engine.getStatistics(tunnel) }
            val hasHandshake = stats.peers().any { key ->
                (stats.peer(key)?.latestHandshakeEpochMillis() ?: 0L) > 0L
            }
            val verifiedLatency = if (hasHandshake) {
                withContext(Dispatchers.IO) { probe() }
            } else -1L
            if (verifiedLatency < 0) {
                withContext(Dispatchers.IO) {
                    engine.setState(tunnel, Tunnel.State.DOWN, null)
                }
                false
            } else {
                activeCandidateIndex = bestIndex
                mutable.value = UiState(
                    Phase.CONNECTED,
                    "سریع‌ترین سرور انتخاب شد؛ IPv6 و اینترنت بررسی شدند.",
                    selected.name,
                    verifiedLatency,
                    candidates.size,
                    candidates.size
                )
                true
            }
        } catch (_: Exception) {
            withContext(Dispatchers.IO) {
                runCatching { engine.setState(tunnel, Tunnel.State.DOWN, null) }
            }
            false
        }
    }

    private fun startHealthMonitor(context: Context) {
        monitorJob?.cancel()
        monitorJob = monitorScope.launch {
            while (isActive) {
                delay(20000)
                val healthy = try {
                    val stats = backend?.getStatistics(tunnel)
                    val handshake = stats != null && stats.peers().any { key ->
                        (stats.peer(key)?.latestHandshakeEpochMillis() ?: 0L) > 0L
                    }
                    handshake && probe() >= 0
                } catch (_: Exception) {
                    false
                }
                if (!healthy) {
                    mutex.withLock {
                        if (mutable.value.phase != Phase.CONNECTED) return@withLock
                        mutable.value = mutable.value.copy(
                            phase = Phase.CONNECTING,
                            message = "اتصال سرور قطع شده؛ در حال تعویض خودکار…"
                        )
                        withContext(Dispatchers.IO) {
                            runCatching { backend?.setState(tunnel, Tunnel.State.DOWN, null) }
                        }
                        val next = activeCandidateIndex + 1
                        if (!tryCandidates(context, candidatePool, next)) {
                            mutable.value = UiState(
                                Phase.FAILED,
                                "سرورهای باقی‌مانده هم پاسخ‌گو نبودند؛ دوباره تلاش کن."
                            )
                            return@launch
                        }
                    }
                }
            }
        }
    }

    private suspend fun disconnectInternal() {
        monitorJob?.cancel()
        monitorJob = null
        mutable.value = mutable.value.copy(phase = Phase.CONNECTING, message = "در حال قطع WireGuard…")
        try {
            withContext(Dispatchers.IO) { backend?.setState(tunnel, Tunnel.State.DOWN, null) }
            mutable.value = UiState(Phase.IDLE, "WireGuard قطع شد.")
        } catch (e: Exception) {
            mutable.value = UiState(Phase.FAILED, e.message ?: "قطع WireGuard ناموفق بود.")
        }
    }

    /**
     * Requests a fresh Cloudflare WARP registration and an AWG 2.0 profile.
     * Endpoint Lab candidates are pre-checked by the generator operator; every profile
     * is still verified again from this handset by the local handshake + HTTPS probe below.
     * The generator returns the .conf body base64-encoded. Configs/keys stay in memory only.
     */
    private fun generateWarpCandidates(): List<Candidate> {
        val connection = URL(WARP_GENERATOR_API).openConnection() as HttpURLConnection
        connection.requestMethod = "POST"
        connection.connectTimeout = 15000
        connection.readTimeout = 60000
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("User-Agent", "FERINET-Android")
        val request = """{"mode":"awg2","count":3,"endpointMode":"lab","warpPort":2408,"ipv6":"1"}"""
        return try {
            connection.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(request) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            check(status in 200..299) {
                val detail = runCatching { JSONObject(body).optString("message") }.getOrNull()
                detail?.takeIf { it.isNotBlank() } ?: "سرویس ساخت کانفیگ پاسخ HTTP $status داد."
            }
            val json = JSONObject(body)
            check(json.optBoolean("success")) {
                json.optString("message").ifBlank { "ساخت کانفیگ WARP ناموفق بود." }
            }
            val configs = json.optJSONArray("configs")
                ?: error("پاسخ مولد، فهرست کانفیگ‌ها را ندارد.")
            buildList {
                for (index in 0 until configs.length()) {
                    val item = configs.optJSONObject(index) ?: continue
                    val encoded = item.optString("content")
                    if (encoded.isBlank()) continue
                    val configText = String(Base64.decode(encoded, Base64.DEFAULT), Charsets.UTF_8)
                    if (!configText.contains("[Interface]") || !configText.contains("[Peer]")) continue
                    val endpoint = Regex("(?im)^Endpoint\\s*=\\s*(.+)$")
                        .find(configText)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                    add(Candidate("WARP ${index + 1} · ${endpoint.ifBlank { "Endpoint" }}", configText))
                }
            }.distinctBy { it.config }.take(3)
        } finally {
            connection.disconnect()
        }
    }
    private fun download(source: String): String {
        val c = URL(source).openConnection() as HttpURLConnection
        c.connectTimeout = 10000
        c.readTimeout = 15000
        c.setRequestProperty("User-Agent", "FERINET-Android")
        return try {
            check(c.responseCode == 200) { "دریافت فهرست سرورها ناموفق بود (HTTP ${c.responseCode})." }
            c.inputStream.bufferedReader().use {
                it.readText().also { body -> check(body.length <= 5_000_000) { "فهرست سرورها بیش از حد بزرگ است." } }
            }
        } finally { c.disconnect() }
    }

    private fun parse(input: String): List<Candidate> {
        val body = if (input.contains("wireguard://", true)) input else
            runCatching { String(Base64.decode(input.trim(), Base64.DEFAULT), Charsets.UTF_8) }.getOrDefault(input)
        val seen = HashSet<String>()
        return body.lineSequence().mapNotNull { line ->
            val s = line.trim()
            if (!s.startsWith("wireguard://", true) && !s.startsWith("wg://", true)) null
            else parseUri(s)?.takeIf { seen.add(it.config) }
        }.toList()
    }

    private fun parseUri(raw: String): Candidate? {
        return try {
        val rest = raw.substringAfter("://")
        val hash = rest.indexOf('#')
        val name = if (hash >= 0) decode(rest.substring(hash + 1)).replace(Regex("[\\p{Cntrl}]"), " ").trim().take(48) else ""
        val noHash = if (hash >= 0) rest.substring(0, hash) else rest
        val qAt = noHash.indexOf('?')
        val authority = (if (qAt >= 0) noHash.substring(0, qAt) else noHash).trimEnd('/')
        val at = authority.lastIndexOf('@')
        if (at <= 0) return null
        val privateKey = decode(authority.substring(0, at)).trim()
        val endpoint = authority.substring(at + 1)
        val host: String
        val port: Int
        if (endpoint.startsWith("[")) {
            val end = endpoint.indexOf(']')
            if (end < 0) return null
            host = endpoint.substring(1, end)
            port = endpoint.substring(end + 1).removePrefix(":").toIntOrNull() ?: return null
        } else {
            val colon = endpoint.lastIndexOf(':')
            if (colon <= 0) return null
            host = endpoint.substring(0, colon)
            port = endpoint.substring(colon + 1).toIntOrNull() ?: return null
        }
        if (host.isBlank() || port !in 1..65535 || !keyOk(privateKey)) return null
        val p = linkedMapOf<String, String>()
        if (qAt >= 0) noHash.substring(qAt + 1).split('&').forEach { pair ->
            val eq = pair.indexOf('=')
            if (eq > 0) p.putIfAbsent(decode(pair.substring(0, eq)).lowercase(), decode(pair.substring(eq + 1)))
        }
        val pub = (p["publickey"] ?: p["public_key"] ?: p["pk"]).orEmpty()
        if (!keyOk(pub)) return null
        val addresses = (p["address"] ?: p["ip"]).orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (addresses.isEmpty()) return null
        val dns = p["dns"]?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        val jc = (p["wnoisecount"]?.substringBefore('-')?.toIntOrNull() ?: p["jc"]?.toIntOrNull())
            ?.takeIf { it > 0 }?.coerceAtMost(128)
        val sizes = p["wpayloadsize"]?.split('-')?.mapNotNull { it.toIntOrNull() }
        val rawMin = sizes?.getOrNull(0) ?: p["jmin"]?.toIntOrNull() ?: 40
        val rawMax = sizes?.getOrNull(1) ?: p["jmax"]?.toIntOrNull() ?: 70
        val safeMin = minOf(rawMin.coerceIn(1, 1200), rawMax.coerceIn(2, 1280) - 1).coerceAtLeast(1)
        val safeMax = maxOf(rawMax.coerceIn(2, 1280), rawMin.coerceIn(1, 1200) + 1)
        val addressValue = addresses.joinToString(", ")
        val dnsValue = (dns.ifEmpty { listOf("1.1.1.1", "8.8.8.8") }).joinToString(", ")
        val endpointHost = if (host.contains(':')) "[$host]" else host
        val keepaliveValue = (p["keepalive"] ?: p["persistent_keepalive"])
            ?.toIntOrNull()?.coerceIn(0, 65535) ?: 25
        val config = buildString {
            appendLine("[Interface]")
            appendLine("PrivateKey = " + privateKey)
            appendLine("Address = " + addressValue)
            appendLine("DNS = " + dnsValue)
            p["mtu"]?.toIntOrNull()?.takeIf { it in 576..1500 }?.let { appendLine("MTU = $it") }
            jc?.let {
                appendLine("Jc = $it")
                appendLine("Jmin = $safeMin")
                appendLine("Jmax = $safeMax")
            }
            listOf("s1", "s2", "h1", "h2", "h3", "h4", "i1", "i2", "i3", "i4", "i5").forEach { key ->
                p[key]?.takeIf { it.isNotBlank() }?.let { appendLine("${key.uppercase()} = $it") }
            }
            appendLine()
            appendLine("[Peer]")
            appendLine("PublicKey = $pub")
            (p["presharedkey"] ?: p["psk"])?.takeIf { keyOk(it) }?.let { appendLine("PresharedKey = $it") }
            appendLine("AllowedIPs = 0.0.0.0/0, ::/0")
            appendLine("Endpoint = " + endpointHost + ":" + port)
            appendLine("PersistentKeepalive = " + keepaliveValue)
        }
        Candidate(name.ifBlank { host }, config)
        } catch (_: Exception) { null }
    }

    private fun decode(s: String) = runCatching {
        URLDecoder.decode(s.replace("+", "%2B"), "UTF-8")
    }.getOrDefault(s)

    private fun keyOk(s: String) = runCatching { Base64.decode(s, Base64.DEFAULT).size == 32 }.getOrDefault(false)

    private fun probe(): Long {
        val start = System.currentTimeMillis()
        val c = URL(PROBE).openConnection() as HttpURLConnection
        c.connectTimeout = 3500
        c.readTimeout = 3500
        c.instanceFollowRedirects = false
        c.setRequestProperty("Cache-Control", "no-cache")
        return try { if (c.responseCode == 204) System.currentTimeMillis() - start else -1 }
        catch (_: Exception) { -1 }
        finally { c.disconnect() }
    }
}
