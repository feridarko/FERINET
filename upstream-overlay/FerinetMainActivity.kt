package com.v2ray.ang.ui.mobile.main

import android.content.Intent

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.v2ray.ang.enums.EConfigType
import com.v2ray.ang.ui.mobile.SubEditActivity
import com.v2ray.ang.ui.mobile.main.component.MainDestination
import com.v2ray.ang.vm.MainViewModel

private val FerinetBackground = Color(0xFF080D17)
private val FerinetPanel = Color(0xFF111C2C)
private val FerinetPanelAlt = Color(0xFF19283B)
private val FerinetNeon = Color(0xFF35D5FF)
private val FerinetMuted = Color(0xFF91A4BA)
private val FerinetText = Color(0xFFF3F8FF)
private val FerinetGreen = Color(0xFF51D6A0)

class FerinetMainActivity : MainActivity() {
    @Composable
    override fun MainContent(
        mainViewModel: MainViewModel,
        onAction: (MainAction) -> Unit,
        onNavigate: (MainDestination) -> Unit
    ) {
        val state by mainViewModel.uiState.collectAsState()
        var showSubscriptionDialog by remember { mutableStateOf(false) }
        var subscriptionUrl by remember { mutableStateOf("") }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = FerinetBackground) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("FERINET", color = FerinetText, fontSize = 26.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                                Text("اتصال امن، تجربه‌ای روان", color = FerinetMuted, fontSize = 12.sp)
                            }
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(FerinetPanelAlt, RoundedCornerShape(16.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("F", color = FerinetNeon, fontSize = 28.sp, fontWeight = FontWeight.Black)
                            }
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(28.dp),
                            colors = CardDefaults.cardColors(containerColor = FerinetPanel)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(13.dp)
                            ) {
                                Text("وضعیت اتصال", color = FerinetMuted, fontSize = 13.sp)
                                Box(
                                    modifier = Modifier
                                        .size(142.dp)
                                        .background(Color(0xFF10283A), CircleShape)
                                        .padding(8.dp)
                                        .background(Color(0xFF15364B), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(if (state.isRunning) "●" else "◉", color = if (state.isRunning) FerinetGreen else FerinetNeon, fontSize = 38.sp)
                                        Text(if (state.isRunning) "متصل" else "آماده", color = FerinetText, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                                    }
                                }
                                Text(
                                    if (state.isRunning) "اتصال VPN برقرار است" else "برای اتصال، سرور خودت را انتخاب کن",
                                    color = FerinetMuted,
                                    fontSize = 12.sp
                                )
                                Button(
                                    onClick = { onAction(MainAction.ToggleService) },
                                    modifier = Modifier.fillMaxWidth().height(54.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (state.isRunning) Color(0xFFFF657A) else FerinetNeon,
                                        contentColor = FerinetBackground
                                    )
                                ) {
                                    Text(if (state.isRunning) "قطع اتصال" else "اتصال VPN", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                }
                                val currentStatus = state.status
                                Text(
                                    when (currentStatus) {
                                        MainStatus.Connected -> "اتصال برقرار است"
                                        MainStatus.Disconnected -> "اتصال برقرار نیست"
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
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = FerinetPanel)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("سرور انتخاب‌شده", color = FerinetMuted, fontSize = 12.sp)
                                Text(
                                    state.selectedGuid?.take(24) ?: "هنوز سروری انتخاب نشده",
                                    color = FerinetText,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text("برای مشاهده و انتخاب سرورها از مدیریت سرورها استفاده کن.", color = FerinetMuted, fontSize = 11.sp)
                                OutlinedButton(
                                    onClick = {
                                        startActivity(Intent(this@FerinetMainActivity, MainActivity::class.java))
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text("فهرست و انتخاب سرورها", color = FerinetNeon)
                                }
                                OutlinedButton(
                                    onClick = { onNavigate(MainDestination.Subscriptions) },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text("مدیریت اشتراک‌ها", color = FerinetMuted)
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = { showSubscriptionDialog = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("افزودن اشتراک خصوصی", color = FerinetNeon)
                        }
                        OutlinedButton(
                            onClick = { onAction(MainAction.UpdateSubscriptions) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("به‌روزرسانی سرورها", color = FerinetMuted)
                        }

                        Text("دسترسی سریع", color = FerinetText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            QuickAction("افزودن VLESS", Modifier.weight(1f)) {
                                onAction(MainAction.ImportManually(EConfigType.VLESS.value))
                            }
                            QuickAction("افزودن VMess", Modifier.weight(1f)) {
                                onAction(MainAction.ImportManually(EConfigType.VMESS.value))
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            QuickAction("اسکن QR", Modifier.weight(1f)) { onAction(MainAction.ImportQRcode) }
                            QuickAction("اشتراک‌ها", Modifier.weight(1f)) { onNavigate(MainDestination.Subscriptions) }
                        }
                        OutlinedButton(
                            onClick = { onNavigate(MainDestination.Settings) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("تنظیمات FERINET", color = FerinetMuted)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("FERINET • Powered by Xray", color = FerinetMuted, fontSize = 11.sp, modifier = Modifier.fillMaxWidth())

                        if (showSubscriptionDialog) {
                            AlertDialog(
                                onDismissRequest = { showSubscriptionDialog = false },
                                title = { Text("افزودن اشتراک خصوصی") },
                                text = {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            "آدرس اشتراک فقط روی همین گوشی وارد و در برنامه ذخیره می‌شود؛ آن را در مخزن عمومی قرار نمی‌دهیم.",
                                            color = FerinetMuted,
                                            fontSize = 12.sp
                                        )
                                        OutlinedTextField(
                                            value = subscriptionUrl,
                                            onValueChange = { subscriptionUrl = it },
                                            modifier = Modifier.fillMaxWidth(),
                                            label = { Text("آدرس اشتراک") },
                                            placeholder = { Text("https://…") },
                                            singleLine = true
                                        )
                                    }
                                },
                                confirmButton = {
                                    TextButton(
                                        onClick = {
                                            val url = subscriptionUrl.trim()
                                            if (url.startsWith("https://") || url.startsWith("http://")) {
                                                startActivity(
                                                    Intent(this@FerinetMainActivity, SubEditActivity::class.java)
                                                        .putExtra("ferinet_subscription_url", url)
                                                )
                                                subscriptionUrl = ""
                                                showSubscriptionDialog = false
                                            }
                                        }
                                    ) { Text("ادامه") }
                                },
                                dismissButton = {
                                    TextButton(onClick = { showSubscriptionDialog = false }) {
                                        Text("انصراف")
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickAction(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(52.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = FerinetNeon)
    ) {
        Text(label, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
    }
}
