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
private val FerinetPanelAlt = Color(0xFF0B2434)
private val FerinetBlue = Color(0xFF168BFF)
private val FerinetCyan = Color(0xFF00E5F0)
private val FerinetMuted = Color(0xFF86A9BC)
private val FerinetText = Color(0xFFEAFBFF)
private val FerinetGreen = Color(0xFF48F0B4)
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
        val wireGuardConnected = wireGuard.phase == FerinetWireGuard.Phase.CONNECTED
        val connected = state.isRunning || wireGuardConnected
        val downSamples = downloadHistory.toList()
        val upSamples = uploadHistory.toList()
        var showWireGuardNotice by remember { mutableStateOf(false) }
        var showSubscriptionDialog by remember { mutableStateOf(false) }
        var subscriptionUrl by remember { mutableStateOf("") }
        var subscriptionError by remember { mutableStateOf("") }
        var showHiddifyProfiles by remember { mutableStateOf(false) }
        var hiddifyProfilesLoading by remember { mutableStateOf(false) }
        val hiddifyProfiles = remember { mutableStateListOf<HiddifyFreeProfile>() }
        var showServerList by remember { mutableStateOf(true) }
        var selectedTab by remember { mutableStateOf(0) }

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
                Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF07131D)) {
                    Column(
                        modifier = Modifier.fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .statusBarsPadding()
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(15.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("POP STYLE  •  FERINET", color = Color(0xFF43D9B7), fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.6.sp)
                                Text("اتصال امن و آزاد", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
                            }
                            Box(
                                modifier = Modifier.size(48.dp)
                                    .background(Color(0xFF102B3B), CircleShape)
                                    .border(1.dp, Color(0xFF43D9B7).copy(alpha = .65f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("F", color = Color(0xFF43D9B7), fontSize = 24.sp, fontWeight = FontWeight.Black)
                            }
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(30.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF102534))
                        ) {
                            Box(
                                modifier = Modifier.fillMaxWidth()
                                    .background(Brush.verticalGradient(listOf(Color(0xFF163C4B), Color(0xFF0D202D), Color(0xFF0A1924))))
                                    .padding(horizontal = 18.dp, vertical = 18.dp)
                            ) {
                                WorldMapBackdrop(Modifier.fillMaxWidth().height(210.dp).align(Alignment.TopCenter))
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.background(Color(0xFF071923).copy(alpha = .72f), RoundedCornerShape(30.dp))
                                            .border(1.dp, if (connected) Color(0xFF43D9B7) else Color.White.copy(alpha = .12f), RoundedCornerShape(30.dp))
                                            .padding(horizontal = 13.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        Box(Modifier.size(7.dp).background(if (connected) Color(0xFF43D9B7) else Color(0xFFFFC46B), CircleShape))
                                        Text(if (connected) "اتصال محافظت‌شده فعال است" else "هنوز متصل نشده‌اید", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(208.dp)) {
                                        Canvas(Modifier.fillMaxSize()) {
                                            val c = Offset(size.width / 2f, size.height / 2f)
                                            val r = size.minDimension / 2f
                                            drawCircle(Color(0xFF43D9B7).copy(alpha = .08f), r * .98f, c)
                                            drawCircle(Color(0xFF43D9B7).copy(alpha = .28f), r * .84f, c, style = Stroke(1.5.dp.toPx()))
                                            drawCircle(Color(0xFF43D9B7).copy(alpha = .13f), r * .66f, c)
                                            drawCircle(if (connected) Color(0xFF43D9B7) else Color(0xFF8CAAB7), r * .56f, c, style = Stroke(2.dp.toPx()))
                                        }
                                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text("⏻", color = if (connected) Color(0xFF43D9B7) else Color.White, fontSize = 53.sp, fontWeight = FontWeight.Light)
                                            Text(if (connected) "محافظت فعال" else "آماده اتصال", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black)
                                            Text(if (wireGuardConnected) "AMNEZIA / WIREGUARD" else "XRAY • VPN", color = Color(0xFF9CB8C4), fontSize = 9.sp, letterSpacing = 1.2.sp)
                                        }
                                    }
                                    Text(
                                        if (connected) "ترافیک دستگاه از تونل VPN عبور می‌کند" else "برای اتصال امن، دکمه زیر را لمس کنید",
                                        color = Color(0xFFB5C9D1), fontSize = 11.sp
                                    )
                                    Button(
                                        onClick = {
                                            lifecycleScope.launch {
                                                if (wireGuardConnected) FerinetWireGuard.disconnectForXray()
                                                onAction(MainAction.ToggleService)
                                            }
                                        },
                                        enabled = wireGuard.phase != FerinetWireGuard.Phase.CONNECTING && wireGuard.phase != FerinetWireGuard.Phase.FETCHING,
                                        modifier = Modifier.fillMaxWidth().height(58.dp),
                                        shape = RoundedCornerShape(20.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (state.isRunning) Color(0xFFB94D5C) else Color(0xFF43D9B7),
                                            contentColor = Color(0xFF071923)
                                        )
                                    ) {
                                        Text(
                                            if (state.isRunning) "قطع اتصال" else if (wireGuardConnected) "تغییر به Xray" else "اتصال سریع",
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.Black
                                        )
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
                                        color = Color(0xFF9CB8C4), fontSize = 10.sp
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            listOf("خانه", "اشتراک‌ها", "تنظیمات").forEachIndexed { index, label ->
                                val active = selectedTab == index
                                OutlinedButton(
                                    onClick = {
                                        selectedTab = index
                                        if (index == 2) onNavigate(MainDestination.Settings)
                                    },
                                    modifier = Modifier.weight(1f).height(44.dp),
                                    shape = RoundedCornerShape(15.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = if (active) Color(0xFF174B4B) else Color(0xFF102534),
                                        contentColor = if (active) Color(0xFF43D9B7) else Color(0xFFB5C9D1)
                                    )
                                ) {
                                    Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        if (selectedTab == 1) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(24.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF102534))
                            ) {
                                Column(Modifier.fillMaxWidth().padding(17.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text("مدیریت اشتراک‌ها", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Black)
                                    Text("لینک اشتراک V2Ray، VLESS، VMess، Trojan یا Shadowsocks را اضافه کن؛ سرورها بعد از دریافت به فهرست برنامه اضافه می‌شوند.", color = Color(0xFF9CB8C4), fontSize = 11.sp)
                                    Button(
                                        onClick = { subscriptionError = ""; showSubscriptionDialog = true },
                                        modifier = Modifier.fillMaxWidth().height(52.dp),
                                        shape = RoundedCornerShape(16.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF43D9B7), contentColor = Color(0xFF071923))
                                    ) {
                                        Text("＋  افزودن لینک اشتراک", fontWeight = FontWeight.Black)
                                    }
                                    OutlinedButton(
                                        onClick = { onAction(MainAction.UpdateSubscriptions) },
                                        modifier = Modifier.fillMaxWidth().height(48.dp),
                                        shape = RoundedCornerShape(15.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF43D9B7))
                                    ) {
                                        Text("⟳  به‌روزرسانی همه اشتراک‌ها", fontWeight = FontWeight.Bold)
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("سرورهای دریافت‌شده", color = Color(0xFFB5C9D1), fontSize = 11.sp)
                                        Text(servers.size.toString(), color = Color(0xFF43D9B7), fontSize = 13.sp, fontWeight = FontWeight.Black)
                                    }
                                    Text("برای افزودن لینک، آدرس اشتراک را کامل وارد کن. لینک‌های خصوصی را با دیگران به اشتراک نگذار.", color = Color(0xFF829EAA), fontSize = 10.sp)
                                }
                            }
                        } else {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(22.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF102534))
                            ) {
                                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                        Box(Modifier.size(38.dp).background(Color(0xFF174B4B), CircleShape), contentAlignment = Alignment.Center) {
                                            Text("WG", color = Color(0xFF43D9B7), fontSize = 11.sp, fontWeight = FontWeight.Black)
                                        }
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text("اتصال رایگان WireGuard", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                            Text("اتصال خودکار به سرورهای عمومی", color = Color(0xFF9CB8C4), fontSize = 10.sp)
                                        }
                                        Text(
                                            when (wireGuard.phase) {
                                                FerinetWireGuard.Phase.CONNECTED -> "متصل"
                                                FerinetWireGuard.Phase.CONNECTING, FerinetWireGuard.Phase.FETCHING -> "در حال اتصال"
                                                FerinetWireGuard.Phase.FAILED -> "ناموفق"
                                                else -> "آماده"
                                            },
                                            color = if (wireGuardConnected) Color(0xFF43D9B7) else Color(0xFF9CB8C4),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(wireGuard.message, color = Color(0xFF9CB8C4), fontSize = 10.sp)
                                    if (wireGuard.serverName.isNotBlank()) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(wireGuard.serverName, color = Color.White, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            if (wireGuard.latencyMs >= 0) Text(wireGuard.latencyMs.toString() + " ms", color = Color(0xFF43D9B7), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    Button(
                                        onClick = {
                                            if (wireGuardConnected) lifecycleScope.launch { FerinetWireGuard.toggle(this@FerinetMainActivity) }
                                            else showWireGuardNotice = true
                                        },
                                        enabled = wireGuard.phase != FerinetWireGuard.Phase.CONNECTING && wireGuard.phase != FerinetWireGuard.Phase.FETCHING,
                                        modifier = Modifier.fillMaxWidth().height(48.dp),
                                        shape = RoundedCornerShape(15.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = if (wireGuardConnected) Color(0xFFB94D5C) else Color(0xFF43D9B7), contentColor = Color(0xFF071923))
                                    ) {
                                        Text(if (wireGuardConnected) "قطع WireGuard" else "اتصال خودکار WireGuard", fontWeight = FontWeight.Black)
                                    }
                                }
                            }

                            if (showWireGuardNotice) {
                                AlertDialog(
                                    onDismissRequest = { showWireGuardNotice = false },
                                    title = { Text("سرورهای عمومی WireGuard") },
                                    text = { Text("این سرورها توسط اشخاص ثالث منتشر می‌شوند و FERINET مالک یا ناظر آن‌ها نیست. اپراتور سرور می‌تواند فراداده اتصال را ببیند؛ برای بانکداری و اطلاعات حساس از سرور ناشناس استفاده نکن. ادامه می‌دهی؟") },
                                    confirmButton = {
                                        TextButton(onClick = { showWireGuardNotice = false; startWireGuardConnection() }) { Text("ادامه و اتصال") }
                                    },
                                    dismissButton = { TextButton(onClick = { showWireGuardNotice = false }) { Text("لغو") } }
                                )
                            }

                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(22.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF102534))
                            ) {
                                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                    Text("پروفایل‌های رایگان Hiddify", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    Text("دریافت فهرست عمومی و انتخاب پروفایل برای اتصال با موتور Hiddify / sing-box.", color = Color(0xFF9CB8C4), fontSize = 10.sp)
                                    OutlinedButton(
                                        onClick = {
                                            showHiddifyProfiles = true
                                            if (hiddifyProfiles.isEmpty() && !hiddifyProfilesLoading) {
                                                hiddifyProfilesLoading = true
                                                lifecycleScope.launch {
                                                    try {
                                                        val loaded = withContext(Dispatchers.IO) { fetchHiddifyFreeProfiles() }
                                                        hiddifyProfiles.clear()
                                                        hiddifyProfiles.addAll(loaded)
                                                    } catch (error: Exception) {
                                                        Toast.makeText(
                                                            this@FerinetMainActivity,
                                                            "دریافت فهرست Hiddify ناموفق بود: " + (error.message ?: error.javaClass.simpleName),
                                                            Toast.LENGTH_LONG
                                                        ).show()
                                                    } finally {
                                                        hiddifyProfilesLoading = false
                                                    }
                                                }
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth().height(44.dp),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF43D9B7))
                                    ) {
                                        Text("نمایش پروفایل‌های رایگان")
                                    }
                                }
                            }

                            if (showHiddifyProfiles) {
                                AlertDialog(
                                    onDismissRequest = { showHiddifyProfiles = false },
                                    title = { Text("پروفایل‌های رایگان Hiddify") },
                                    text = {
                                        Column(
                                            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            if (hiddifyProfilesLoading) {
                                                Text("در حال دریافت فهرست…", color = Color(0xFF9CB8C4))
                                            } else if (hiddifyProfiles.isEmpty()) {
                                                Text("فهرست در دسترس نیست. اینترنت را بررسی و دوباره تلاش کن.", color = Color(0xFF9CB8C4))
                                            } else {
                                                hiddifyProfiles.forEach { profile ->
                                                    Card(
                                                        colors = CardDefaults.cardColors(containerColor = Color(0xFF0B1C28)),
                                                        shape = RoundedCornerShape(13.dp)
                                                    ) {
                                                        Column(
                                                            modifier = Modifier.fillMaxWidth().padding(11.dp),
                                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            Text(profile.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                                            Text(profile.tags, color = Color(0xFF43D9B7), fontSize = 10.sp)
                                                            if (profile.consentFa.isNotBlank()) Text(profile.consentFa, color = Color(0xFF9CB8C4), fontSize = 10.sp)
                                                            Text(
                                                                if (profile.isMix) "پروفایل Mix · اجرای مستقیم با موتور Hiddify" else "اجرای پروفایل با موتور Hiddify / sing-box",
                                                                color = Color(0xFF43D9B7),
                                                                fontSize = 10.sp
                                                            )
                                                            Button(
                                                                onClick = {
                                                                    showHiddifyProfiles = false
                                                                    connectHiddifyProfile(profile.url)
                                                                },
                                                                modifier = Modifier.fillMaxWidth(),
                                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF43D9B7), contentColor = Color(0xFF071923))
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

                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(22.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF102534))
                            ) {
                                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("سرور انتخاب‌شده", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                        Text("LIVE", color = Color(0xFF43D9B7), fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                                    }
                                    val selectedServerIndex = servers.indexOfFirst { it.guid == state.selectedGuid }
                                    val selectedServer = servers.getOrNull(selectedServerIndex)
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(if (selectedServerIndex >= 0) "سرور " + (selectedServerIndex + 1) else "انتخاب خودکار", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        Text(if (selectedServer != null && selectedServer.testDelayMillis > 0L) selectedServer.testDelayMillis.toString() + " ms" else "پینگ نامشخص", color = Color(0xFF43D9B7), fontSize = 11.sp)
                                    }
                                    OutlinedButton(
                                        onClick = { showServerList = !showServerList },
                                        modifier = Modifier.fillMaxWidth().height(44.dp),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF43D9B7))
                                    ) {
                                        Text(if (showServerList) "مخفی‌کردن فهرست سرورها" else "انتخاب سرور", fontWeight = FontWeight.Bold)
                                    }
                                    if (showServerList) {
                                        OutlinedButton(
                                            onClick = { mainViewModel.testAllRealPing() },
                                            enabled = servers.isNotEmpty() && !state.isTesting,
                                            modifier = Modifier.fillMaxWidth().height(42.dp),
                                            shape = RoundedCornerShape(13.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFB5C9D1))
                                        ) {
                                            Text(if (state.isTesting) "در حال تست پینگ…" else "تست پینگ همه سرورها", fontSize = 11.sp)
                                        }
                                        if (servers.isEmpty()) {
                                            Text("هنوز سروری دریافت نشده؛ از بخش اشتراک‌ها لینک اضافه کن.", color = Color(0xFF9CB8C4), fontSize = 11.sp)
                                        } else {
                                            servers.forEachIndexed { index, server ->
                                                val selected = server.guid == state.selectedGuid
                                                OutlinedButton(
                                                    onClick = { onAction(MainAction.SelectServer(server.guid)) },
                                                    modifier = Modifier.fillMaxWidth().height(60.dp),
                                                    shape = RoundedCornerShape(15.dp),
                                                    colors = ButtonDefaults.outlinedButtonColors(
                                                        containerColor = if (selected) Color(0xFF174B4B) else Color(0xFF0B1C28),
                                                        contentColor = Color.White
                                                    )
                                                ) {
                                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                        Column(horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                            Text("سرور " + (index + 1), color = if (selected) Color(0xFF43D9B7) else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                            Text(server.profile.configType.name, color = Color(0xFF9CB8C4), fontSize = 9.sp)
                                                        }
                                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                            Text(serverCountryFlags[server.guid] ?: "🌐", fontSize = 20.sp)
                                                            Text(
                                                                when {
                                                                    server.testDelayMillis > 0L -> server.testDelayMillis.toString() + " ms"
                                                                    server.testDelayMillis < 0L -> "ناموفق"
                                                                    else -> "تست‌نشده"
                                                                },
                                                                color = if (server.testDelayMillis > 0L) Color(0xFF43D9B7) else Color(0xFF9CB8C4),
                                                                fontSize = 10.sp,
                                                                fontWeight = FontWeight.Bold
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(22.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF102534))
                            ) {
                                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("مصرف اینترنت", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                        Text("LIVE MONITOR", color = Color(0xFF43D9B7), fontSize = 9.sp, fontWeight = FontWeight.Black)
                                    }
                                    TrafficChart(downSamples, upSamples)
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                        Column(Modifier.weight(1f).background(Color(0xFF0B1C28), RoundedCornerShape(14.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("↓ دانلود", color = Color(0xFF43D9B7), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            Text(formatSpeed(traffic.downloadBytesPerSecond), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black)
                                        }
                                        Column(Modifier.weight(1f).background(Color(0xFF0B1C28), RoundedCornerShape(14.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("↑ آپلود", color = Color(0xFF8BB8FF), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            Text(formatSpeed(traffic.uploadBytesPerSecond), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black)
                                        }
                                    }
                                }
                            }
                        }

                        if (showSubscriptionDialog) {
                            AlertDialog(
                                onDismissRequest = { showSubscriptionDialog = false },
                                title = { Text("افزودن لینک اشتراک") },
                                text = {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("لینک اشتراک را وارد کن. آدرس باید با http:// یا https:// شروع شود.", fontSize = 12.sp)
                                        androidx.compose.material3.OutlinedTextField(
                                            value = subscriptionUrl,
                                            onValueChange = { subscriptionUrl = it; subscriptionError = "" },
                                            modifier = Modifier.fillMaxWidth(),
                                            label = { Text("لینک اشتراک") },
                                            placeholder = { Text("https://example.com/sub/...") },
                                            singleLine = false,
                                            minLines = 2
                                        )
                                        if (subscriptionError.isNotBlank()) Text(subscriptionError, color = Color(0xFFCF6679), fontSize = 11.sp)
                                    }
                                },
                                confirmButton = {
                                    TextButton(onClick = {
                                        val link = subscriptionUrl.trim()
                                        if (!(link.startsWith("https://", true) || link.startsWith("http://", true))) {
                                            subscriptionError = "لینک معتبر http یا https وارد کن."
                                        } else {
                                            onAction(MainAction.ImportBatchConfig(link))
                                            subscriptionUrl = ""
                                            subscriptionError = ""
                                            showSubscriptionDialog = false
                                        }
                                    }) { Text("افزودن اشتراک") }
                                },
                                dismissButton = {
                                    TextButton(onClick = { showSubscriptionDialog = false }) { Text("انصراف") }
                                }
                            )
                        }

                        Text("FERINET  •  PRIVATE CONNECTION", color = Color(0xFF7896A3), fontSize = 9.sp, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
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
            .background(Color(0xFF04111D), RoundedCornerShape(14.dp)).padding(8.dp)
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
        val land = Color(0xFF168BFF).copy(alpha = 0.105f)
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
