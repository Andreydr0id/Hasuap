package com.example.core

import android.util.Base64
import com.example.model.WarpConfig
import com.example.model.WarpEndpointResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.Proxy
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Pure-Kotlin RFC 7748 X25519 key generator + real Cloudflare WARP client registration
 * + endpoint latency scanner (works on Android API 24–36 with zero native dependencies).
 */
object WarpClient {
    private const val REG_URL = "https://api.cloudflareclient.com/v0a2158/reg"
    private const val DEFAULT_WARP_PEER_KEY = "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo="
    private const val MAX_RESPONSE_BYTES = 512 * 1024

    private val P = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19))
    private val A24 = BigInteger.valueOf(121665)

    private val CANDIDATE_ENDPOINTS = listOf(
        "162.159.192.1" to 2408,
        "162.159.192.1" to 500,
        "162.159.192.2" to 2408,
        "162.159.192.7" to 894,
        "162.159.193.1" to 2408,
        "162.159.193.5" to 4500,
        "162.159.195.1" to 2408,
        "188.114.96.1" to 2408,
        "188.114.96.3" to 854,
        "188.114.97.1" to 2408,
        "188.114.98.224" to 2408,
        "188.114.99.224" to 1701,
    )

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    data class KeyPairBase64(val privateKey: String, val publicKey: String)

    fun generateX25519KeyPair(): KeyPairBase64 {
        val priv = ByteArray(32)
        SecureRandom().nextBytes(priv)
        // RFC 7748 scalar clamping
        priv[0] = (priv[0].toInt() and 248).toByte()
        priv[31] = (priv[31].toInt() and 127).toByte()
        priv[31] = (priv[31].toInt() or 64).toByte()

        val pub = x25519ScalarMultBase(priv)
        return KeyPairBase64(
            privateKey = Base64.encodeToString(priv, Base64.NO_WRAP),
            publicKey = Base64.encodeToString(pub, Base64.NO_WRAP)
        )
    }

    suspend fun registerAccount(
        current: WarpConfig,
        proxyPort: Int? = null
    ): Result<WarpConfig> =
        withContext(Dispatchers.IO) {
            runCatching {
                val keys = generateX25519KeyPair()
                val isoFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val bodyJson = JSONObject().apply {
                    put("key", keys.publicKey)
                    put("install_id", "")
                    put("fcm_token", "")
                    put("tos", isoFmt.format(Date()))
                    put("model", "Android")
                    put("serial_number", "")
                    put("locale", "en_US")
                    put("warp_enabled", true)
                }

                val useProxy = proxyPort != null && proxyPort in 1024..65535
                val client = if (useProxy) {
                    LiveLogBuffer.i(
                        "WARP",
                        "Registering new X25519 key with Cloudflare WARP API via proxy 127.0.0.1:$proxyPort…"
                    )
                    httpClient.newBuilder()
                        .proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", proxyPort!!)))
                        .build()
                } else {
                    LiveLogBuffer.i("WARP", "Registering new X25519 key with Cloudflare WARP API…")
                    httpClient
                }
                val request = Request.Builder()
                    .url(REG_URL)
                    .post(bodyJson.toString().toRequestBody("application/json; charset=UTF-8".toMediaType()))
                    .header("User-Agent", "okhttp/4.10.0")
                    .header("CF-Client-Version", "a-6.11-2223")
                    .build()

                client.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        error("Cloudflare API HTTP ${resp.code}: ${resp.message}")
                    }
                    val bodyStream = resp.body?.byteStream() ?: error("Empty WARP response")
                    val buf = ByteArray(4096)
                    val out = java.io.ByteArrayOutputStream()
                    var total = 0
                    while (true) {
                        val n = bodyStream.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_RESPONSE_BYTES) error("WARP API response too large")
                        out.write(buf, 0, n)
                    }
                    val respText = out.toByteArray().toString(Charsets.UTF_8)
                    val json = JSONObject(respText)
                    val cfg = json.getJSONObject("config")
                    val clientId = cfg.optString("client_id")
                    val iface = cfg.getJSONObject("interface").getJSONObject("addresses")
                    val v4 = iface.optString("v4", "172.16.0.2").let { if (it.contains("/")) it else "$it/32" }
                    val v6 = iface.optString("v6", "").let { if (it.isNotBlank() && !it.contains("/")) "$it/128" else it }
                    val peer = cfg.getJSONArray("peers").getJSONObject(0)
                    val peerKey = peer.optString("public_key", DEFAULT_WARP_PEER_KEY)
                    val rawEndpoint = peer.optJSONObject("endpoint")?.optString("v4")
                        ?.takeIf { it.isNotBlank() } ?: current.endpoint
                    val endpointHost = if (rawEndpoint.endsWith(":0")) {
                        rawEndpoint.removeSuffix(":0") + ":2408"
                    } else {
                        rawEndpoint
                    }
                    val reserved = deriveReservedBytes(clientId)
                    val license = json.optJSONObject("account")?.optString("license").orEmpty()

                    LiveLogBuffer.i("WARP", "Registered WARP IPv4=$v4 reserved=[$reserved] endpoint=$endpointHost")
                    current.copy(
                        enabled = true,
                        privateKey = keys.privateKey,
                        peerPublicKey = peerKey,
                        ipv4 = v4,
                        ipv6 = v6,
                        clientId = clientId,
                        reserved = reserved,
                        endpoint = endpointHost,
                        licenseKey = license.ifBlank { current.licenseKey }
                    )
                }
            }.onFailure { err ->
                LiveLogBuffer.e("WARP", "WARP registration failed: ${err.message}")
            }
        }

    fun deriveReservedBytes(clientIdBase64: String): String {
        if (clientIdBase64.isBlank()) return "0,0,0"
        return runCatching {
            val bytes = Base64.decode(clientIdBase64, Base64.DEFAULT)
            if (bytes.size >= 3) {
                "${bytes[0].toInt() and 0xFF},${bytes[1].toInt() and 0xFF},${bytes[2].toInt() and 0xFF}"
            } else "0,0,0"
        }.getOrDefault("0,0,0")
    }

    suspend fun scanEndpoints(): List<WarpEndpointResult> = coroutineScope {
        LiveLogBuffer.i("WARP", "Scanning ${CANDIDATE_ENDPOINTS.size} Cloudflare endpoints…")
        val gate = Semaphore(6)
        val results = CANDIDATE_ENDPOINTS.map { (host, port) ->
            async(Dispatchers.IO) {
                gate.withPermit {
                    // Check TCP reachability on HTTPS/443 fallback if UDP 2408 can't handshake via raw TCP
                    val direct = LatencyProber.measureTcpEndpoint(host, 443, 1800)
                    WarpEndpointResult("$host:$port", direct)
                }
            }
        }.awaitAll()
            .sortedWith(compareBy { if (it.pingMs > 0) it.pingMs else Int.MAX_VALUE })
        val ok = results.count { it.pingMs > 0 }
        LiveLogBuffer.i("WARP", "Endpoint scan finished: $ok reachable, best=${results.firstOrNull()?.endpoint}")
        results
    }

    // RFC 7748 Montgomery ladder for u = 9 (Curve25519)
    private fun x25519ScalarMultBase(scalar: ByteArray): ByteArray {
        val k = decodeLittleEndian(scalar)
        val x1 = BigInteger.valueOf(9)
        var x2 = BigInteger.ONE
        var z2 = BigInteger.ZERO
        var x3 = x1
        var z3 = BigInteger.ONE
        var swap = 0

        for (t in 254 downTo 0) {
            val kt = if (k.testBit(t)) 1 else 0
            swap = swap xor kt
            if (swap != 0) {
                val tx = x2; x2 = x3; x3 = tx
                val tz = z2; z2 = z3; z3 = tz
            }
            swap = kt

            val a = x2.add(z2).mod(P)
            val aa = a.multiply(a).mod(P)
            val b = x2.subtract(z2).mod(P)
            val bb = b.multiply(b).mod(P)
            val e = aa.subtract(bb).mod(P)
            val c = x3.add(z3).mod(P)
            val d = x3.subtract(z3).mod(P)
            val da = d.multiply(a).mod(P)
            val cb = c.multiply(b).mod(P)

            val daPlusCb = da.add(cb).mod(P)
            x3 = daPlusCb.multiply(daPlusCb).mod(P)
            val daMinusCb = da.subtract(cb).mod(P)
            z3 = x1.multiply(daMinusCb.multiply(daMinusCb).mod(P)).mod(P)
            x2 = aa.multiply(bb).mod(P)
            z2 = e.multiply(aa.add(A24.multiply(e)).mod(P)).mod(P)
        }
        if (swap != 0) {
            val tx = x2; x2 = x3; x3 = tx
            val tz = z2; z2 = z3; z3 = tz
        }
        val res = x2.multiply(z2.modPow(P.subtract(BigInteger.valueOf(2)), P)).mod(P)
        return encodeLittleEndian32(res)
    }

    private fun decodeLittleEndian(bytes: ByteArray): BigInteger {
        val be = bytes.reversedArray()
        return BigInteger(1, be)
    }

    private fun encodeLittleEndian32(value: BigInteger): ByteArray {
        val raw = value.toByteArray()
        val out = ByteArray(32)
        for (i in 0 until 32) {
            val idx = raw.size - 1 - i
            out[i] = if (idx >= 0) raw[idx] else 0
        }
        return out
    }
}
