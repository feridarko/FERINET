package com.v2ray.ang.ui.mobile.main

import android.os.Bundle
import android.app.Activity
import android.net.VpnService
import android.net.TrafficStats
import android.os.Process
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.v2ray.ang.AppConfig
import com.v2ray.ang.core.CoreServiceManager
import com.v2ray.ang.handler.MmkvManager
import com.v2ray.ang.handler.NotificationManager as V2rayNotificationManager
import com.v2ray.ang.ui.mobile.main.component.MainDestination
import com.v2ray.ang.vm.MainViewModel
import java.net.InetAddress
import java.net.URL
import org.json.JSONObject

private val FerinetBackground = Color(0xFF030A12)
private val FerinetPanel = Color(0xFF071827)
private val FerinetPanelAlt = Color(0xFF1B1029)
private val FerinetBlue = Color(0xFF9B6BFF)
private val FerinetCyan = Color(0xFFB56CFF)
private val FerinetMuted = Color(0xFF86A9BC)
private val FerinetText = Color(0xFFEAFBFF)
private val FerinetGreen = Color(0xFFB88CFF)
private val FerinetRed = Color(0xFFFF647C)
private const val CENTRAL_SUBSCRIPTION_ENDPOINT = "https://ferinet-subscription.njferi2.workers.dev/"
private const val HIDDIFY_FREE_PROFILES_URL = "https://raw.githubusercontent.com/hiddify/hiddify-app/main/test.configs/free_configs"

private data class HiddifyFreeProfile(
    val title: String,
    val tags: String,
    val url: String,
    val isMix: Boolean,
    val consentFa: String
)

private fun fetchHiddifyFreeProfiles(): List<HiddifyFreeProfile> {
    val connection = URL(HIDDIFY_FREE_PROFILES_URL).openConnection()
    connection.connectTimeout = 10000
    connection.readTimeout = 15000
    val root = JSONObject(connection.getInputStream().bufferedReader().use { it.readText() })
    val profiles = root.optJSONArray("profiles") ?: return emptyList()
    return buildList {
        for (index in 0 until profiles.length()) {
            val item = profiles.optJSONObject(index) ?: continue
            val titleObject = item.optJSONObject("title")
            val title = titleObject?.optString("fa")?.takeIf { it.isNotBlank() }
                ?: titleObject?.optString("en")?.takeIf { it.isNotBlank() }
                ?: "پروفایل رایگان"
            val tagObject = item.optJSONObject("tags")
            val englishTags = tagObject?.optJSONArray("en")
            val persianTags = tagObject?.optJSONArray("fa")
            val tags = (0 until (persianTags?.length() ?: 0))
                .mapNotNull { persianTags?.optString(it) }
                .filter { it.isNotBlank() }
                .joinToString("، ")
                .ifBlank {
                    (0 until (englishTags?.length() ?: 0))
                        .mapNotNull { englishTags?.optString(it) }
                        .filter { it.isNotBlank() }
                        .joinToString("، ")
                }
            val rawTags = (0 until (englishTags?.length() ?: 0))
                .mapNotNull { englishTags?.optString(it) }
                .joinToString(" ")
            val consentFa = item.optJSONObject("consent")?.optString("fa").orEmpty()
            val link = item.optString("sublink").trim()
            if (link.startsWith("https://")) {
                add(HiddifyFreeProfile(title, tags.ifBlank { "رایگان" }, link, rawTags.contains("Mix", ignoreCase = true), consentFa))
            }
        }
    }
}

private data class TrafficSnapshot(val downloadBytesPerSecond: Float = 0f, val uploadBytesPerSecond: Float = 0f)

private fun countryFlag(code: String?): String {
    val value = code?.uppercase(java.util.Locale.ROOT) ?: return "🌐"
    if (value.length != 2 || !value.all { it in 'A'..'Z' }) return "🌐"
    return String(Character.toChars(0x1F1E6 + (value[0].code - 'A'.code))) + String(Character.toChars(0x1F1E6 + (value[1].code - 'A'.code)))
}

private fun lookupServerCountry(host: String): String? {
    return try {
        val ip = InetAddress.getByName(host).hostAddress ?: return null
        val connection = URL("https://ipwho.is/$ip").openConnection()
        connection.connectTimeout = 5000
        connection.readTimeout = 5000
        val json = JSONObject(connection.getInputStream().bufferedReader().use { it.readText() })
        if (json.optBoolean("success")) json.optString("country_code").takeIf { it.length == 2 } else null
    } catch (_: Exception) { null }
}

class FerinetMainActivity : MainActivity() {
    private var centralSyncInProgress = false
    private val trafficSnapshot = mutableStateOf(TrafficSnapshot())
    private val downloadHistory = mutableStateListOf<Float>()
    private val uploadHistory = mutableStateListOf<Float>()
    private val serverCountryFlags = mutableStateMapOf<String, String>()
    private var pendingHiddifyProfileUrl: String? = null
    private val hiddifyPermissionRequest = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val url = pendingHiddifyProfileUrl
        pendingHiddifyProfileUrl = null
        if (result.resultCode == Activity.RESULT_OK && !url.isNullOrBlank()) {
            launchHiddifyService(url)
        } else {
            Toast.makeText(this, "اجازهٔ اتصال VPN داده نشد.", Toast.LENGTH_SHORT).show()
        }
    }

    private val wireGuardPermissionRequest = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            lifecycleScope.launch { FerinetWireGuard.toggle(applicationContext) }
        } else {
            Toast.makeText(this, "اجازهٔ اتصال VPN داده نشد.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun connectHiddifyProfile(url: String) {
        pendingHiddifyProfileUrl = url
        val permissionIntent = VpnService.prepare(this)
        if (permissionIntent != null) {
            hiddifyPermissionRequest.launch(permissionIntent)
        } else {
            pendingHiddifyProfileUrl = null
            launchHiddifyService(url)
        }
    }

    private fun launchHiddifyService(url: String) {
        val intent = FerinetHiddifyVpnService.startIntent(this, url)
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
            Toast.makeText(this, "درخواست اتصال با موتور Hiddify ارسال شد.", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            android.util.Log.e("FERINET", "Cannot start Hiddify VPN service", e)
            Toast.makeText(this, "شروع سرویس Hiddify ناموفق بود: ${e.message ?: e.javaClass.simpleName}", Toast.LENGTH_LONG).show()
        }
    }

    private fun startWireGuardConnection() {
        val permissionIntent = VpnService.prepare(this)
        if (permissionIntent != null) wireGuardPermissionRequest.launch(permissionIntent)
        else lifecycleScope.launch { FerinetWireGuard.toggle(applicationContext) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // This screen owns the destructive Xray traffic-counter reads while visible.
        V2rayNotificationManager.setExternalTrafficMonitorEnabled(true)
        syncCentralSubscription()
        startTrafficMonitor()
    }

    private fun syncCentralSubscription() {
        if (centralSyncInProgress) return
        centralSyncInProgress = true
        lifecycleScope.launch {
            try {
                val centralSubscriptionId = withContext(Dispatchers.IO) {
                    MmkvManager.decodeSubscriptions().firstOrNull {
                        it.subscription.url == CENTRAL_SUBSCRIPTION_ENDPOINT
                    }?.guid
                }
                if (centralSubscriptionId != null) {
                    mainViewModel.onAction(MainAction.SelectGroup(centralSubscriptionId))
                    mainViewModel.onAction(MainAction.UpdateSubscriptions)
                } else {
                    mainViewModel.onAction(MainAction.ImportBatchConfig(CENTRAL_SUBSCRIPTION_ENDPOINT))
                }
            } catch (error: Exception) {
                Toast.makeText(
                    this@FerinetMainActivity,
                    "آماده‌سازی اشتراک مرکزی ناموفق بود: ${error.message ?: error.javaClass.simpleName}",
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                centralSyncInProgress = false
            }
        }
    }

    override fun onDestroy() {
        V2rayNotificationManager.setExternalTrafficMonitorEnabled(false)
        super.onDestroy()
    }

    private var previousUidRxBytes = TrafficStats.UNSUPPORTED.toLong()
    private var previousUidTxBytes = TrafficStats.UNSUPPORTED.toLong()

    private fun startTrafficMonitor() {
        lifecycleScope.launch {
            var previousSampleAt = System.currentTimeMillis()
            while (isActive) {
                delay(1000L)
                val now = System.currentTimeMillis()
                val elapsedSeconds = ((now - previousSampleAt).coerceAtLeast(1L)) / 1000f
                previousSampleAt = now

                // Android UID counters observe the VPN app's real network socket traffic.
                // Unlike Xray's queryAllOutboundTrafficStats(), these reads are non-destructive
                // and cannot be consumed by the foreground notification's sampler.
                val uidRx = TrafficStats.getUidRxBytes(Process.myUid())
                val uidTx = TrafficStats.getUidTxBytes(Process.myUid())
                val snapshot = if (
                    uidRx >= 0L && uidTx >= 0L &&
                    previousUidRxBytes >= 0L && previousUidTxBytes >= 0L
                ) {
                    val downDelta = (uidRx - previousUidRxBytes).coerceAtLeast(0L)
                    val upDelta = (uidTx - previousUidTxBytes).coerceAtLeast(0L)
                    TrafficSnapshot(downDelta / elapsedSeconds, upDelta / elapsedSeconds)
                } else if (CoreServiceManager.isRunning()) {
                    // Compatibility fallback for devices that do not expose per-UID counters.
                    withContext(Dispatchers.IO) {
                        val stats = CoreServiceManager.queryAllOutboundTrafficStats()
                        var down = 0L
                        var up = 0L
                        stats.forEach { stat ->
                            if (stat.tag == AppConfig.TAG_BLOCKED) return@forEach
                            when (stat.direction) {
                                AppConfig.DOWNLINK -> down += stat.value
                                AppConfig.UPLINK -> up += stat.value
                            }
                        }
                        TrafficSnapshot(down / elapsedSeconds, up / elapsedSeconds)
                    }
                } else {
                    TrafficSnapshot()
                }

                previousUidRxBytes = uidRx
                previousUidTxBytes = uidTx
                trafficSnapshot.value = snapshot
                downloadHistory.add(snapshot.downloadBytesPerSecond)
                uploadHistory.add(snapshot.uploadBytesPerSecond)
                while (downloadHistory.size > 36) downloadHistory.removeAt(0)
                while (uploadHistory.size > 36) uploadHistory.removeAt(0)
            }
        }
    }

    @Composable
    override fun MainContent(
        mainViewModel: MainViewModel,
        onAction: (MainAction) -> Unit,
        onNavigate: (MainDestination) -> Unit
    ) {
        val state by mainViewModel.uiState.collectAsState()
        val servers by mainViewModel.serversForGroup(state.selectedGroupId).collectAsState()
        val traffic = trafficSnapshot.value
        val wireGuard by FerinetWireGuard.state.collectAsState()
        var showWireGuardNotice by remember { mutableStateOf(false) }
        var showWelcome by remember {
            mutableStateOf(!getPreferences(MODE_PRIVATE).getBoolean("nexora_welcome_seen", false))
        }
        var showAddConfig by remember { mutableStateOf(false) }
        var configLink by remember { mutableStateOf("") }
        val wireGuardConnected = wireGuard.phase == FerinetWireGuard.Phase.CONNECTED
        val downSamples = downloadHistory.toList()
        val upSamples = uploadHistory.toList()
        var showServerList by remember { mutableStateOf(true) }
        var showHiddifyProfiles by remember { mutableStateOf(false) }
        var hiddifyProfilesLoading by remember { mutableStateOf(false) }
        val hiddifyProfiles = remember { mutableStateListOf<HiddifyFreeProfile>() }
        val connected = state.isRunning || wireGuardConnected
        LaunchedEffect(servers) {
            servers.forEach { server ->
                val host = server.profile.server?.trim().orEmpty()
                if (host.isNotEmpty() && !serverCountryFlags.containsKey(server.guid)) {
                    val code = withContext(Dispatchers.IO) { lookupServerCountry(host) }
                    serverCountryFlags[server.guid] = countryFlag(code)
                }
            }
        }

        androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = FerinetBackground) {
                    Column(
                        modifier = Modifier.fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .statusBarsPadding()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(17.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(top = 7.dp, bottom = 3.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier.size(68.dp)
                                    .background(Brush.verticalGradient(listOf(Color(0xFF32165A), Color(0xFF071827))), RoundedCornerShape(22.dp))
                                    .border(1.5.dp, FerinetCyan.copy(alpha = .75f), RoundedCornerShape(22.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(Modifier.size(49.dp)) {
                                    val p = Path().apply {
                                        moveTo(size.width * .5f, size.height * .05f)
                                        lineTo(size.width * .88f, size.height * .20f)
                                        lineTo(size.width * .82f, size.height * .62f)
                                        quadraticTo(size.width * .72f, size.height * .86f, size.width * .5f, size.height * .96f)
                                        quadraticTo(size.width * .28f, size.height * .86f, size.width * .18f, size.height * .62f)
                                        lineTo(size.width * .12f, size.height * .20f)
                                        close()
                                    }
                                    drawPath(p, FerinetCyan, style = Stroke(width = 2.5.dp.toPx()))
                                }
                                Text("F", color = FerinetText, fontSize = 29.sp, fontWeight = FontWeight.Black)
                            }
                            Text("NEXORA", color = FerinetText, fontSize = 27.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                            Text("SECURE • FAST • PRIVATE", color = FerinetMuted, fontSize = 10.sp, letterSpacing = 2.sp)
                            Box(
                                modifier = Modifier.background(if (connected) Color(0xFF321A4B) else Color(0xFF182A39), RoundedCornerShape(30.dp))
                                    .border(1.dp, if (connected) FerinetGreen.copy(alpha = .5f) else FerinetMuted.copy(alpha = .25f), RoundedCornerShape(30.dp))
                                    .padding(horizontal = 13.dp, vertical = 7.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    Box(Modifier.size(7.dp).background(if (connected) FerinetGreen else FerinetMuted, CircleShape))
                                    Text(if (connected) "آنلاین" else "آفلاین", color = if (connected) FerinetGreen else FerinetMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(30.dp),
                            colors = CardDefaults.cardColors(containerColor = FerinetPanel)
                        ) {
                            Box(
                                modifier = Modifier.fillMaxWidth()
                                    .background(Brush.verticalGradient(listOf(Color(0xFF21123D), Color(0xFF100B20), Color(0xFF0A0712))))
                                    .padding(horizontal = 19.dp, vertical = 20.dp)
                            ) {
                                WorldMapBackdrop(
                                    modifier = Modifier.fillMaxWidth().height(238.dp).align(Alignment.TopCenter)
                                )
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(9.dp)
                                ) {
                                    Text("وضعیت شبکه خصوصی", color = FerinetMuted, fontSize = 12.sp, letterSpacing = .5.sp)
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(232.dp)) {
                                        Canvas(Modifier.fillMaxSize()) {
                                            val c = Offset(size.width / 2f, size.height / 2f)
                                            val r = size.minDimension / 2f
                                            drawCircle(FerinetBlue.copy(alpha = .10f), r * .98f, c)
                                            drawCircle(FerinetCyan.copy(alpha = .22f), r * .88f, c, style = Stroke(1.dp.toPx()))
                                            drawCircle(FerinetBlue.copy(alpha = .5f), r * .73f, c, style = Stroke(2.dp.toPx()))
                                            drawCircle(FerinetCyan.copy(alpha = .10f), r * .58f, c)
                                            drawCircle(if (connected) FerinetGreen else FerinetCyan, r * .58f, c, style = Stroke(2.dp.toPx()))
                                            drawCircle(FerinetCyan.copy(alpha = .22f), r * .43f, c, style = Stroke(1.dp.toPx()))
                                        }
                                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                            Text("⏻", color = if (connected) FerinetGreen else FerinetCyan, fontSize = 48.sp, fontWeight = FontWeight.Light)
                                            Text(if (connected) "متصل" else "آماده اتصال", color = FerinetText, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                                            Text(if (wireGuardConnected) "VPN • WIREGUARD" else "VPN • XRAY", color = FerinetMuted, fontSize = 9.sp, letterSpacing = 1.5.sp)
                                        }
                                    }
                                    Text(
                                        if (connected) "ارتباط رمزگذاری‌شده فعال است" else "با یک لمس، اتصال امن خود را برقرار کن",
                                        color = FerinetMuted, fontSize = 11.sp
                                    )
                                    Button(
                                        onClick = { lifecycleScope.launch { if (wireGuardConnected) FerinetWireGuard.disconnectForXray(); onAction(MainAction.ToggleService) } },
                                        enabled = wireGuard.phase != FerinetWireGuard.Phase.CONNECTING && wireGuard.phase != FerinetWireGuard.Phase.FETCHING,
                                        modifier = Modifier.fillMaxWidth().height(56.dp),
                                        shape = RoundedCornerShape(18.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (state.isRunning) Color(0xFF6B2638) else FerinetCyan,
                                            contentColor = if (state.isRunning) Color.White else FerinetBackground
                                        )
                                    ) {
                                        Text(if (state.isRunning) "قطع اتصال" else if (wireGuardConnected) "تغییر به Xray" else "اتصال امن", fontSize = 16.sp, fontWeight = FontWeight.Black)
                                    }
                                    val currentStatus = state.status
                                    Text(
                                        when {
                                            wireGuardConnected -> "WireGuard متصل است"
                                            currentStatus == MainStatus.Connected -> "اتصال برقرار است"
                                            currentStatus == MainStatus.Disconnected -> "در انتظار اتصال"
                                            currentStatus == MainStatus.Testing -> "در حال بررسی سرور…"
                                            currentStatus is MainStatus.TestProgress -> currentStatus.progress
                                            currentStatus is MainStatus.ConnectionTest -> "آزمایش سرور انجام شد"
                                            else -> "آماده اتصال"
                                        },
                                        color = FerinetMuted, fontSize = 10.sp
                                    )
                                }
                            }
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(containerColor = FerinetPanel)
                        ) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                    Box(Modifier.size(42.dp).background(Color(0xFF321A4B), CircleShape), contentAlignment = Alignment.Center) {
                                        Text("WG", color = FerinetGreen, fontSize = 13.sp, fontWeight = FontWeight.Black)
                                    }
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text("AmneziaWG رایگان · WARP", color = FerinetText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                        Text("ساخت کانفیگ خودکار • انتخاب Endpoint آزمایش‌شده", color = FerinetMuted, fontSize = 10.sp)
                                    }
                                    Text(
                                        when (wireGuard.phase) {
                                            FerinetWireGuard.Phase.CONNECTED -> "متصل"
                                            FerinetWireGuard.Phase.CONNECTING, FerinetWireGuard.Phase.FETCHING -> "در حال بررسی"
                                            FerinetWireGuard.Phase.FAILED -> "ناموفق"
                                            else -> "آماده"
                                        },
                                        color = if (wireGuardConnected) FerinetGreen else FerinetMuted,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(wireGuard.message, color = FerinetMuted, fontSize = 11.sp)
                                if (wireGuard.serverName.isNotBlank()) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(wireGuard.serverName, color = FerinetText, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (wireGuard.latencyMs >= 0) Text("${wireGuard.latencyMs} ms", color = FerinetGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                if (wireGuard.phase == FerinetWireGuard.Phase.CONNECTING && wireGuard.total > 0) {
                                    Text("${wireGuard.tried} / ${wireGuard.total}", color = FerinetCyan, fontSize = 10.sp)
                                }
                                Button(
                                    onClick = {
                                        if (wireGuardConnected) {
                                            lifecycleScope.launch { FerinetWireGuard.toggle(this@FerinetMainActivity) }
                                        } else {
                                            showWireGuardNotice = true
                                        }
                                    },
                                    enabled = wireGuard.phase != FerinetWireGuard.Phase.CONNECTING && wireGuard.phase != FerinetWireGuard.Phase.FETCHING,
                                    modifier = Modifier.fillMaxWidth().height(48.dp),
                                    shape = RoundedCornerShape(15.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (wireGuardConnected) Color(0xFF6B2638) else FerinetGreen,
                                        contentColor = FerinetBackground
                                    )
                                ) {
                                    Text(if (wireGuardConnected) "قطع AmneziaWG" else "ساخت و اتصال خودکار", fontWeight = FontWeight.Black)
                                }
                            }
                        }
                        if (showWireGuardNotice) {
                            AlertDialog(
                                onDismissRequest = { showWireGuardNotice = false },
                                title = { Text("ساخت کانفیگ Cloudflare WARP / AmneziaWG") },
                                text = { Text("FERINET برای ساخت کانفیگ از سرویس awgconfig.com و ثبت دستگاه در Cloudflare WARP استفاده می‌کند. طبق توضیح سازنده، کلیدها و کانفیگ ذخیره نمی‌شوند؛ اما IP و اطلاعات فنی درخواست ممکن است در گزارش سرور ثبت شود. Endpointهای Lab از سمت سرویس بررسی می‌شوند و سپس خود گوشی هم Handshake و دسترسی اینترنت را آزمایش می‌کند. اتصال در همهٔ اپراتورها تضمین‌شده نیست. ادامه می‌دهی؟") },
                                confirmButton = {
                                    TextButton(onClick = {
                                        showWireGuardNotice = false
                                        startWireGuardConnection()
                                    }) { Text("ادامه و اتصال") }
                                },
                                dismissButton = {
                                    TextButton(onClick = { showWireGuardNotice = false }) { Text("لغو") }
                                }
                            )
                        }

                        if (showHiddifyProfiles) {
                            AlertDialog(
                                onDismissRequest = { showHiddifyProfiles = false },
                                title = { Text("کانفیگ‌های رایگان هیدیفای") },
                                text = {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        if (hiddifyProfilesLoading) {
                                            Text("در حال دریافت فهرست رسمی…", color = FerinetMuted)
                                        } else if (hiddifyProfiles.isEmpty()) {
                                            Text("فهرست در دسترس نیست. اتصال اینترنت را بررسی و دوباره تلاش کن.", color = FerinetMuted)
                                        } else {
                                            hiddifyProfiles.forEach { profile ->
                                                Card(
                                                    colors = CardDefaults.cardColors(containerColor = FerinetPanelAlt),
                                                    shape = RoundedCornerShape(13.dp)
                                                ) {
                                                    Column(
                                                        modifier = Modifier.fillMaxWidth().padding(11.dp),
                                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Text(profile.title, color = FerinetText, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                                        Text(profile.tags, color = FerinetCyan, fontSize = 10.sp)
                                                        if (profile.consentFa.isNotBlank()) {
                                                            Text(profile.consentFa, color = FerinetMuted, fontSize = 10.sp)
                                                        }
                                                        Text(
                                                            if (profile.isMix) "پروفایل Mix · اجرای مستقیم با موتور Hiddify"
                                                            else "اجرای پروفایل با موتور Hiddify / sing-box",
                                                            color = FerinetGreen,
                                                            fontSize = 10.sp
                                                        )
                                                        Button(
                                                            onClick = {
                                                                showHiddifyProfiles = false
                                                                connectHiddifyProfile(profile.url)
                                                            },
                                                            modifier = Modifier.fillMaxWidth(),
                                                            colors = ButtonDefaults.buttonColors(containerColor = FerinetCyan, contentColor = FerinetBackground)
                                                        ) {
                                                            Text("اتصال با Hiddify")
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                },
                                confirmButton = {
                                    TextButton(onClick = { showHiddifyProfiles = false }) { Text("بستن") }
                                }
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("مصرف اینترنت", color = FerinetText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Text("LIVE MONITOR", color = FerinetCyan, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                            }
                            TrafficChart(downSamples, upSamples)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Card(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(20.dp),
                                    colors = CardDefaults.cardColors(containerColor = FerinetPanelAlt)
                                ) {
                                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Text("↓  دانلود", color = FerinetCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        Text(formatSpeed(traffic.downloadBytesPerSecond), color = FerinetText, fontSize = 17.sp, fontWeight = FontWeight.Black)
                                        Text("دریافت داده", color = FerinetMuted, fontSize = 10.sp)
                                    }
                                }
                                Card(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(20.dp),
                                    colors = CardDefaults.cardColors(containerColor = FerinetPanelAlt)
                                ) {
                                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Text("↑  آپلود", color = FerinetBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        Text(formatSpeed(traffic.uploadBytesPerSecond), color = FerinetText, fontSize = 17.sp, fontWeight = FontWeight.Black)
                                        Text("ارسال داده", color = FerinetMuted, fontSize = 10.sp)
                                    }
                                }
                            }
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(containerColor = FerinetPanel)
                        ) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("سرور فعال", color = FerinetText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                        val selectedServerIndex = servers.indexOfFirst { it.guid == state.selectedGuid }
                                        val selectedServer = servers.getOrNull(selectedServerIndex)
                                        Text(
                                            if (selectedServerIndex >= 0) "NEXORA ${selectedServerIndex + 1}" else "هنوز سروری انتخاب نشده",
                                            color = FerinetCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold
                                        )
                                        if (selectedServer != null) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                                Text(serverCountryFlags[selectedServer.guid] ?: "🌐", fontSize = 17.sp)
                                                Text(
                                                    if (selectedServer.testDelayMillis > 0L) "${selectedServer.testDelayMillis} ms" else "پینگ نامشخص",
                                                    color = if (selectedServer.testDelayMillis > 0L) FerinetGreen else FerinetMuted,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                    Box(Modifier.size(42.dp).background(Color(0xFF321A4B), CircleShape), contentAlignment = Alignment.Center) {
                                        Text("⌁", color = FerinetCyan, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                OutlinedButton(
                                    onClick = { syncCentralSubscription() },
                                    modifier = Modifier.fillMaxWidth().height(46.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = FerinetCyan)
                                ) {
                                    Text("⟳  به‌روزرسانی سرورها", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Button(
                            onClick = { showAddConfig = true },
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = FerinetCyan, contentColor = FerinetBackground)
                        ) {
                            Text("＋  افزودن کانفیگ", fontWeight = FontWeight.Black, fontSize = 15.sp)
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("فهرست کانفیگ‌ها", color = FerinetText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                    Text("${servers.size} سرور در اشتراک", color = FerinetMuted, fontSize = 10.sp)
                                }
                                OutlinedButton(
                                    onClick = { showServerList = !showServerList },
                                    shape = RoundedCornerShape(13.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = FerinetCyan)
                                ) {
                                    Text(if (showServerList) "جمع‌کردن" else "نمایش")
                                }
                            }
                            OutlinedButton(
                                onClick = { mainViewModel.testAllRealPing() },
                                enabled = servers.isNotEmpty() && !state.isTesting,
                                modifier = Modifier.fillMaxWidth().height(46.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = FerinetCyan)
                            ) {
                                Text(if (state.isTesting) "در حال تست پینگ…" else "◉  تست پینگ همه سرورها")
                            }
                            if (showServerList) {
                                if (servers.isEmpty()) {
                                    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = FerinetPanel)) {
                                        Text("هنوز کانفیگی دریافت نشده؛ اشتراک را به‌روزرسانی کن.", color = FerinetMuted, fontSize = 12.sp, modifier = Modifier.padding(16.dp))
                                    }
                                } else {
                                    servers.forEachIndexed { index, server ->
                                        val selected = server.guid == state.selectedGuid
                                        OutlinedButton(
                                            onClick = { onAction(MainAction.SelectServer(server.guid)) },
                                            modifier = Modifier.fillMaxWidth().height(66.dp),
                                            shape = RoundedCornerShape(17.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = if (selected) Color(0xFF321A4B) else FerinetPanel,
                                                contentColor = FerinetText
                                            )
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Text("NEXORA ${index + 1}", color = if (selected) FerinetCyan else FerinetText, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                    Text(server.profile.configType.name, color = FerinetMuted, fontSize = 9.sp)
                                                }
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                                    Text(serverCountryFlags[server.guid] ?: "🌐", fontSize = 23.sp)
                                                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Text(
                                                        when {
                                                            server.testDelayMillis > 0L -> "${server.testDelayMillis} ms"
                                                            server.testDelayMillis < 0L -> "ناموفق"
                                                            else -> "تست‌نشده"
                                                        },
                                                        color = when {
                                                            server.testDelayMillis > 0L -> FerinetGreen
                                                            server.testDelayMillis < 0L -> FerinetRed
                                                            else -> FerinetMuted
                                                        },
                                                        fontWeight = FontWeight.Bold, fontSize = 11.sp
                                                    )
                                                    Text(if (selected) "سرور فعال" else "انتخاب سرور", color = FerinetMuted, fontSize = 9.sp)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (showAddConfig) {
                            AlertDialog(
                                onDismissRequest = { showAddConfig = false },
                                title = { Text("افزودن کانفیگ") },
                                text = {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text("لینک اشتراک یا کانفیگ را وارد کن تا به فهرست اضافه شود.", color = FerinetMuted, fontSize = 12.sp)
                                        androidx.compose.material3.OutlinedTextField(
                                            value = configLink,
                                            onValueChange = { configLink = it },
                                            modifier = Modifier.fillMaxWidth(),
                                            label = { Text("لینک کانفیگ یا اشتراک") },
                                            singleLine = true
                                        )
                                        OutlinedButton(
                                            onClick = {
                                                val link = configLink.trim()
                                                if (link.startsWith("https://") || link.startsWith("http://")) {
                                                    onAction(MainAction.ImportBatchConfig(link))
                                                    configLink = ""
                                                    showAddConfig = false
                                                    Toast.makeText(this@FerinetMainActivity, "درخواست افزودن کانفیگ ارسال شد.", Toast.LENGTH_SHORT).show()
                                                } else {
                                                    Toast.makeText(this@FerinetMainActivity, "لطفاً لینک معتبر وارد کن.", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) { Text("افزودن لینک") }
                                        Button(
                                            onClick = {
                                                showAddConfig = false
                                                showHiddifyProfiles = true
                                                if (hiddifyProfiles.isEmpty() && !hiddifyProfilesLoading) {
                                                    hiddifyProfilesLoading = true
                                                    lifecycleScope.launch {
                                                        try {
                                                            val loaded = withContext(Dispatchers.IO) { fetchHiddifyFreeProfiles() }
                                                            hiddifyProfiles.clear()
                                                            hiddifyProfiles.addAll(loaded)
                                                        } catch (error: Exception) {
                                                            Toast.makeText(this@FerinetMainActivity, "دریافت فهرست رایگان ناموفق بود: ${error.message ?: error.javaClass.simpleName}", Toast.LENGTH_LONG).show()
                                                        } finally {
                                                            hiddifyProfilesLoading = false
                                                        }
                                                    }
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            colors = ButtonDefaults.buttonColors(containerColor = FerinetCyan, contentColor = FerinetBackground)
                                        ) { Text("نمایش کانفیگ‌های رایگان") }
                                    }
                                },
                                confirmButton = {
                                    TextButton(onClick = { showAddConfig = false }) { Text("بستن") }
                                }
                            )
                        }

                        if (showWelcome) {
                            AlertDialog(
                                onDismissRequest = {
                                    showWelcome = false
                                    getPreferences(MODE_PRIVATE).edit().putBoolean("nexora_welcome_seen", true).apply()
                                },
                                title = { Text("به NEXORA خوش آمدید", fontWeight = FontWeight.Bold) },
                                text = {
                                    Text(
                                        "سلام به نکسورا خوش آمدید\\nتمام حقوق نکسورا متعلق به Farzam میباشد و از طریق پشتیبانی اپ میتونید در ارتباط باشید\\nپیروز و متصل باشید😎",
                                        color = FerinetText
                                    )
                                },
                                confirmButton = {
                                    Button(
                                        onClick = {
                                            showWelcome = false
                                            getPreferences(MODE_PRIVATE).edit().putBoolean("nexora_welcome_seen", true).apply()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = FerinetCyan, contentColor = FerinetBackground)
                                    ) { Text("متوجه شدم") }
                                }
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://t.me/iferioi")))
                                }.onFailure {
                                    Toast.makeText(this@FerinetMainActivity, "باز کردن تلگرام ممکن نشد.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            shape = RoundedCornerShape(15.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = FerinetCyan)
                        ) { Text("پشتیبانی تلگرام  @iferioi") }

                        OutlinedButton(
                            onClick = { onNavigate(MainDestination.Settings) },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(15.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = FerinetMuted)
                        ) {
                            Text("تنظیمات برنامه")
                        }
                        Text("NEXORA  •  SECURE CONNECTION", color = FerinetMuted, fontSize = 9.sp, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedValue(label: String, arrow: String, bytesPerSecond: Float, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text("$arrow $label", color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text(formatSpeed(bytesPerSecond), color = FerinetText, fontSize = 17.sp, fontWeight = FontWeight.Black)
    }
}

private fun formatSpeed(bytesPerSecond: Float): String {
    if (bytesPerSecond < 1024f) return String.format(java.util.Locale.US, "%.0f B/s", bytesPerSecond)
    if (bytesPerSecond < 1024f * 1024f) return String.format(java.util.Locale.US, "%.1f KB/s", bytesPerSecond / 1024f)
    return String.format(java.util.Locale.US, "%.2f MB/s", bytesPerSecond / (1024f * 1024f))
}

@Composable
private fun TrafficChart(download: List<Float>, upload: List<Float>) {
    Canvas(
        modifier = Modifier.fillMaxWidth().height(112.dp)
            .background(Color(0xFF100B20), RoundedCornerShape(14.dp)).padding(8.dp)
    ) {
        val w = size.width
        val h = size.height
        for (i in 1..3) {
            val y = h * i / 4f
            drawLine(FerinetMuted.copy(alpha = 0.13f), Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
        }
        val maxValue = (download + upload).maxOrNull()?.coerceAtLeast(1024f) ?: 1024f
        fun makePath(values: List<Float>): Path {
            val path = Path()
            if (values.isEmpty()) return path
            values.forEachIndexed { index, value ->
                val x = if (values.size == 1) 0f else w * index / (values.size - 1).toFloat()
                val y = h - (value / maxValue).coerceIn(0f, 1f) * (h * 0.88f) - h * 0.06f
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            return path
        }
        drawPath(makePath(download), FerinetCyan, style = Stroke(width = 2.4.dp.toPx()))
        drawPath(makePath(upload), FerinetBlue, style = Stroke(width = 2.4.dp.toPx()))
    }
}

@Composable
private fun WorldMapBackdrop(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val glow = FerinetCyan.copy(alpha = 0.075f)
        val land = Color(0xFF9B6BFF).copy(alpha = 0.105f)
        val w = size.width
        val h = size.height
        fun island(points: List<Pair<Float, Float>>) {
            val path = Path()
            points.forEachIndexed { index, point ->
                val x = point.first * w
                val y = point.second * h
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, land)
            drawPath(path, glow, style = Stroke(width = 1.dp.toPx()))
        }
        // Abstracted continent silhouettes: decorative only, not a geographic map.
        island(listOf(.08f to .30f, .14f to .19f, .23f to .18f, .29f to .25f, .25f to .34f, .20f to .39f, .17f to .52f, .11f to .45f))
        island(listOf(.24f to .53f, .30f to .55f, .33f to .66f, .29f to .82f, .25f to .73f, .22f to .61f))
        island(listOf(.43f to .24f, .50f to .18f, .58f to .22f, .62f to .31f, .57f to .38f, .53f to .49f, .46f to .43f, .42f to .33f))
        island(listOf(.57f to .50f, .63f to .48f, .67f to .60f, .64f to .77f, .59f to .70f, .56f to .59f))
        island(listOf(.65f to .25f, .72f to .17f, .84f to .20f, .91f to .31f, .86f to .40f, .76f to .37f, .70f to .44f, .65f to .35f))
        for (i in 0..5) {
            val x = w * (0.12f + i * 0.15f)
            drawLine(glow, Offset(x, h * .12f), Offset(x, h * .88f), strokeWidth = 0.6.dp.toPx())
        }
        for (i in 1..4) {
            val y = h * i / 5f
            drawLine(glow, Offset(w * .06f, y), Offset(w * .94f, y), strokeWidth = 0.6.dp.toPx())
        }
        val nodes = listOf(.17f to .34f, .28f to .61f, .49f to .30f, .61f to .58f, .79f to .29f, .87f to .37f)
        nodes.forEach { (x, y) ->
            drawCircle(FerinetCyan.copy(alpha = .32f), 2.2.dp.toPx(), Offset(w * x, h * y))
            drawCircle(FerinetCyan.copy(alpha = .12f), 7.dp.toPx(), Offset(w * x, h * y), style = Stroke(1.dp.toPx()))
        }
        drawLine(FerinetCyan.copy(alpha = .15f), Offset(w * .17f, h * .34f), Offset(w * .49f, h * .30f), 1.dp.toPx())
        drawLine(FerinetCyan.copy(alpha = .15f), Offset(w * .49f, h * .30f), Offset(w * .79f, h * .29f), 1.dp.toPx())
        drawLine(FerinetCyan.copy(alpha = .15f), Offset(w * .28f, h * .61f), Offset(w * .61f, h * .58f), 1.dp.toPx())
    }
}
