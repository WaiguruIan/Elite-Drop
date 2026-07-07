package com.example.filedrop.server

import android.annotation.SuppressLint
import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

class HotspotManager(private val context: Context) {

    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private var hotspotReservation: WifiManager.LocalOnlyHotspotReservation? = null

    data class HotspotCredentials(val ssid: String, val password: String)

    @SuppressLint("MissingPermission")
    suspend fun startHotspot(): HotspotCredentials? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            Log.e("HotspotManager", "Hotspot not supported on this Android version")
            return null
        }

        val deferred = CompletableDeferred<HotspotCredentials?>()

        try {
            wifiManager.startLocalOnlyHotspot(object : WifiManager.LocalOnlyHotspotCallback() {
                override fun onStarted(reservation: WifiManager.LocalOnlyHotspotReservation?) {
                    super.onStarted(reservation)
                    hotspotReservation = reservation
                    val config = reservation?.wifiConfiguration
                    if (config != null) {
                        val credentials = HotspotCredentials(config.SSID, config.preSharedKey)
                        Log.d("HotspotManager", "Hotspot started: ${config.SSID}")
                        deferred.complete(credentials)
                    } else {
                        Log.e("HotspotManager", "Hotspot started but config is null")
                        deferred.complete(null)
                    }
                }

                override fun onStopped() {
                    super.onStopped()
                    hotspotReservation = null
                    Log.d("HotspotManager", "Hotspot stopped")
                }

                override fun onFailed(reason: Int) {
                    super.onFailed(reason)
                    Log.e("HotspotManager", "Hotspot failed with reason: $reason")
                    deferred.complete(null)
                }
            }, Handler(Looper.getMainLooper()))

            return withTimeoutOrNull(10000) { deferred.await() }
        } catch (e: Exception) {
            Log.e("HotspotManager", "Error starting hotspot", e)
            return null
        }
    }

    fun stopHotspot() {
        hotspotReservation?.close()
        hotspotReservation = null
        Log.d("HotspotManager", "HotspotReservation closed")
    }
}
