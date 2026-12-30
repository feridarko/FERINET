package com.v2ray.ang.ui.mobile.main

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import com.squareup.wire.GrpcClient
import com.hiddify.core.api.v2.profile.AddProfileRequest
import com.hiddify.core.api.v2.profile.ProfileServiceClient
import com.hiddify.core.api.v2.hcore.ChangeHiddifySettingsRequest
import com.hiddify.core.api.v2.hcore.GrpcCoreClient
import org.json.JSONObject
import okhttp3.OkHttpClient
import okhttp3.Protocol
import com.hiddify.core.ConnectionOwner
import com.hiddify.core.PlatformInterface
import com.hiddify.core.SetupOptions
import com.hiddify.core.TunOptions
import com.hiddify.core.WIFIState
import com.hiddify.core.setupWithPlatform
import com.hiddify.core.start as coreStart
import com.hiddify.core.stop as coreStop
import com.hiddify.core.close as coreClose
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.io.File

/**
 * FERINET's native Android host for the Hiddify sing-ffi engine.
 * A profile passed to this service must already be a sing-box JSON configuration.
 */
class FerinetHiddifyVpnService : VpnService() {
    private var tun: ParcelFileDescriptor? = null
    @Volatile private var started = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopCore()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf(startId)
            return START_NOT_STICKY
        }
        val profileUrl = intent?.getStringExtra(EXTRA_PROFILE_URL)
        if (profileUrl.isNullOrBlank() || !profileUrl.startsWith("https://")) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        enterForeground()
        Thread {
            try {
                val root = File(filesDir, "hiddify").apply { mkdirs() }
                val work = File(root, "work").apply { mkdirs() }
                val temp = File(cacheDir, "hiddify").apply { mkdirs() }
                val platform = platformProxy()
                setupWithPlatform(
                    SetupOptions(
                        basePath = root.absolutePath,
                        workingDir = work.absolutePath,
                        tempDir = temp.absolutePath,
                        listen = "127.0.0.1:17079",
                        secret = "",
                        debug = false,
                        mode = 4,
                        fixAndroidStack = false,
                        memoryLimit = Runtime.getRuntime().maxMemory(),
                        lowMemory = false,
                        appVersion = "1",
                        appMarketingVersion = "1"
                    ),
                    platform
                )
                val http = OkHttpClient.Builder()
                    .protocols(listOf(Protocol.H2_PRIOR_KNOWLEDGE))
                    .build()
                val grpc = GrpcClient.Builder()
                    .client(http)
                    .baseUrl("http://127.0.0.1:17079")
                    .build()
                val profiles = grpc.create(ProfileServiceClient::class)
                val response = profiles.AddProfile().executeBlocking(
                    AddProfileRequest(profileUrl, "", "FERINET Free", true)
                )
                if (response.profile == null) {
                    error(response.message.ifBlank { "Hiddify could not import this free profile" })
                }
                GrpcCoreClient(grpc).ChangeHiddifySettings().executeBlocking(
                    ChangeHiddifySettingsRequest(
                        hiddify_settings_json = JSONObject().put("enable-tun", true).toString()
                    )
                )
                coreStart("", "")
                started = true
            } catch (e: Exception) {
                Log.e(TAG, "Hiddify core start failed", e)
                stopSelf()
            }
        }.start()
        return START_STICKY
    }

    private fun platformProxy(): PlatformInterface {
        val handler = InvocationHandler { proxy, method, args ->
            val a = args ?: emptyArray()
            when (method.name) {
                "usePlatformAutoDetectInterfaceControl" -> true
                "autoDetectInterfaceControl" -> { protect((a[0] as Number).toInt()); null }
                "openTun" -> openTun(a[0] as TunOptions)
                "findConnectionOwner" -> ConnectionOwner(-1, "", "", emptyList(), emptyList())
                "startDefaultInterfaceMonitor", "closeDefaultInterfaceMonitor",
                "startNeighborMonitor", "closeNeighborMonitor", "registerMyInterface",
                "clearDNSCache", "sendNotification", "cancelNotification" -> null
                "getInterfaces", "systemCertificates" -> emptyList<Any>()
                "underNetworkExtension", "underAppStore", "includeAllNetworks",
                "usePlatformShell", "usePlatformBridge", "usePlatformAutoRedirect" -> false
                "readWIFIState" -> WIFIState("", "")
                "localDNSTransport" -> null
                "tailscaleHostname" -> "FERINET"
                "checkPlatformShell", "lookupSFTPServer", "readSystemSSHHostKey" ->
                    throw UnsupportedOperationException("Not supported on Android")
                "openShellSession", "lookupUser", "createBridge", "createAutoRedirect" -> null
                "toString" -> "FERINET Hiddify Platform"
                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === a.firstOrNull()
                else -> null
            }
        }
        return Proxy.newProxyInstance(
            PlatformInterface::class.java.classLoader,
            arrayOf(PlatformInterface::class.java),
            handler
        ) as PlatformInterface
    }

    private fun openTun(options: TunOptions): Int {
        val builder = Builder().setSession("FERINET Hiddify").setMtu(options.mtu)
        options.inet4Address.forEach { builder.addAddress(it.address, it.prefix) }
        options.inet6Address.forEach { builder.addAddress(it.address, it.prefix) }
        if (options.dnsMode != com.hiddify.core.DNSModeDisabled) {
            options.dnsServerAddress.forEach { builder.addDnsServer(it) }
        }
        if (options.autoRoute) {
            if (options.inet4RouteRange.isNotEmpty()) {
                options.inet4RouteRange.forEach { builder.addRoute(it.address, it.prefix) }
            } else {
                builder.addRoute("0.0.0.0", 0)
            }
            if (options.inet6RouteRange.isNotEmpty()) {
                options.inet6RouteRange.forEach { builder.addRoute(it.address, it.prefix) }
            } else {
                builder.addRoute("::", 0)
            }
        }
        options.includePackage.forEach { runCatching { builder.addAllowedApplication(it) } }
        if (options.includePackage.isEmpty()) {
            options.excludePackage.forEach { runCatching { builder.addDisallowedApplication(it) } }
            runCatching { builder.addDisallowedApplication(packageName) }
        }
        val descriptor = builder.establish() ?: error("Android VPN permission is missing or revoked")
        tun?.close()
        tun = descriptor
        return descriptor.fd
    }

    private fun enterForeground() {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "FERINET VPN", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }.setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle("FERINET")
            .setContentText("در حال راه‌اندازی موتور هیدیفای")
            .setOngoing(true)
            .build()
        startForeground(NOTIFICATION_ID, notification)
    }

    override fun onRevoke() {
        stopCore()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopCore()
        super.onDestroy()
    }

    private fun stopCore() {
        if (started) runCatching { coreStop() }
        runCatching { coreClose(4) }
        started = false
        runCatching { tun?.close() }
        tun = null
    }

    companion object {
        const val EXTRA_PROFILE_URL = "ferinet.hiddify.profile_url"
        const val ACTION_STOP = "ferinet.hiddify.STOP"
        private const val TAG = "FerinetHiddify"
        private const val CHANNEL = "ferinet_hiddify_vpn"
        private const val NOTIFICATION_ID = 7431

        fun startIntent(service: android.content.Context, profileUrl: String): Intent =
            Intent(service, FerinetHiddifyVpnService::class.java).putExtra(EXTRA_PROFILE_URL, profileUrl)

        fun stopIntent(service: android.content.Context): Intent =
            Intent(service, FerinetHiddifyVpnService::class.java).setAction(ACTION_STOP)
    }
}
