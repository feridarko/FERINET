package com.ferinet

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.ui.unit.dp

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
    var status by remember { mutableStateOf("آماده؛ هنوز هسته اتصال VPN نصب نشده است") }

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
                            Button(onClick = { status = "برای اتصال واقعی، هسته Xray و سرویس VPN باید یکپارچه شوند." }) {
                                Text("اتصال")
                            }
                            TextButton(onClick = { status = "قطع شده" }) { Text("قطع") }
                        }
                    }
                }

                OutlinedTextField(
                    value = config,
                    onValueChange = { config = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("لینک کانفیگ یا متن کانفیگ") },
                    minLines = 2
                )
                Button(
                    onClick = {
                        status = if (config.isBlank()) "ابتدا کانفیگ را وارد کن" else "کانفیگ دریافت شد؛ ذخیره و اجرای آن در نسخه بعدی اضافه می‌شود."
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("افزودن کانفیگ دستی") }

                Spacer(Modifier.height(2.dp))
                OutlinedTextField(
                    value = subscription,
                    onValueChange = { subscription = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("لینک Subscription") },
                    minLines = 2
                )
                Button(
                    onClick = {
                        status = if (subscription.isBlank()) "لینک اشتراک را وارد کن" else "لینک اشتراک وارد شد؛ دریافت و پردازش آن هنوز پیاده‌سازی نشده است."
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("افزودن اشتراک") }

                Text(
                    "نسخه آزمایشی 0.1.0 • پشتیبانی اجرایی VLESS / VMess / Trojan / Shadowsocks هنوز اضافه نشده است.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
