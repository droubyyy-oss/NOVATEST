package com.novatv.app.vpn

import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.util.Log
import com.novatv.app.R
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import com.wireguard.crypto.KeyPair
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.BufferedReader
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class VpnServer(
    val id: String,
    val name: String,
    val flagRes: Int,
    val endpoint: String,
    val recommended: Boolean = false
)

enum class VpnStatus {
    DISCONNECTED, CONNECTING, CONNECTED, ERROR
}

data class VpnUiState(
    val status: VpnStatus = VpnStatus.DISCONNECTED,
    val server: VpnServer = VpnManager.servers.first(),
    val message: String = ""
)

object VpnManager {
    private const val TAG = "NovaVPN"
    private const val PREF = "novatv_vpn_prefs"
    private const val KEY_SERVER_ID = "selected_server_id"
    private const val KEY_PRIV_KEY = "wg_private_key"
    private const val KEY_ADDR_V4 = "wg_addr_v4"
    private const val KEY_ADDR_V6 = "wg_addr_v6"
    private const val KEY_PEER_PUB = "wg_peer_pub"
    private const val WARP_DEFAULT_PEER_PUB = "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo="

    val servers = listOf(
        VpnServer("de", "سيرفر ألمانيا السريع (Frankfurt)", R.drawable.flag_germany, "162.159.193.1:2408", recommended = true),
        VpnServer("nl", "سيرفر هولندا (Amsterdam)", R.drawable.flag_netherlands, "162.159.192.1:2408"),
        VpnServer("uk", "سيرفر بريطانيا (London)", R.drawable.flag_united_kingdom, "162.159.192.2:2408"),
        VpnServer("fr", "سيرفر فرنسا (Paris)", R.drawable.flag_france, "162.159.192.3:2408"),
        VpnServer("us", "سيرفر أمريكا (New York)", R.drawable.flag_united_states, "162.159.192.4:2408")
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var backend: GoBackend? = null
    private val _state = MutableStateFlow(VpnUiState())
    val state: StateFlow<VpnUiState> = _state.asStateFlow()

    private val tunnel = object : Tunnel {
        override fun getName(): String = "AlammnaVPN"
        override fun onStateChange(newState: Tunnel.State) {
            val status = when (newState) {
                Tunnel.State.UP -> VpnStatus.CONNECTED
                Tunnel.State.DOWN -> VpnStatus.DISCONNECTED
                Tunnel.State.TOGGLE -> VpnStatus.CONNECTING
            }
            _state.value = _state.value.copy(
                status = status,
                message = if (status == VpnStatus.CONNECTED) "متصل عبر ${_state.value.server.name}" else ""
            )
        }
    }

    fun init(context: Context) {
        val appCtx = context.applicationContext
        val savedId = appCtx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY_SERVER_ID, "de")
        val selected = servers.firstOrNull { it.id == savedId } ?: servers.first()
        _state.value = _state.value.copy(server = selected)
        runCatching {
            val b = ensureBackend(appCtx)
            val isRunning = b.runningTunnelNames.contains(tunnel.name)
            if (isRunning) {
                _state.value = _state.value.copy(status = VpnStatus.CONNECTED, message = "متصل عبر ${selected.name}")
            }
        }
    }

    fun selectServer(context: Context, server: VpnServer) {
        context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit().putString(KEY_SERVER_ID, server.id).apply()
        val wasConnected = _state.value.status == VpnStatus.CONNECTED
        _state.value = _state.value.copy(server = server)
        if (wasConnected) {
            connect(context)
        }
    }

    fun prepareVpnIntent(context: Context): Intent? = VpnService.prepare(context)

    fun connect(context: Context) {
        val appCtx = context.applicationContext
        if (_state.value.status == VpnStatus.CONNECTING) return
        _state.value = _state.value.copy(status = VpnStatus.CONNECTING, message = "جاري إنشاء نفق WireGuard آمن...")

        scope.launch {
            try {
                val b = ensureBackend(appCtx)
                val server = _state.value.server
                val configStr = buildWarpConfig(appCtx, server.endpoint)
                val config = Config.parse(BufferedReader(StringReader(configStr)))
                b.setState(tunnel, Tunnel.State.UP, config)
                _state.value = _state.value.copy(
                    status = VpnStatus.CONNECTED,
                    message = "متصل الآن • ${server.name}"
                )
            } catch (e: Throwable) {
                Log.e(TAG, "VPN connect error", e)
                _state.value = _state.value.copy(
                    status = VpnStatus.ERROR,
                    message = "تعذر الاتصال: ${e.message ?: "تحقق من إذن VPN"}"
                )
            }
        }
    }

    fun disconnect(context: Context) {
        val appCtx = context.applicationContext
        scope.launch {
            runCatching {
                val b = ensureBackend(appCtx)
                b.setState(tunnel, Tunnel.State.DOWN, null)
            }
            _state.value = _state.value.copy(status = VpnStatus.DISCONNECTED, message = "")
        }
    }

    fun isConnected(): Boolean = _state.value.status == VpnStatus.CONNECTED

    private fun ensureBackend(appCtx: Context): GoBackend {
        return backend ?: synchronized(this) {
            backend ?: GoBackend(appCtx).also { backend = it }
        }
    }

    private suspend fun buildWarpConfig(appCtx: Context, endpoint: String): String = withContext(Dispatchers.IO) {
        val prefs = appCtx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        var privKey = prefs.getString(KEY_PRIV_KEY, null).orEmpty()
        var addrV4 = prefs.getString(KEY_ADDR_V4, null).orEmpty()
        var addrV6 = prefs.getString(KEY_ADDR_V6, null).orEmpty()
        var peerPub = prefs.getString(KEY_PEER_PUB, null).orEmpty()

        if (privKey.isBlank() || addrV4.isBlank()) {
            val registered = runCatching { registerCloudflareWarp() }.getOrNull()
            if (registered != null) {
                privKey = registered.first
                addrV4 = registered.second
                addrV6 = registered.third
                peerPub = registered.fourth
                prefs.edit()
                    .putString(KEY_PRIV_KEY, privKey)
                    .putString(KEY_ADDR_V4, addrV4)
                    .putString(KEY_ADDR_V6, addrV6)
                    .putString(KEY_PEER_PUB, peerPub)
                    .apply()
            } else {
                // Fallback static WARP profile if Cloudflare reg API is unreachable
                privKey = "yM/7RBCFUqi2yQGEcL0PzCabgV6kF7AZN/XNqBCLwkM="
                addrV4 = "172.16.0.2/32"
                addrV6 = "2606:4700:110:8c5c:9ce3:72a4:b900:dc64/128"
                peerPub = WARP_DEFAULT_PEER_PUB
            }
        }

        val addresses = listOf(addrV4, addrV6).filter { it.isNotBlank() }.joinToString(", ")
        """
            [Interface]
            PrivateKey = $privKey
            Address = $addresses
            DNS = 1.1.1.1, 1.0.0.1
            MTU = 1280

            [Peer]
            PublicKey = ${peerPub.ifBlank { WARP_DEFAULT_PEER_PUB }}
            Endpoint = $endpoint
            AllowedIPs = 0.0.0.0/0, ::/0
            PersistentKeepalive = 25
        """.trimIndent()
    }

    private data class WarpReg(val first: String, val second: String, val third: String, val fourth: String)

    private fun registerCloudflareWarp(): WarpReg? {
        val kp = KeyPair()
        val pubB64 = kp.publicKey.toBase64()
        val privB64 = kp.privateKey.toBase64()
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val payload = JSONObject().apply {
            put("key", pubB64)
            put("install_id", "")
            put("fcm_token", "")
            put("tos", sdf.format(Date()))
            put("model", "Android")
            put("serial_number", "")
            put("locale", "en_US")
        }
        val regClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
        val req = Request.Builder()
            .url("https://api.cloudflareclient.com/v0a2158/reg")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("User-Agent", "okhttp/3.12.1")
            .header("CF-Client-Version", "a-6.10-2158")
            .build()
        regClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val json = JSONObject(resp.body?.string().orEmpty())
            val config = json.getJSONObject("config")
            val iface = config.getJSONObject("interface").getJSONObject("addresses")
            val v4 = iface.optString("v4", "172.16.0.2").let { if (it.contains("/")) it else "$it/32" }
            val v6 = iface.optString("v6", "").let { if (it.isBlank() || it.contains("/")) it else "$it/128" }
            val peer = config.getJSONArray("peers").getJSONObject(0)
            val peerPub = peer.optString("public_key", WARP_DEFAULT_PEER_PUB)
            return WarpReg(privB64, v4, v6, peerPub)
        }
    }
}
