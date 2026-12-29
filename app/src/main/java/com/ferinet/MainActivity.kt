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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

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
    var status by remember { mutableStateOf("آماده؛ هسته اتصال VPN هنوز نصب نشده است") }
    var servers by remember { mutableStateOf(listOf<String>()) }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        status = if (result.resultCode == Activity.RESULT_OK) {
            "اجازهٔ سیستم VPN تأیید شد؛ برای اتصال واقعی هنوز هسته Xray و تونل داده لازم است."
        } else {
            "اجازهٔ VPN داده نشد؛ اتصال شروع نشد."
        }
    }

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier.fillMaxSize().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("FERINET", style = MaterialTheme.typography.headlineLarge)
                Text("مدیریت کانفیگ‌های پروکسی", style = MaterialTheme.typography.titleMedium)

                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("وضعیت اتصال", style = MaterialTheme.typography.titleMedium)
                        Text(status)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                val permissionIntent: Intent? = VpnService.prepare(context)
                                if (permissionIntent == null) {
                                    status = "اجازهٔ سیستم VPN قبلاً تأیید شده؛ هسته Xray و تونل داده هنوز لازم‌اند."
                                } else {
                                    vpnPermissionLauncher.launch(permissionIntent)
                                }
                            }) { Text("آماده‌سازی VPN") }
                            TextButton(onClick = { status = "قطع شده" }) { Text("قطع") }
                        }
                    }
                }

                OutlinedTextField(
                    value = config,
                    onValueChange = { config = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("لینک یا متن کانفیگ") },
                    minLines = 2
                )
                Button(
                    onClick = {
                        val candidate = config.trim()
                        if (candidate.isEmpty()) {
                            status = "ابتدا کانفیگ را وارد کن"
                        } else if (parseServerLines(candidate).isEmpty()) {
                            status = "فرمت کانفیگ شناخته نشد"
                        } else {
                            servers = (servers + parseServerLines(candidate)).distinct()
                            status = "کانفیگ به فهرست اضافه شد؛ برای اتصال، هسته VPN لازم است."
                            config = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("افزودن کانفیگ دستی") }

                OutlinedTextField(
                    value = subscription,
                    onValueChange = { subscription = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("لینک HTTPS اشتراک") },
                    minLines = 2
                )
                Button(
                    enabled = !loading,
                    onClick = {
                        val link = subscription.trim()
                        if (!link.startsWith("https://", ignoreCase = true)) {
                            status = "برای امنیت، فقط لینک HTTPS پذیرفته می‌شود."
                        } else {
                            scope.launch {
                                loading = true
                                status = "در حال دریافت اشتراک…"
                                try {
                                    val received = withContext(Dispatchers.IO) { downloadSubscription(link) }
                                    val parsed = parseServerLines(received)
                                    if (parsed.isEmpty()) {
                                        status = "دریافت انجام شد، اما لینک سرور پشتیبانی‌شده‌ای در پاسخ پیدا نشد."
                                    } else {
                                        servers = (servers + parsed).distinct()
                                        status = "${parsed.size} سرور از اشتراک خوانده شد."
                                    }
                                } catch (e: Exception) {
                                    status = "خطا در دریافت اشتراک: ${e.message ?: "ارتباط ناموفق"}"
                                } finally {
                                    loading = false
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (loading) "در حال دریافت…" else "دریافت و افزودن اشتراک") }

                Text("سرورها (${servers.size})", style = MaterialTheme.typography.titleMedium)
                if (servers.isEmpty()) {
                    Text("هنوز سروری اضافه نشده است.", style = MaterialTheme.typography.bodySmall)
                } else {
                    servers.take(50).forEachIndexed { index, server ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp)) {
                                Text("${index + 1}. ${server.substringBefore("://").uppercase()}")
                                Text(server.substringAfter("://").substringBefore("@").take(52), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    "نسخه آزمایشی 0.2.0 • دریافت و شناسایی لینک‌ها فعال است؛ اتصال واقعی هنوز به هسته Xray و Android VPN Service نیاز دارد.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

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
