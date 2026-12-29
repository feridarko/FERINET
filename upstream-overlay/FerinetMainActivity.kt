package com.v2ray.ang.ui.mobile.main

import android.os.Bundle
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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

private data class TrafficSnapshot(val downloadBytesPerSecond: Float = 0f, val uploadBytesPerSecond: Float = 0f)

class FerinetMainActivity : MainActivity() {
    private var centralSyncInProgress = false
    private val trafficSnapshot = mutableStateOf(TrafficSnapshot())
    private val downloadHistory = mutableStateListOf<Float>()
    private val uploadHistory = mutableStateListOf<Float>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // This screen owns the destructive Xray traffic-counter reads while visible.
        V2rayNotificationManager.setExternalTrafficMonitorEnabled(true)
        syncCentralSubscription()
        startTrafficMonitor()
    }

    override fun onDestroy() {
        V2rayNotificationManager.setExternalTrafficMonitorEnabled(false)
        super.onDestroy()
    }

    private fun startTrafficMonitor() {
        lifecycleScope.launch {
            var previousSampleAt = System.currentTimeMillis()
            while (isActive) {
                delay(1000L)
                val now = System.currentTimeMillis()
                val elapsedSeconds = ((now - previousSampleAt).coerceAtLeast(1L)) / 1000f
                previousSampleAt = now

                val snapshot = if (CoreServiceManager.isRunning()) {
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

                trafficSnapshot.value = snapshot
                downloadHistory.add(snapshot.downloadBytesPerSecond)
                uploadHistory.add(snapshot.uploadBytesPerSecond)
                while (downloadHistory.size > 36) downloadHistory.removeAt(0)
                while (uploadHistory.size > 36) uploadHistory.removeAt(0)
            }
        }
    }

    private fun syncCentralSubscription() {
        if (centralSyncInProgress) return
        centralSyncInProgress = true
        lifecycleScope.launch {
            try {
                // Wait for MainViewModel's asynchronous initial group load before selecting.
                var centralSubscriptionId = withContext(Dispatchers.IO) {
                    MmkvManager.decodeSubscriptions().firstOrNull {
                        it.subscription.url == CENTRAL_SUBSCRIPTION_ENDPOINT
                    }?.guid
                }

                if (centralSubscriptionId == null) {
                    // ImportBatchConfig runs asynchronously and registers the URL as a subscription.
                    mainViewModel.onAction(MainAction.ImportBatchConfig(CENTRAL_SUBSCRIPTION_ENDPOINT))
                    withTimeoutOrNull(30_000L) {
                        while (centralSubscriptionId == null) {
                            delay(250L)
                            centralSubscriptionId = withContext(Dispatchers.IO) {
                                MmkvManager.decodeSubscriptions().firstOrNull {
                                    it.subscription.url == CENTRAL_SUBSCRIPTION_ENDPOINT
                                }?.guid
                            }
                        }
                    }
                }

                val subscriptionId = centralSubscriptionId
                    ?: error("اشتراک مرکزی در برنامه ثبت نشد")

                // SelectGroup ignores IDs until setupGroupTab has populated uiState.groups.
                val groupReady = withTimeoutOrNull(30_000L) {
                    mainViewModel.uiState.first { state -> state.groups.any { it.id == subscriptionId } }
                }
                if (groupReady == null) error("گروه اشتراک مرکزی بارگذاری نشد")

                mainViewModel.onAction(MainAction.SelectGroup(subscriptionId))
                // SelectGroup updates selectedGroupId synchronously; wait for that state before refreshing.
                withTimeoutOrNull(5_000L) {
                    mainViewModel.uiState.first { it.selectedGroupId == subscriptionId }
                } ?: error("انتخاب گروه اشتراک انجام نشد")

                mainViewModel.onAction(MainAction.UpdateSubscriptions)
            } catch (error: Exception) {
                Toast.makeText(
                    this@FerinetMainActivity,
                    "به‌روزرسانی سرورها ناموفق بود: ${error.message ?: error.javaClass.simpleName}",
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                centralSyncInProgress = false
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
        val downSamples = downloadHistory.toList()
        val upSamples = uploadHistory.toList()
        var showServerList by remember { mutableStateOf(true) }

        androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = FerinetBackground) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .statusBarsPadding()
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Box(
                                modifier = Modifier.size(62.dp).background(FerinetPanelAlt, RoundedCornerShape(21.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(Modifier.size(48.dp)) {
                                    val shield = Path().apply {
                                        moveTo(size.width * .5f, size.height * .06f)
                                        lineTo(size.width * .88f, size.height * .20f)
                                        lineTo(size.width * .82f, size.height * .64f)
                                        quadraticTo(size.width * .72f, size.height * .86f, size.width * .5f, size.height * .96f)
                                        quadraticTo(size.width * .28f, size.height * .86f, size.width * .18f, size.height * .64f)
                                        lineTo(size.width * .12f, size.height * .20f)
                                        close()
                                    }
                                    drawPath(shield, FerinetCyan.copy(alpha = .85f), style = Stroke(width = 2.dp.toPx()))
                                }
                                Text("F", color = FerinetText, fontSize = 29.sp, fontWeight = FontWeight.Black)
                            }
                            Text("FERINET", color = FerinetText, fontSize = 29.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                            Text("SECURE  •  FAST  •  PRIVATE", color = FerinetCyan, fontSize = 10.sp, letterSpacing = 2.sp)
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(28.dp),
                            colors = CardDefaults.cardColors(containerColor = FerinetPanel)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp, horizontal = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("وضعیت اتصال", color = FerinetMuted, fontSize = 13.sp)
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(224.dp)) {
                                    Canvas(Modifier.fillMaxSize()) {
                                        val center = Offset(size.width / 2f, size.height / 2f)
                                        val maxRadius = size.minDimension / 2f
                                        drawCircle(FerinetBlue.copy(alpha = 0.12f), radius = maxRadius * 0.96f, center = center, style = Stroke(width = 2.dp.toPx()))
                                        drawCircle(FerinetCyan.copy(alpha = 0.20f), radius = maxRadius * 0.78f, center = center, style = Stroke(width = 3.dp.toPx()))
                                        drawCircle(FerinetBlue.copy(alpha = 0.45f), radius = maxRadius * 0.62f, center = center, style = Stroke(width = 2.dp.toPx()))
                                        drawCircle(FerinetCyan.copy(alpha = 0.10f), radius = maxRadius * 0.49f, center = center)
                                        drawCircle(if (state.isRunning) FerinetGreen else FerinetCyan, radius = maxRadius * 0.49f, center = center, style = Stroke(width = 2.dp.toPx()))
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("⏻", color = if (state.isRunning) FerinetGreen else FerinetCyan, fontSize = 49.sp, fontWeight = FontWeight.Light)
                                        Text(if (state.isRunning) "متصل" else "متصل نیست", color = FerinetText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Text(
                                    if (state.isRunning) "تونل امن FERINET فعال است" else "برای شروع، دکمه اتصال را بزن",
                                    color = FerinetMuted,
                                    fontSize = 12.sp
                                )
                                Button(
                                    onClick = { onAction(MainAction.ToggleService) },
                                    modifier = Modifier.fillMaxWidth().height(54.dp),
                                    shape = RoundedCornerShape(17.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (state.isRunning) FerinetRed else FerinetCyan,
                                        contentColor = FerinetBackground
                                    )
                                ) {
                                    Text(if (state.isRunning) "قطع اتصال" else "اتصال VPN", fontWeight = FontWeight.Black, fontSize = 16.sp)
                                }
                                val currentStatus = state.status
                                Text(
                                    when (currentStatus) {
                                        MainStatus.Connected -> "اتصال برقرار است"
                                        MainStatus.Disconnected -> "در انتظار اتصال"
                                        MainStatus.Testing -> "در حال بررسی سرور…"
                                        is MainStatus.TestProgress -> currentStatus.progress
                                        is MainStatus.ConnectionTest -> "آزمایش سرور انجام شد"
                                    },
                                    color = FerinetMuted,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(containerColor = FerinetPanel)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(15.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("مانیتور زنده ترافیک", color = FerinetText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    Text("LIVE", color = FerinetCyan, fontSize = 10.sp, fontWeight = FontWeight.Black)
                                }
                                TrafficChart(downSamples, upSamples)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Card(modifier = Modifier.weight(1f), shape = RoundedCornerShape(17.dp), colors = CardDefaults.cardColors(containerColor = FerinetPanelAlt)) {
                                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                            SpeedValue("دانلود", "↓", traffic.downloadBytesPerSecond, FerinetCyan)
                                            Text("سرعت دریافت", color = FerinetMuted, fontSize = 10.sp)
                                        }
                                    }
                                    Card(modifier = Modifier.weight(1f), shape = RoundedCornerShape(17.dp), colors = CardDefaults.cardColors(containerColor = FerinetPanelAlt)) {
                                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                            SpeedValue("آپلود", "↑", traffic.uploadBytesPerSecond, FerinetBlue)
                                            Text("سرعت ارسال", color = FerinetMuted, fontSize = 10.sp)
                                        }
                                    }
                                }
                            }
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(containerColor = FerinetPanel)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(15.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("انتخاب سرور", color = FerinetCyan, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                    OutlinedButton(
                                        onClick = { showServerList = !showServerList },
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(if (showServerList) "بستن فهرست" else "فهرست کانفیگ‌ها (${servers.size})", color = FerinetCyan)
                                    }
                                }
                                val selectedServerIndex = servers.indexOfFirst { it.guid == state.selectedGuid }
                                Text(
                                    "سرور فعال: " + if (selectedServerIndex >= 0) "FERICONF ${selectedServerIndex + 1}" else "انتخاب نشده",
                                    color = FerinetMuted,
                                    fontSize = 12.sp
                                )
                                OutlinedButton(
                                    onClick = { mainViewModel.testAllRealPing() },
                                    enabled = servers.isNotEmpty() && !state.isTesting,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = FerinetCyan)
                                ) {
                                    Text(if (state.isTesting) "در حال تست پینگ..." else "تست پینگ همهٔ کانفیگ‌ها")
                                }
                                if (showServerList) {
                                    if (servers.isEmpty()) {
                                        Text("هنوز سروری دریافت نشده است. دکمه به‌روزرسانی سرورها را بزن.", color = FerinetMuted, fontSize = 12.sp)
                                    } else {
                                        servers.forEachIndexed { index, server ->
                                            OutlinedButton(
                                                onClick = { onAction(MainAction.SelectServer(server.guid)) },
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(14.dp),
                                                colors = ButtonDefaults.outlinedButtonColors(
                                                    containerColor = if (server.guid == state.selectedGuid) Color(0xFF103448) else FerinetPanelAlt,
                                                    contentColor = FerinetText
                                                )
                                            ) {
                                                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.Start) {
                                                    Text(
                                                        "FERICONF ${index + 1}",
                                                        color = if (server.guid == state.selectedGuid) FerinetCyan else FerinetText,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        server.profile.configType.name + "  •  " + when {
                                                            server.testDelayMillis > 0L -> "${server.testDelayMillis} ms"
                                                            server.testDelayMillis < 0L -> "پینگ ناموفق"
                                                            else -> "پینگ: تست‌نشده"
                                                        },
                                                        color = FerinetMuted,
                                                        fontSize = 10.sp
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = { syncCentralSubscription() },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("به‌روزرسانی سرورها", color = FerinetCyan, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { onNavigate(MainDestination.Settings) },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("تنظیمات FERINET", color = FerinetMuted)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("FERINET  •  POWERED BY XRAY", color = FerinetMuted, fontSize = 10.sp, modifier = Modifier.fillMaxWidth())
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
