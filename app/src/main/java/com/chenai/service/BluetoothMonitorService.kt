package com.chenai.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.chenai.MainActivity
import com.chenai.R
import com.chenai.data.ParkRecord
import com.chenai.data.SettingsDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

class BluetoothMonitorService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var dataStore: SettingsDataStore

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val device = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE) ?: return
            scope.launch {
                val targetName = dataStore.carBluetoothName.first()
                if (targetName.isBlank()) return@launch

                val deviceName = device.name ?: return@launch
                if (deviceName != targetName) return@launch

                when (intent.action) {
                    BluetoothDevice.ACTION_ACL_CONNECTED -> onCarConnected()
                    BluetoothDevice.ACTION_ACL_DISCONNECTED -> onCarDisconnected()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        dataStore = SettingsDataStore(applicationContext)
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        registerReceiver(receiver, filter)
        startForeground(NOTIFICATION_ID, createNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        scope.launch { dataStore.setServiceRunning(true) }
        return START_STICKY
    }

    override fun onDestroy() {
        unregisterReceiver(receiver)
        scope.launch { dataStore.setServiceRunning(false) }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun onCarConnected() {
        updateNotification(getString(R.string.connected))
    }

    private fun onCarDisconnected() {
        updateNotification(getString(R.string.disconnected))
        scope.launch {
            val location = withTimeoutOrNull(4_000L) { requestLocationForProvider(LocationManager.NETWORK_PROVIDER) }
                ?: withTimeoutOrNull(6_000L) { requestLocationForProvider(LocationManager.GPS_PROVIDER) }
                ?: bestCachedLocation()
            if (location != null) {
                dataStore.addParkRecord(ParkRecord(location.latitude, location.longitude, System.currentTimeMillis(), ""))
            }
        }
    }

    private suspend fun requestLocationForProvider(provider: String): Location? {
        val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return suspendCancellableCoroutine { cont ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val cs = CancellationSignal()
                cont.invokeOnCancellation { cs.cancel() }
                lm.getCurrentLocation(provider, cs,
                    ContextCompat.getMainExecutor(this)
                ) { loc -> if (cont.isActive) cont.resume(loc) }
            } else {
                try {
                    lm.requestSingleUpdate(provider, object : LocationListener {
                        override fun onLocationChanged(loc: Location) {
                            lm.removeUpdates(this)
                            if (cont.isActive) cont.resume(loc)
                        }
                    }, null)
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    private fun bestCachedLocation(): Location? {
        val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        var best: Location? = null
        var bestAcc = Float.MAX_VALUE
        for (provider in providers) {
            try {
                val loc = lm.getLastKnownLocation(provider) ?: continue
                val acc = if (loc.hasAccuracy()) loc.accuracy else Float.MAX_VALUE
                if (acc < bestAcc) { best = loc; bestAcc = acc }
            } catch (_: SecurityException) { }
        }
        return best
    }

    private suspend fun fallbackLocation() {
        val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        var best: Location? = null
        var bestAcc = Float.MAX_VALUE
        for (provider in providers) {
            try {
                val loc = lm.getLastKnownLocation(provider) ?: continue
                val acc = if (loc.hasAccuracy()) loc.accuracy else Float.MAX_VALUE
                if (acc < bestAcc) { best = loc; bestAcc = acc }
            } catch (_: SecurityException) { }
        }
        if (best != null) {
            dataStore.addParkRecord(ParkRecord(best.latitude, best.longitude, System.currentTimeMillis(), ""))
        }
    }

    private fun updateNotification(text: String) {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setOngoing(true)
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .build()
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, notification)
    }

    private fun createNotification(): Notification {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(CHANNEL_ID, getString(R.string.app_name),
            NotificationManager.IMPORTANCE_LOW).apply {
            description = getString(R.string.service_running)
        }
        nm.createNotificationChannel(channel)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.service_running))
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setOngoing(true)
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "chenai_bluetooth"
        private const val NOTIFICATION_ID = 1001

        fun start(context: Context) {
            val intent = Intent(context, BluetoothMonitorService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, BluetoothMonitorService::class.java))
        }
    }
}
