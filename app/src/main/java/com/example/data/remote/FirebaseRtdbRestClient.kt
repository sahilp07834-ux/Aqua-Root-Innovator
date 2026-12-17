package com.example.data.remote

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class LiveTelemetrySnapshot(
    val moisture: Int? = null,
    val tankLevel: Int? = null,
    val temperatureC: Float? = null,
    val humidity: Int? = null,
    val pumpOn: Boolean? = null,
    val autoMode: Boolean? = null,
    val minThreshold: Int? = null,
    val maxThreshold: Int? = null,
    val heartbeatCounter: Long? = null,
    val hardwareReportedConnected: Boolean? = null
)

class FirebaseRtdbRestClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun buildRtdbUrl(baseUrl: String, path: String, apiKey: String): String {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val cleanPath = path.trimStart('/')
        val authQuery = if (apiKey.isNotBlank()) "?auth=${Uri.encode(apiKey.trim())}" else ""
        return "$cleanBase/$cleanPath.json$authQuery"
    }

    // --- BLYNK CLOUD REST API (Virtual Pins V0-V7) ---
    suspend fun fetchBlynkSnapshot(authToken: String): Result<LiveTelemetrySnapshot> =
        withContext(Dispatchers.IO) {
            runCatching {
                val token = Uri.encode(authToken.trim())
                val pinsUrl =
                    "https://blynk.cloud/external/api/get?token=$token&V0&V1&V2&V3&V4&V5&V6&V7"
                val pinsReq = Request.Builder().url(pinsUrl).get().build()

                val pinsJson = client.newCall(pinsReq).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        error("Blynk HTTP ${response.code}: ${body.ifBlank { response.message }}")
                    }
                    if (body.isBlank() || body == "null") JSONObject() else JSONObject(body)
                }

                val connectedFlag = runCatching {
                    val connUrl = "https://blynk.cloud/external/api/isHardwareConnected?token=$token"
                    val connReq = Request.Builder().url(connUrl).get().build()
                    client.newCall(connReq).execute().use { resp ->
                        if (resp.isSuccessful) resp.body?.string()?.trim()?.toBooleanStrictOrNull() else null
                    }
                }.getOrNull()

                LiveTelemetrySnapshot(
                    moisture = pinsJson.optIntOrNull("V0"),
                    tankLevel = pinsJson.optIntOrNull("V1"),
                    temperatureC = pinsJson.optFloatOrNull("V2"),
                    humidity = pinsJson.optIntOrNull("V3"),
                    pumpOn = pinsJson.optIntOrNull("V4")?.let { it == 1 }
                        ?: pinsJson.optBooleanOrNull("V4"),
                    autoMode = pinsJson.optIntOrNull("V5")?.let { it == 1 }
                        ?: pinsJson.optBooleanOrNull("V5"),
                    minThreshold = pinsJson.optIntOrNull("V6"),
                    heartbeatCounter = pinsJson.optLongOrNull("V7"),
                    hardwareReportedConnected = connectedFlag
                )
            }
        }

    suspend fun writeBlynkPin(authToken: String, pin: String, value: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val token = Uri.encode(authToken.trim())
                val cleanPin = Uri.encode(pin.trim())
                val cleanVal = Uri.encode(value.trim())
                val url = "https://blynk.cloud/external/api/update?token=$token&$cleanPin=$cleanVal"
                val request = Request.Builder().url(url).get().build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        val errBody = response.body?.string().orEmpty()
                        error("Blynk HTTP ${response.code}: ${errBody.ifBlank { response.message }}")
                    }
                }
            }
        }

    // --- FIREBASE REALTIME DATABASE REST API ---
    suspend fun fetchSnapshot(baseUrl: String, apiKey: String): Result<LiveTelemetrySnapshot> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = buildRtdbUrl(baseUrl, "", apiKey).replace("/.json", ".json")
                val request = Request.Builder().url(url).get().build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        error("RTDB HTTP ${response.code}: ${response.message}")
                    }
                    val body = response.body?.string().orEmpty()
                    if (body.isBlank() || body == "null") {
                        return@runCatching LiveTelemetrySnapshot()
                    }
                    val root = JSONObject(body)
                    val sensors = root.optJSONObject("sensors")
                    val control = root.optJSONObject("control")

                    val thresholdObj = control?.optJSONObject("threshold")
                    val thresholdInt = if (thresholdObj == null && control?.has("threshold") == true) {
                        control.optInt("threshold", -1).takeIf { it >= 0 }
                    } else null

                    val heartbeatVal = sensors?.optLongOrNull("heartbeat")
                        ?: sensors?.optLongOrNull("timestamp")
                        ?: root.optLongOrNull("heartbeat")

                    LiveTelemetrySnapshot(
                        moisture = sensors?.optIntOrNull("moisture"),
                        temperatureC = sensors?.optFloatOrNull("temp"),
                        humidity = sensors?.optIntOrNull("humidity"),
                        tankLevel = sensors?.optIntOrNull("tank"),
                        pumpOn = control?.takeIf { it.has("pump") }?.optBoolean("pump"),
                        autoMode = control?.takeIf { it.has("autoMode") }?.optBoolean("autoMode"),
                        minThreshold = thresholdObj?.optIntOrNull("min") ?: thresholdInt,
                        maxThreshold = thresholdObj?.optIntOrNull("max"),
                        heartbeatCounter = heartbeatVal
                    )
                }
            }
        }

    suspend fun putPumpState(baseUrl: String, apiKey: String, isOn: Boolean): Result<Unit> =
        putRawJson(baseUrl, "/control/pump", apiKey, isOn.toString())

    suspend fun putAutoMode(baseUrl: String, apiKey: String, autoMode: Boolean): Result<Unit> =
        putRawJson(baseUrl, "/control/autoMode", apiKey, autoMode.toString())

    suspend fun putThresholds(baseUrl: String, apiKey: String, min: Int, max: Int): Result<Unit> =
        putRawJson(baseUrl, "/control/threshold", apiKey, """{"min":$min,"max":$max}""")

    private suspend fun putRawJson(
        baseUrl: String,
        path: String,
        apiKey: String,
        jsonBody: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val url = buildRtdbUrl(baseUrl, path, apiKey)
            val request = Request.Builder()
                .url(url)
                .put(jsonBody.toRequestBody(jsonMediaType))
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("RTDB HTTP ${response.code}: ${response.message}")
                }
            }
        }
    }

    // --- NODEMCU ESP8266 WIFIMANAGER HOTSPOT PROVISIONING (192.168.4.1/wifisave) ---
    suspend fun provisionNodeMcuHotspot(
        ssid: String,
        password: String,
        blynkToken: String,
        rtdbUrl: String,
        apiKey: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val formBody = FormBody.Builder()
                .add("s", ssid) // Standard WiFiManager SSID param
                .add("p", password) // Standard WiFiManager Password param
                .add("ssid", ssid)
                .add("password", password)
                .add("blynk", blynkToken)
                .add("rtdbUrl", rtdbUrl)
                .add("apiKey", apiKey)
                .build()

            val request = Request.Builder()
                .url("http://192.168.4.1/wifisave")
                .post(formBody)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("NodeMCU returned HTTP ${response.code}")
                }
                response.body?.string().orEmpty().ifBlank { "Wi-Fi saved on 192.168.4.1/wifisave" }
            }
        }
    }
}

private fun JSONObject.optIntOrNull(key: String): Int? {
    if (!has(key) || isNull(key)) return null
    val raw = opt(key)?.toString()?.trim() ?: return null
    return raw.toDoubleOrNull()?.toInt()
}

private fun JSONObject.optLongOrNull(key: String): Long? {
    if (!has(key) || isNull(key)) return null
    val raw = opt(key)?.toString()?.trim() ?: return null
    return raw.toDoubleOrNull()?.toLong()
}

private fun JSONObject.optFloatOrNull(key: String): Float? {
    if (!has(key) || isNull(key)) return null
    val raw = opt(key)?.toString()?.trim() ?: return null
    return raw.toFloatOrNull()
}

private fun JSONObject.optBooleanOrNull(key: String): Boolean? {
    if (!has(key) || isNull(key)) return null
    return when (val v = opt(key)) {
        is Boolean -> v
        is Number -> v.toInt() == 1
        is String -> v.equals("true", ignoreCase = true) || v == "1"
        else -> null
    }
}
