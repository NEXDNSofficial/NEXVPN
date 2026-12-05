package com.example.core.network

import android.util.Base64
import com.example.core.security.DeviceIdentityProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigInteger
import java.net.URI
import java.security.KeyFactory
import java.security.interfaces.ECPublicKey
import java.security.spec.X509EncodedKeySpec
import java.util.concurrent.TimeUnit

data class WorkerActivation(
  val plan: String,
  val expiresAt: Long,
  val activatedAt: Long,
  val allowedCountries: List<String>,
)

data class WorkerServer(
  val id: String,
  val country: String,
  val protocol: String,
  val config: String,
  val source: String,
  val checkedAt: Long,
  val latencyMs: Int,
)

class WorkerApiClient(
  private val identityProvider: DeviceIdentityProvider,
  private val baseUrl: String = DEFAULT_BASE_URL,
) {
  private val client = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(25, TimeUnit.SECONDS)
    .writeTimeout(15, TimeUnit.SECONDS)
    .build()
  private val jsonType = "application/json; charset=utf-8".toMediaType()

  suspend fun activate(code: String): WorkerActivation = withContext(Dispatchers.IO) {
    val identity = identityProvider.getOrCreateIdentity()
    check(identity.isKeystoreBacked && identity.publicKeyBase64.isNotBlank()) {
      "کلید امن دستگاه در دسترس نیست."
    }
    val jwk = publicJwk(identity.publicKeyBase64)
    val challenge = post("/api/challenge/activate", JSONObject().put("publicKeyJwk", jwk))
    val challengeId = challenge.getString("challengeId")
    val message = challenge.getString("message")
    val signature = identityProvider.signChallenge(message.toByteArray(Charsets.UTF_8))
      ?: error("امضای امن دستگاه ناموفق بود.")
    val result = post("/api/activate", JSONObject()
      .put("code", code.trim().uppercase())
      .put("challengeId", challengeId)
      .put("signature", Base64.encodeToString(derToP1363(signature), Base64.NO_WRAP)))
    WorkerActivation(
      plan = result.getString("plan"),
      expiresAt = result.getLong("expiresAt"),
      activatedAt = result.getLong("activatedAt"),
      allowedCountries = result.optJSONArray("allowedCountries").toStringList(),
    )
  }

  suspend fun logout(code: String): Boolean = withContext(Dispatchers.IO) {
    val identity = identityProvider.getOrCreateIdentity()
    val challenge = post("/api/challenge/logout", JSONObject().put("publicKeyJwk", publicJwk(identity.publicKeyBase64)))
    val message = challenge.getString("message")
    val signature = identityProvider.signChallenge(message.toByteArray(Charsets.UTF_8))
      ?: error("امضای امن دستگاه ناموفق بود.")
    post("/api/logout", JSONObject()
      .put("code", code.trim().uppercase())
      .put("challengeId", challenge.getString("challengeId"))
      .put("signature", Base64.encodeToString(derToP1363(signature), Base64.NO_WRAP)))
    true
  }

  suspend fun fetchServers(code: String): List<WorkerServer> = withContext(Dispatchers.IO) {
    val identity = identityProvider.getOrCreateIdentity()
    val timestamp = System.currentTimeMillis()
    val nonce = ByteArray(24).also { java.security.SecureRandom().nextBytes(it) }
    val nonceHex = nonce.joinToString("") { "%02x".format(it) }
    val message = "NEXVPN|servers|${code.trim().uppercase()}|$timestamp|$nonceHex"
    val signature = identityProvider.signChallenge(message.toByteArray(Charsets.UTF_8))
      ?: error("امضای امن دستگاه ناموفق بود.")
    val response = post("/api/servers", JSONObject()
      .put("code", code.trim().uppercase())
      .put("nonce", nonceHex)
      .put("timestamp", timestamp)
      .put("signature", Base64.encodeToString(derToP1363(signature), Base64.NO_WRAP)))
    val array = response.optJSONArray("servers") ?: JSONArray()
    buildList {
      for (i in 0 until array.length()) {
        val item = array.getJSONObject(i)
        val config = item.optString("config")
        if (config.isBlank() || !item.optBoolean("permissionConfirmed")) continue
        add(WorkerServer(
          id = item.getString("id"),
          country = item.getString("country"),
          protocol = item.getString("protocol"),
          config = config,
          source = item.optString("source"),
          checkedAt = item.optLong("checkedAt"),
          latencyMs = item.optInt("latencyMs", -1),
        ))
      }
    }
  }

  private fun post(path: String, payload: JSONObject): JSONObject {
    val request = Request.Builder()
      .url(baseUrl.trimEnd('/') + path)
      .post(payload.toString().toRequestBody(jsonType))
      .header("Accept", "application/json")
      .build()
    client.newCall(request).execute().use { response ->
      val text = response.body?.string().orEmpty()
      val data = runCatching { JSONObject(text) }.getOrElse { JSONObject() }
      if (!response.isSuccessful || !data.optBoolean("ok")) {
        throw IllegalStateException(data.optString("error").ifBlank { "Worker error HTTP ${response.code}" })
      }
      return data
    }
  }

  private fun publicJwk(encoded: String): JSONObject {
    val bytes = Base64.decode(encoded, Base64.DEFAULT)
    val publicKey = KeyFactory.getInstance("EC")
      .generatePublic(X509EncodedKeySpec(bytes)) as ECPublicKey
    return JSONObject()
      .put("kty", "EC")
      .put("crv", "P-256")
      .put("x", Base64.encodeToString(fixed32(publicKey.w.affineX), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING))
      .put("y", Base64.encodeToString(fixed32(publicKey.w.affineY), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING))
      .put("ext", true)
  }

  private fun fixed32(value: BigInteger): ByteArray {
    val raw = value.toByteArray()
    return when {
      raw.size == 32 -> raw
      raw.size == 33 && raw[0] == 0.toByte() -> raw.copyOfRange(1, 33)
      raw.size < 32 -> ByteArray(32 - raw.size) + raw
      else -> error("Invalid P-256 coordinate")
    }
  }

  // Java's ECDSA provider returns ASN.1 DER; WebCrypto expects fixed-width IEEE-P1363 r||s.
  private fun derToP1363(der: ByteArray): ByteArray {
    require(der.size >= 8 && der[0] == 0x30.toByte()) { "Invalid ECDSA signature" }
    var offset = 2
    require(der[offset++] == 0x02.toByte()) { "Invalid ECDSA r" }
    val rLength = der[offset++].toInt() and 0xff
    val r = der.copyOfRange(offset, offset + rLength); offset += rLength
    require(der[offset++] == 0x02.toByte()) { "Invalid ECDSA s" }
    val sLength = der[offset++].toInt() and 0xff
    val s = der.copyOfRange(offset, offset + sLength)
    return fixed32(BigInteger(1, r)) + fixed32(BigInteger(1, s))
  }

  private fun JSONArray?.toStringList(): List<String> {
    if (this == null) return emptyList()
    return buildList { for (i in 0 until length()) add(getString(i)) }
  }

  companion object {
    const val DEFAULT_BASE_URL = "https://nexvpn.alirezacxs89.workers.dev"
  }
}
