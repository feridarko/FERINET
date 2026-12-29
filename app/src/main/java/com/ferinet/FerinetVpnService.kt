package com.ferinet

import android.net.VpnService
import android.content.Intent
import android.util.Log

/**
 * VPN service registration scaffold.
 * Intentionally does not establish a TUN interface until the Xray core and
 * packet-forwarding/tun2socks bridge are integrated.
 */
class FerinetVpnService : VpnService() {
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.i("FERINET", "VPN service scaffold started; no tunnel core is attached.")
        stopSelf(startId)
        return START_NOT_STICKY
    }

    override fun onRevoke() {
        Log.i("FERINET", "VPN permission revoked.")
        stopSelf()
        super.onRevoke()
    }
}
