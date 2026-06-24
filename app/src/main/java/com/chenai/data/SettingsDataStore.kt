package com.chenai.data

import android.content.Context
import android.location.Location
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "chenai_settings")

class SettingsDataStore(private val context: Context) {

    companion object {
        private val KEY_CAR_BT_NAME = stringPreferencesKey("car_bt_name")
        private val KEY_LAST_LAT = stringPreferencesKey("last_lat")
        private val KEY_LAST_LNG = stringPreferencesKey("last_lng")
        private val KEY_LAST_TIME = longPreferencesKey("last_time")
        private val KEY_NOTE = stringPreferencesKey("note")
        private val KEY_HISTORY = stringPreferencesKey("history")
        private val KEY_SERVICE_RUNNING = stringPreferencesKey("service_running")
        private const val MAX_HISTORY = 20
    }

    val carBluetoothName: Flow<String> = context.dataStore.data.map { it[KEY_CAR_BT_NAME] ?: "" }

    private val parkHistoryInternal: Flow<List<ParkRecord>> = context.dataStore.data.map { prefs ->
        val json = prefs[KEY_HISTORY]
        if (json != null) {
            parseHistory(json)
        } else {
            migrateFromLegacy(prefs)
        }
    }

    val lastParkRecord: Flow<ParkRecord?> = parkHistoryInternal.map { it.firstOrNull() }

    val parkHistory: Flow<List<ParkRecord>> = parkHistoryInternal

    val isServiceRunning: Flow<Boolean> = context.dataStore.data.map { it[KEY_SERVICE_RUNNING] == "true" }

    suspend fun setCarBluetoothName(name: String) {
        context.dataStore.edit { it[KEY_CAR_BT_NAME] = name }
    }

    suspend fun addParkRecord(record: ParkRecord) {
        context.dataStore.edit { prefs ->
            val existing = parseHistory(prefs[KEY_HISTORY] ?: "[]").toMutableList()
            val results = FloatArray(1)
            var note = record.note
            for (r in existing) {
                Location.distanceBetween(r.latitude, r.longitude, record.latitude, record.longitude, results)
                if (results[0] <= 10f) {
                    note = r.note
                    break
                }
            }
            val newRecord = record.copy(note = note)
            existing.add(0, newRecord)
            while (existing.size > MAX_HISTORY) existing.removeAt(existing.size - 1)
            prefs[KEY_HISTORY] = recordsToJson(existing)
            prefs[KEY_LAST_LAT] = newRecord.latitude.toString()
            prefs[KEY_LAST_LNG] = newRecord.longitude.toString()
            prefs[KEY_LAST_TIME] = newRecord.timestamp
            prefs[KEY_NOTE] = newRecord.note
        }
    }

    suspend fun saveParkNote(note: String) {
        context.dataStore.edit { prefs ->
            val existing = parseHistory(prefs[KEY_HISTORY] ?: "[]").toMutableList()
            if (existing.isNotEmpty()) {
                existing[0] = existing[0].copy(note = note)
                prefs[KEY_HISTORY] = recordsToJson(existing)
                prefs[KEY_NOTE] = note
            } else {
                val lat = prefs[KEY_LAST_LAT]?.toDoubleOrNull()
                val lng = prefs[KEY_LAST_LNG]?.toDoubleOrNull()
                val time = prefs[KEY_LAST_TIME]
                if (lat != null && lng != null && time != null) {
                    val record = ParkRecord(lat, lng, time, note)
                    prefs[KEY_HISTORY] = recordsToJson(listOf(record))
                    prefs[KEY_NOTE] = note
                }
            }
        }
    }

    suspend fun setServiceRunning(running: Boolean) {
        context.dataStore.edit { it[KEY_SERVICE_RUNNING] = if (running) "true" else "false" }
    }

    private fun migrateFromLegacy(prefs: Preferences): List<ParkRecord> {
        val lat = prefs[KEY_LAST_LAT] ?: return emptyList()
        val lng = prefs[KEY_LAST_LNG] ?: return emptyList()
        val time = prefs[KEY_LAST_TIME] ?: return emptyList()
        val latD = lat.toDoubleOrNull() ?: return emptyList()
        val lngD = lng.toDoubleOrNull() ?: return emptyList()
        val note = prefs[KEY_NOTE] ?: ""
        return listOf(ParkRecord(latD, lngD, time, note))
    }

    private fun recordsToJson(records: List<ParkRecord>): String {
        val arr = JSONArray()
        for (r in records) {
            arr.put(JSONObject().apply {
                put("lat", r.latitude)
                put("lng", r.longitude)
                put("time", r.timestamp)
                put("note", r.note)
            })
        }
        return arr.toString()
    }

    private fun parseHistory(json: String): List<ParkRecord> {
        if (json.isBlank()) return emptyList()
        val arr = JSONArray(json)
        val list = mutableListOf<ParkRecord>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            list.add(ParkRecord(
                obj.getDouble("lat"),
                obj.getDouble("lng"),
                obj.getLong("time"),
                obj.optString("note", "")
            ))
        }
        return list
    }
}
