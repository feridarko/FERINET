package com.v2ray.ang.ui.mobile.main

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.net.VpnService
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.system.OsConstants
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
import com.hiddify.core.InterfaceUpdateListenerRef
import com.hiddify.core.InterfaceTypeCellular
import com.hiddify.core.InterfaceTypeEthernet
import com.hiddify.core.InterfaceTypeOther
import com.hiddify.core.InterfaceTypeWIFI
import com.hiddify.core.NetworkInterface as CoreNetworkInterface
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
import java.net.Inet6Address
import java.net.NetworkInterface as JavaNetworkInterface
import java.security.KeyStore
import java.util.Collections

/**
 * FERINET's native Android host for the Hiddify sing-ffi engine.
 * A profile passed to this service must already be a sing-box JSON configuration.
 */
class FerinetHiddifyVpnService : VpnService() {
    private var tun: ParcelFileDescriptor? = null
    @Volatile private var started = false
    @Volatile private var defaultListener: InterfaceUpdateListenerRef? = null
    @Volatile private var networkCallback: ConnectivityManager.NetworkCallback? = null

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
        try {
            enterForeground()
        } catch (e: Exception) {
            Log.e(TAG, "Cannot enter VPN foreground mode", e)
            stopSelf(startId)
            return START_NOT_STICKY
        }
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
                stopCore()
                android.os.Handler(mainLooper).post {
                    android.widget.Toast.makeText(this, "راه‌اندازی Hiddify ناموفق بود: ${e.message ?: e.javaClass.simpleName}", android.widget.Toast.LENGTH_LONG).show()
                }
                stopForeground(STOP_FOREGROUND_REMOVE)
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
                "startDefaultInterfaceMonitor" -> { startNetworkMonitor(a[0] as InterfaceUpdateListenerRef); null }
                "closeDefaultInterfaceMonitor" -> { closeNetworkMonitor(a[0] as InterfaceUpdateListenerRef); null }
                "getInterfaces" -> readInterfaces()
                "systemCertificates" -> readSystemCertificates()
                "startNeighborMonitor", "closeNeighborMonitor", "registerMyInterface",
                "clearDNSCache", "sendNotification", "cancelNotification" -> null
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

    private fun startNetworkMonitor(listener: InterfaceUpdateListenerRef) {
        val manager = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        defaultListener?.let { runCatching { it.close() } }
        defaultListener = listener
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                updateDefaultInterface(listener, network)
            }
            override fun onLost(network: Network) {
                val active = manager.activeNetwork
                if (active != null) updateDefaultInterface(listener, active)
                else listener.updateDefaultInterface("", -1, false, false)
            }
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                    updateDefaultInterface(listener, network)
                }
            }
        }
        networkCallback = callback
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                manager.registerDefaultNetworkCallback(callback)
            } else {
                manager.registerNetworkCallback(
                    NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(),
                    callback
                )
            }
        }.onFailure { Log.w(TAG, "Cannot register default network monitor", it) }
        val active = manager.activeNetwork
            ?: manager.allNetworks.firstOrNull { network ->
                val caps = manager.getNetworkCapabilities(network)
                caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN).not()
            }
        if (active != null) updateDefaultInterface(listener, active)
    }

    private fun closeNetworkMonitor(listener: InterfaceUpdateListenerRef) {
        val manager = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        networkCallback?.let { callback ->
            runCatching { manager.unregisterNetworkCallback(callback) }
        }
        networkCallback = null
        if (defaultListener === listener) defaultListener = null
        runCatching { listener.close() }
    }

    private fun updateDefaultInterface(listener: InterfaceUpdateListenerRef, network: Network) {
        val manager = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = manager.getNetworkCapabilities(network)
        if (caps == null || caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
            listener.updateDefaultInterface("", -1, false, false)
            return
        }
        val name = manager.getLinkProperties(network)?.interfaceName.orEmpty()
        val index = runCatching { JavaNetworkInterface.getByName(name)?.index ?: -1 }.getOrDefault(-1)
        listener.updateDefaultInterface(
            name,
            index,
            !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
            false
        )
    }

    private fun readInterfaces(): List<CoreNetworkInterface> {
        val manager = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        val javaInterfaces = runCatching {
            Collections.list(JavaNetworkInterface.getNetworkInterfaces())
        }.getOrDefault(emptyList())
        return manager.allNetworks.mapNotNull { network ->
            val links = manager.getLinkProperties(network) ?: return@mapNotNull null
            val caps = manager.getNetworkCapabilities(network) ?: return@mapNotNull null
            val name = links.interfaceName ?: return@mapNotNull null
            val networkInterface = javaInterfaces.firstOrNull { it.name == name } ?: return@mapNotNull null
            val type = when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> InterfaceTypeOther
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> InterfaceTypeWIFI
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> InterfaceTypeCellular
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> InterfaceTypeEthernet
                else -> InterfaceTypeOther
            }
            var flags = 0
            if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                flags = OsConstants.IFF_UP or OsConstants.IFF_RUNNING
            }
            if (networkInterface.isLoopback) flags = flags or OsConstants.IFF_LOOPBACK
            if (networkInterface.isPointToPoint) flags = flags or OsConstants.IFF_POINTOPOINT
            if (networkInterface.supportsMulticast()) flags = flags or OsConstants.IFF_MULTICAST
            val addresses = networkInterface.interfaceAddresses.mapNotNull { item ->
                item.address?.let { address ->
                    val host = if (address is Inet6Address) address.hostAddress else address.hostAddress
                    "$host/${item.networkPrefixLength}"
                }
            }
            val gateways = links.routes.mapNotNull { it.gateway?.hostAddress }.distinct()
            CoreNetworkInterface(
                networkInterface.index,
                runCatching { networkInterface.mtu }.getOrDefault(0),
                name,
                addresses,
                flags,
                type,
                links.dnsServers.mapNotNull { it.hostAddress },
                emptyList(),
                gateways,
                !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
            )
        }
    }

    private fun readSystemCertificates(): List<String> {
        val certificates = mutableListOf<String>()
        return try {
            val store = KeyStore.getInstance("AndroidCAStore")
            store.load(null, null)
            val aliases = store.aliases()
            while (aliases.hasMoreElements()) {
                val cert = store.getCertificate(aliases.nextElement()) ?: continue
                val encoded = android.util.Base64.encodeToString(cert.encoded, android.util.Base64.NO_WRAP)
                certificates.add("-----BEGIN CERTIFICATE-----\\n$encoded\\n-----END CERTIFICATE-----")
            }
            certificates
        } catch (e: Exception) {
            Log.w(TAG, "Cannot read Android system certificates", e)
            certificates
        }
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
