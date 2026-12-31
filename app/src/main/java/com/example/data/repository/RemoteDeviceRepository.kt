package com.example.data.repository

import android.content.Context
import com.example.data.model.RemoteConnectionType
import com.example.data.model.RemoteDeviceRecord
import com.example.data.model.RemoteOperationScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Persists trusted/paired remote device records safely (metadata + public key fingerprint only).
 * Never stores pairing codes, session keys, or plaintext credentials.
 * Prevents duplicate entries by fingerprint or connection endpoint.
 */
class RemoteDeviceRepository(
    private val storageFile: File? = null
) {
    constructor(context: Context) : this(File(context.filesDir, "remote_trusted_devices.json"))

    private val mutex = Mutex()
    private val memoryCache = linkedMapOf<String, RemoteDeviceRecord>()
    private var loaded = false

    suspend fun loadAll(): List<RemoteDeviceRecord> = mutex.withLock {
        ensureLoadedLocked()
        memoryCache.values.sortedByDescending { it.lastConnectedMs.coerceAtLeast(it.pairedAtMs) }
    }

    suspend fun findById(deviceId: String): RemoteDeviceRecord? = mutex.withLock {
        ensureLoadedLocked()
        memoryCache[deviceId]
    }

    suspend fun findByFingerprint(fingerprintSha256: String): RemoteDeviceRecord? = mutex.withLock {
        ensureLoadedLocked()
        memoryCache.values.firstOrNull {
            it.fingerprintSha256.equals(fingerprintSha256, ignoreCase = true)
        }
    }

    suspend fun upsert(record: RemoteDeviceRecord): RemoteDeviceRecord = mutex.withLock {
        ensureLoadedLocked()
        // Prevent duplicates by fingerprint or (type, host, port)
        val existingKey = memoryCache.entries.firstOrNull { (_, v) ->
            v.deviceId == record.deviceId ||
                (record.fingerprintSha256.isNotBlank() && v.fingerprintSha256.equals(record.fingerprintSha256, ignoreCase = true)) ||
                (record.endpointHost.isNotBlank() && record.endpointPort > 0 &&
                    v.connectionType == record.connectionType &&
                    v.endpointHost.equals(record.endpointHost, ignoreCase = true) &&
                    v.endpointPort == record.endpointPort)
        }?.key

        val finalRecord = if (existingKey != null && existingKey != record.deviceId) {
            memoryCache.remove(existingKey)
            record
        } else {
            record
        }
        memoryCache[finalRecord.deviceId] = finalRecord
        persistLocked()
        finalRecord
    }

    suspend fun revoke(deviceId: String): RemoteDeviceRecord? = mutex.withLock {
        ensureLoadedLocked()
        val current = memoryCache[deviceId] ?: return@withLock null
        val updated = current.copy(revoked = true, allowedScopes = emptySet())
        memoryCache[deviceId] = updated
        persistLocked()
        updated
    }

    suspend fun remove(deviceId: String): Boolean = mutex.withLock {
        ensureLoadedLocked()
        val removed = memoryCache.remove(deviceId) != null
        if (removed) persistLocked()
        removed
    }

    private suspend fun ensureLoadedLocked() {
        if (loaded) return
        loaded = true
        val file = storageFile ?: return
        withContext(Dispatchers.IO) {
            runCatching {
                if (!file.exists()) return@runCatching
                decodeRecords(file.readText(Charsets.UTF_8)).forEach { r ->
                    memoryCache[r.deviceId] = r
                }
            }
        }
    }

    private suspend fun persistLocked() {
        val file = storageFile ?: return
        val encoded = encodeRecords(memoryCache.values.toList())
        withContext(Dispatchers.IO) {
            runCatching {
                file.parentFile?.mkdirs()
                val tmp = File(file.parentFile, "${file.name}.tmp")
                tmp.writeText(encoded, Charsets.UTF_8)
                if (!tmp.renameTo(file)) {
                    file.writeText(encoded, Charsets.UTF_8)
                    tmp.delete()
                }
            }
        }
    }

    companion object {
        fun encodeRecords(records: List<RemoteDeviceRecord>): String {
            val arr = JSONArray()
            records.forEach { r ->
                arr.put(JSONObject().apply {
                    put("deviceId", r.deviceId)
                    put("displayName", r.displayName)
                    put("manufacturer", r.manufacturer)
                    put("model", r.model)
                    put("androidVersion", r.androidVersion)
                    put("apiLevel", r.apiLevel)
                    put("fingerprintSha256", r.fingerprintSha256)
                    put("endpointHost", r.endpointHost)
                    put("endpointPort", r.endpointPort)
                    put("connectionType", r.connectionType.name)
                    put("allowedScopes", JSONArray(r.allowedScopes.map { it.wireName }))
                    put("pairedAtMs", r.pairedAtMs)
                    put("lastConnectedMs", r.lastConnectedMs)
                    put("revoked", r.revoked)
                })
            }
            return JSONObject().apply {
                put("version", 1)
                put("devices", arr)
            }.toString()
        }

        fun decodeRecords(raw: String): List<RemoteDeviceRecord> = runCatching {
            val root = JSONObject(raw)
            val arr = root.optJSONArray("devices") ?: return@runCatching emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("deviceId").takeIf { it.isNotBlank() } ?: continue
                    val type = runCatching {
                        RemoteConnectionType.valueOf(o.optString("connectionType"))
                    }.getOrDefault(RemoteConnectionType.SECURE_REMOTE)
                    val scopeArr = o.optJSONArray("allowedScopes") ?: JSONArray()
                    val scopes = buildSet {
                        for (j in 0 until scopeArr.length()) {
                            RemoteOperationScope.fromWire(scopeArr.optString(j))?.let(::add)
                        }
                    }
                    add(
                        RemoteDeviceRecord(
                            deviceId = id,
                            displayName = o.optString("displayName", id),
                            manufacturer = o.optString("manufacturer", "Unknown"),
                            model = o.optString("model", "Unknown"),
                            androidVersion = o.optString("androidVersion", "Unknown"),
                            apiLevel = o.optInt("apiLevel", 0),
                            fingerprintSha256 = o.optString("fingerprintSha256", ""),
                            endpointHost = o.optString("endpointHost", ""),
                            endpointPort = o.optInt("endpointPort", 0),
                            connectionType = type,
                            allowedScopes = scopes,
                            pairedAtMs = o.optLong("pairedAtMs", 0L),
                            lastConnectedMs = o.optLong("lastConnectedMs", 0L),
                            revoked = o.optBoolean("revoked", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
