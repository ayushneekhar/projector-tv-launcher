package com.neekhar.projectortvlauncher.data.system

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Immutable
data class SystemStatus(
    val timeText: String = "",
    val dateText: String = "",
    val isNetworkConnected: Boolean = false,
    val isEthernet: Boolean = false,
    val networkLabel: String = "Offline",
    val isBluetoothAudioConnected: Boolean = false,
    val bluetoothDeviceName: String? = null,
)

/**
 * Lightweight reactive monitor for live tabular clock, Wi-Fi/Ethernet connectivity,
 * and connected Bluetooth audio output devices (using permission-free AudioManager queries).
 */
class SystemStatusMonitor(
    context: Context,
    scope: CoroutineScope,
) {
    private val appContext = context.applicationContext
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val audioManager =
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val timeFormat = SimpleDateFormat("HH:mm", Locale.US)
    private val dateFormat = SimpleDateFormat("EEE, MMM d", Locale.ENGLISH)

    private val _status = MutableStateFlow(snapshotNow())
    val status: StateFlow<SystemStatus> = _status.asStateFlow()

    init {
        registerNetworkCallback()
        scope.launch {
            while (isActive) {
                refreshNow()
                // Tick every 5 seconds to keep clock exact and Bluetooth audio status fresh
                delay(5_000L)
            }
        }
    }

    fun refreshNow() {
        val next = snapshotNow()
        if (next != _status.value) {
            _status.value = next
        }
    }

    private fun registerNetworkCallback() {
        val cm = connectivityManager ?: return
        runCatching {
            cm.registerDefaultNetworkCallback(
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        _status.update { snapshotNow() }
                    }

                    override fun onLost(network: Network) {
                        _status.update { snapshotNow() }
                    }

                    override fun onCapabilitiesChanged(
                        network: Network,
                        networkCapabilities: NetworkCapabilities,
                    ) {
                        _status.update { snapshotNow() }
                    }
                },
            )
        }
    }

    private fun snapshotNow(): SystemStatus {
        val now = Date()
        val timeText = timeFormat.format(now)
        val dateText = dateFormat.format(now)

        val caps = runCatching {
            connectivityManager?.getNetworkCapabilities(connectivityManager.activeNetwork)
        }.getOrNull()

        val hasWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val hasEthernet = caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        val hasInternet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val connected = hasInternet && (hasWifi || hasEthernet || caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR))

        val netLabel = when {
            hasEthernet && connected -> "Ethernet"
            hasWifi && connected -> "Wi-Fi Connected"
            connected -> "Connected"
            else -> "Offline"
        }

        val btDevice = findConnectedBluetoothAudioDevice()

        return SystemStatus(
            timeText = timeText,
            dateText = dateText,
            isNetworkConnected = connected,
            isEthernet = hasEthernet,
            networkLabel = netLabel,
            isBluetoothAudioConnected = btDevice != null,
            bluetoothDeviceName = btDevice,
        )
    }

    private fun findConnectedBluetoothAudioDevice(): String? {
        val am = audioManager ?: return null
        val devices = runCatching {
            am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        }.getOrNull() ?: return null

        for (device in devices) {
            val isBt = device.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                device.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    (device.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                        device.type == AudioDeviceInfo.TYPE_BLE_SPEAKER))
            if (isBt) {
                return device.productName?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                    ?: "Bluetooth Audio"
            }
        }
        return null
    }
}
