package com.neekhar.projectortvlauncher.data.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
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
 * Event-driven reactive monitor for live tabular clock, Wi-Fi/Ethernet connectivity,
 * and connected Bluetooth audio output devices (zero periodic polling loops and zero
 * main-thread Binder IPC).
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

    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val dateFormatter = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH)

    private val _status = MutableStateFlow(SystemStatus())
    val status: StateFlow<SystemStatus> = _status.asStateFlow()

    private val refreshTriggers = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    init {
        scope.launch(Dispatchers.IO) {
            updateSnapshot()
            refreshTriggers.collect {
                updateSnapshot()
            }
        }
        registerTimeTickReceiver()
        registerAudioDeviceCallback()
        registerNetworkCallback()
    }

    fun refreshNow() {
        refreshTriggers.tryEmit(Unit)
    }

    private fun updateSnapshot() {
        val next = snapshotNow()
        if (next != _status.value) {
            _status.value = next
        }
    }

    private fun registerTimeTickReceiver() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                refreshNow()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
    }

    private fun registerAudioDeviceCallback() {
        val am = audioManager ?: return
        runCatching {
            am.registerAudioDeviceCallback(
                object : AudioDeviceCallback() {
                    override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                        refreshNow()
                    }

                    override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                        refreshNow()
                    }
                },
                null,
            )
        }
    }

    private fun registerNetworkCallback() {
        val cm = connectivityManager ?: return
        runCatching {
            cm.registerDefaultNetworkCallback(
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        refreshNow()
                    }

                    override fun onLost(network: Network) {
                        refreshNow()
                    }

                    override fun onCapabilitiesChanged(
                        network: Network,
                        networkCapabilities: NetworkCapabilities,
                    ) {
                        refreshNow()
                    }
                },
            )
        }
    }

    private fun snapshotNow(): SystemStatus {
        val now = LocalDateTime.now()
        val timeText = timeFormatter.format(now)
        val dateText = dateFormatter.format(now)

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
