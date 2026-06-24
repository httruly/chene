package com.chenai

import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.chenai.data.ParkRecord
import com.chenai.data.SettingsDataStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val dataStore = SettingsDataStore(application)
    private val bluetoothAdapter = (application.getSystemService(Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager)?.adapter
    private val appContext = application

    val carBluetoothName: StateFlow<String> = dataStore.carBluetoothName
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    val isServiceRunning: StateFlow<Boolean> = dataStore.isServiceRunning
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _btConnected = MutableStateFlow(false)
    val btConnected: StateFlow<Boolean> = _btConnected.asStateFlow()

    private val _currentlyConnectedDevices = MutableStateFlow<List<String>>(emptyList())
    val currentlyConnectedDevices: StateFlow<List<String>> = _currentlyConnectedDevices.asStateFlow()

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _parkHistory = MutableStateFlow<List<ParkRecord>>(emptyList())
    val parkHistory: StateFlow<List<ParkRecord>> = _parkHistory.asStateFlow()

    val lastParkRecord: StateFlow<ParkRecord?> = _parkHistory
        .map { it.firstOrNull() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        viewModelScope.launch {
            dataStore.parkHistory.collect { _parkHistory.value = it }
        }
    }

    private val connectedNames = mutableSetOf<String>()

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val device = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
            val name = device?.name ?: return
            when (intent.action) {
                BluetoothDevice.ACTION_ACL_CONNECTED -> connectedNames.add(name)
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> connectedNames.remove(name)
            }
            updateState()
        }
    }

    init {
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        application.registerReceiver(receiver, filter)
        scanAllProfiles()
    }

    override fun onCleared() {
        super.onCleared()
        try { getApplication<Application>().unregisterReceiver(receiver) } catch (_: Exception) { }
    }

    private fun scanAllProfiles() {
        viewModelScope.launch {
            val profiles = listOf(BluetoothProfile.HEADSET, BluetoothProfile.A2DP)
            for (p in profiles) {
                val devices = getProfileConnectedDevices(p)
                for (d in devices) {
                    d.name?.let { connectedNames.add(it) }
                }
            }
            updateState()
        }
    }

    private suspend fun getProfileConnectedDevices(profileId: Int): List<BluetoothDevice> {
        var done = false
        return suspendCoroutine { cont ->
            if (bluetoothAdapter == null) { cont.resume(emptyList()); return@suspendCoroutine }
            try {
                bluetoothAdapter.getProfileProxy(appContext, object : BluetoothProfile.ServiceListener {
                    override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                        if (done) return
                        done = true
                        val devices = proxy.connectedDevices
                        bluetoothAdapter.closeProfileProxy(profile, proxy)
                        cont.resume(devices)
                    }
                    override fun onServiceDisconnected(profile: Int) {
                        if (done) return
                        done = true
                        cont.resume(emptyList())
                    }
                }, profileId)
            } catch (_: Exception) {
                if (!done) { done = true; cont.resume(emptyList()) }
            }
        }
    }

    private fun updateState() {
        viewModelScope.launch {
            val targetName = dataStore.carBluetoothName.first()
            _currentlyConnectedDevices.value = connectedNames.toList()
            _btConnected.value = targetName.isNotBlank() && connectedNames.contains(targetName)
        }
    }

    fun setCarBluetoothName(name: String) {
        viewModelScope.launch {
            dataStore.setCarBluetoothName(name)
            updateState()
        }
    }

    private suspend fun requestLocationForProvider(provider: String): Location? {
        val lm = appContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return suspendCancellableCoroutine { cont ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val cs = CancellationSignal()
                cont.invokeOnCancellation { cs.cancel() }
                lm.getCurrentLocation(provider, cs,
                    ContextCompat.getMainExecutor(appContext)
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

    fun recordCurrentLocation() {
        viewModelScope.launch {
            _isRecording.value = true
            val location = withTimeoutOrNull(4_000L) { requestLocationForProvider(LocationManager.NETWORK_PROVIDER) }
                ?: withTimeoutOrNull(6_000L) { requestLocationForProvider(LocationManager.GPS_PROVIDER) }
            if (location != null) {
                dataStore.addParkRecord(
                    ParkRecord(location.latitude, location.longitude, System.currentTimeMillis(), "")
                )
            }
            _isRecording.value = false
        }
    }

    fun saveParkNote(note: String) {
        viewModelScope.launch {
            dataStore.saveParkNote(note)
            val updated = _parkHistory.value.toMutableList()
            if (updated.isNotEmpty()) {
                updated[0] = updated[0].copy(note = note)
                _parkHistory.value = updated
            }
        }
    }
}
