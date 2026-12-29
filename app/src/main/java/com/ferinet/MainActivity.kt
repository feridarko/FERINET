package com.ferinet

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

private val Night = Color(0xFF080D17)
private val Panel = Color(0xFF111C2C)
private val PanelLight = Color(0xFF19283B)
private val Neon = Color(0xFF35D5FF)
private val Muted = Color(0xFF91A4BA)
private val White = Color(0xFFF3F8FF)
private val Green = Color(0xFF51D6A0)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { FerinetApp() }
    }
}

@Composable
private fun FerinetApp() {
    var config by remember { mutableStateOf("") }
    var subscription by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("آماده‌به‌کار؛ سرور یا اشتراک اضافه کن") }
    var servers by remember { mutableStateOf(listOf<String>()) }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        status = if (result.resultCode == Activity.RESULT_OK) {
            "مجوز VPN تأیید شد؛ این صفحه هنوز به سرویس اتصال FERINET متصل نشده است."
        } else {
            "مجوز VPN داده نشد."
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Neon,
            onPrimary = Night,
            secondary = Color(0xFF9B8CFF),
            background = Night,
            surface = Panel,
            onSurface = White,
            onBackground = White
        )
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(modifier = Modifier.fillMaxSize(), color = Night) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("FERINET", color = White, fontSize = 25.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                            Text("اتصال امن، تجربه‌ای روان", color = Muted, fontSize = 12.sp)
                        }
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(PanelLight, RoundedCornerShape(16.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("F", color = Neon, fontSize = 27.sp, fontWeight = FontWeight.Black)
                        }
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(28.dp),
                        colors = CardDefaults.cardColors(containerColor = Panel)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("وضعیت اتصال", color = Muted, fontSize = 13.sp)
                            Box(
                                modifier = Modifier
                                    .size(142.dp)
                                    .background(Color(0xFF10283A), CircleShape)
                                    .padding(8.dp)
                                    .background(Color(0xFF15364B), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("◉", color = Neon, fontSize = 38.sp)
                                    Text("آماده", color = White, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                                }
                            }
                            Text("برای شروع، سرور خودت را انتخاب کن", color = Muted, fontSize = 12.sp)
                            Button(
                                onClick = {
                                    val permissionIntent: Intent? = VpnService.prepare(context)
                                    if (permissionIntent == null) {
                                        status = "مجوز VPN قبلاً تأیید شده؛ اتصال از این صفحه هنوز راه‌اندازی نشده است."
                                    } else {
                                        vpnPermissionLauncher.launch(permissionIntent)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().height(52.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Neon, contentColor = Night)
                            ) {
                                Text("آماده‌سازی مجوز VPN", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                            Text(status, color = Muted, fontSize = 11.sp, lineHeight = 17.sp)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        InfoTile("سرورها", servers.size.toString(), Modifier.weight(1f))
                        InfoTile("پروتکل‌ها", "VLESS · VMess", Modifier.weight(1f))
                    }

                    SectionTitle("افزودن سرور", "لینک کانفیگ یا متن خام")
                    OutlinedTextField(
                        value = config,
                        onValueChange = { config = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("vless:// ، vmess:// ، trojan:// یا ss://") },
                        minLines = 2,
                        shape = RoundedCornerShape(16.dp),
                        colors = neonFieldColors()
                    )
                    Button(
                        onClick = {
                            val candidate = config.trim()
                            val parsed = parseServerLines(candidate)
                            when {
                                candidate.isEmpty() -> status = "ابتدا لینک یا کانفیگ را وارد کن."
                                parsed.isEmpty() -> status = "فرمت کانفیگ شناخته نشد."
                                else -> {
                                    servers = (servers + parsed).distinct()
                                    status = "${parsed.size} کانفیگ به فهرست اضافه شد."
                                    config = ""
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PanelLight, contentColor = Neon)
                    ) { Text("افزودن کانفیگ", fontWeight = FontWeight.Bold) }

                    SectionTitle("اشتراک", "دریافت سرورها از لینک HTTPS")
                    OutlinedTextField(
                        value = subscription,
                        onValueChange = { subscription = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("لینک HTTPS اشتراک") },
                        minLines = 2,
                        shape = RoundedCornerShape(16.dp),
                        colors = neonFieldColors()
                    )
                    Button(
                        enabled = !loading,
                        onClick = {
                            val link = subscription.trim()
                            if (!link.startsWith("https://", ignoreCase = true)) {
                                status = "فقط لینک HTTPS پذیرفته می‌شود."
                            } else {
                                scope.launch {
                                    loading = true
                                    status = "در حال دریافت اشتراک…"
                                    try {
                                        val received = withContext(Dispatchers.IO) { downloadSubscription(link) }
                                        val parsed = parseServerLines(received)
                                        if (parsed.isEmpty()) {
                                            status = "پاسخ دریافت شد، اما کانفیگ پشتیبانی‌شده‌ای پیدا نشد."
                                        } else {
                                            servers = (servers + parsed).distinct()
                                            status = "${parsed.size} سرور از اشتراک دریافت شد."
                                        }
                                    } catch (e: Exception) {
                                        status = "خطا در دریافت اشتراک: ${e.message ?: "ارتباط ناموفق"}"
                                    } finally {
                                        loading = false
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Neon, contentColor = Night)
                    ) {
                        Text(if (loading) "در حال دریافت…" else "دریافت و افزودن اشتراک", fontWeight = FontWeight.Bold)
                    }

                    SectionTitle("سرورهای من", "${servers.size} کانفیگ ذخیره‌شده در این نشست")
                    if (servers.isEmpty()) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = Panel)
                        ) {
                            Text("هنوز سروری اضافه نکرده‌ای. از بخش اشتراک یا افزودن دستی شروع کن.", color = Muted, modifier = Modifier.padding(18.dp), fontSize = 13.sp)
                        }
                    } else {
                        servers.take(50).forEachIndexed { index, server ->
                            ServerCard(index + 1, server)
                        }
                    }

                    Text(
                        "FERINET • رابط آزمایشی مشکی و آبی نئونی",
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        color = Muted,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoTile(title: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier, shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, color = Muted, fontSize = 12.sp)
            Text(value, color = White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SectionTitle(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, color = White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = Muted, fontSize = 11.sp)
    }
}

@Composable
private fun ServerCard(index: Int, server: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(17.dp),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier.size(40.dp).background(PanelLight, RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(index.toString().padStart(2, '0'), color = Neon, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(server.substringBefore("://").uppercase(), color = White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(
                    server.substringAfter("://").substringBefore("@").take(48),
                    color = Muted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text("●", color = Green, fontSize = 10.sp)
        }
    }
}

@Composable
private fun neonFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Neon,
    unfocusedBorderColor = Color(0xFF304158),
    focusedLabelColor = Neon,
    unfocusedLabelColor = Muted,
    focusedTextColor = White,
    unfocusedTextColor = White,
    cursorColor = Neon
)

private fun downloadSubscription(link: String): String {
    val connection = (URL(link).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 15000
        readTimeout = 20000
        instanceFollowRedirects = true
        setRequestProperty("Accept", "text/plain, */*")
        setRequestProperty("User-Agent", "FERINET-Android")
    }
    try {
        val code = connection.responseCode
        if (code !in 200..299) error("HTTP $code")
        return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    } finally {
        connection.disconnect()
    }
}

private fun parseServerLines(raw: String): List<String> {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return emptyList()
    val schemes = listOf("vless://", "vmess://", "trojan://", "ss://")
    fun extract(text: String): List<String> = text
        .lineSequence()
        .map { it.trim() }
        .filter { line -> schemes.any { line.startsWith(it, ignoreCase = true) } }
        .distinct()
        .toList()

    val direct = extract(trimmed)
    if (direct.isNotEmpty()) return direct

    val compact = trimmed.replace("\\s".toRegex(), "")
    val decoded = try {
        String(Base64.decode(compact, Base64.DEFAULT or Base64.URL_SAFE), Charsets.UTF_8)
    } catch (_: IllegalArgumentException) {
        ""
    }
    return extract(decoded)
}
