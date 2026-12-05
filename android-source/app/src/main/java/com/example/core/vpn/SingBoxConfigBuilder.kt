package com.example.core.vpn

import android.net.Uri
import android.util.Base64
import com.example.core.model.ServerNode
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder

/**
 * Converts the authenticated feed's URI records into sing-box's native JSON schema.
 * Only explicitly supported URI forms are accepted; malformed/unknown formats fail closed.
 */
object SingBoxConfigBuilder {
  fun build(server: ServerNode): String {
    require(server.rawConfig.isNotBlank()) { "سرور فاقد کانفیگ خام است." }
    val outbound = when {
      server.rawConfig.startsWith("vmess://", true) -> vmess(server.rawConfig)
      server.rawConfig.startsWith("vless://", true) -> vless(server.rawConfig)
      server.rawConfig.startsWith("trojan://", true) -> trojan(server.rawConfig)
      server.rawConfig.startsWith("ss://", true) -> shadowsocks(server.rawConfig)
      else -> error("پروتکل این کانفیگ پشتیبانی نمی‌شود: ${server.protocol}")
    }
    outbound.put("tag", "proxy")
    val dns = JSONObject()
      .put("servers", JSONArray().put(JSONObject().put("tag", "dns-remote").put("address", "https://1.1.1.1/dns-query").put("detour", "proxy")))
      .put("final", "dns-remote")
    val route = JSONObject()
      .put("auto_detect_interface", true)
      .put("final", "proxy")
    return JSONObject()
      .put("log", JSONObject().put("level", "warn"))
      .put("dns", dns)
      .put("inbounds", JSONArray().put(JSONObject()
        .put("type", "tun").put("tag", "tun-in").put("interface_name", "nexvpn")
        .put("address", JSONArray().put("172.19.0.1/30").put("fdfe:dcba:9876::1/126"))
        .put("mtu", 9000).put("auto_route", true).put("strict_route", true)
        .put("stack", "system")))
      .put("outbounds", JSONArray().put(outbound)
        .put(JSONObject().put("type", "direct").put("tag", "direct"))
        .put(JSONObject().put("type", "block").put("tag", "block")))
      .put("route", route)
      .toString()
  }

  private fun vmess(raw: String): JSONObject {
    val encoded = raw.removePrefix("vmess://").substringBefore('#')
    val data = JSONObject(String(Base64.decode(encoded, Base64.DEFAULT), Charsets.UTF_8))
    val out = JSONObject()
      .put("type", "vmess")
      .put("server", data.getString("add"))
      .put("server_port", data.getInt("port"))
      .put("uuid", data.getString("id"))
      .put("security", data.optString("scy").ifBlank { "auto" })
      .put("alter_id", data.optInt("aid", 0))
    val tls = data.optString("tls").equals("tls", true)
    if (tls) out.put("tls", JSONObject().put("enabled", true)
      .put("server_name", data.optString("sni").ifBlank { data.optString("host") }))
    addTransport(out, data.optString("net"), data.optString("path"), data.optString("host"), data.optString("serviceName"))
    return out
  }

  private fun vless(raw: String): JSONObject {
    val uri = Uri.parse(raw)
    val out = JSONObject()
      .put("type", "vless")
      .put("server", requireNotNull(uri.host) { "آدرس سرور VLESS نامعتبر است." })
      .put("server_port", validPort(uri.port))
      .put("uuid", requireNotNull(uri.userInfo) { "شناسه VLESS موجود نیست." }.substringBefore(':'))
    val q = uri
    val security = q.getQueryParameter("security").orEmpty()
    if (security == "tls" || security == "reality") {
      val tls = JSONObject().put("enabled", true)
        .put("server_name", q.getQueryParameter("sni") ?: uri.host)
      q.getQueryParameter("fp")?.takeIf { it.isNotBlank() }?.let {
        tls.put("utls", JSONObject().put("enabled", true).put("fingerprint", it))
      }
      if (security == "reality") {
        val reality = JSONObject().put("enabled", true)
        q.getQueryParameter("pbk")?.let { reality.put("public_key", it) }
        q.getQueryParameter("sid")?.let { reality.put("short_id", it) }
        tls.put("reality", reality)
      }
      out.put("tls", tls)
    }
    addTransport(out, q.getQueryParameter("type").orEmpty(), q.getQueryParameter("path").orEmpty(),
      q.getQueryParameter("host").orEmpty(), q.getQueryParameter("serviceName").orEmpty())
    return out
  }

  private fun trojan(raw: String): JSONObject {
    val uri = Uri.parse(raw)
    val out = JSONObject()
      .put("type", "trojan")
      .put("server", requireNotNull(uri.host) { "آدرس سرور Trojan نامعتبر است." })
      .put("server_port", validPort(uri.port))
      .put("password", URLDecoder.decode(requireNotNull(uri.userInfo), "UTF-8"))
    val q = uri
    val sni = q.getQueryParameter("sni") ?: q.getQueryParameter("peer") ?: uri.host
    out.put("tls", JSONObject().put("enabled", true).put("server_name", sni))
    addTransport(out, q.getQueryParameter("type").orEmpty(), q.getQueryParameter("path").orEmpty(),
      q.getQueryParameter("host").orEmpty(), q.getQueryParameter("serviceName").orEmpty())
    return out
  }

  private fun shadowsocks(raw: String): JSONObject {
    val body = raw.removePrefix("ss://").substringBefore('#').substringBefore('?')
    val uri = Uri.parse("https://$body")
    val userInfo = uri.userInfo ?: error("اطلاعات احراز هویت Shadowsocks نامعتبر است.")
    val decoded = runCatching { String(Base64.decode(userInfo, Base64.DEFAULT), Charsets.UTF_8) }.getOrDefault(userInfo)
    val method = decoded.substringBefore(':')
    val password = decoded.substringAfter(':', "")
    require(method.isNotBlank() && password.isNotBlank()) { "روش رمزنگاری یا گذرواژه Shadowsocks نامعتبر است." }
    return JSONObject().put("type", "shadowsocks")
      .put("server", requireNotNull(uri.host)).put("server_port", validPort(uri.port))
      .put("method", method).put("password", password)
  }

  private fun addTransport(out: JSONObject, network: String, path: String, host: String, serviceName: String) {
    when (network.lowercase()) {
      "", "tcp" -> Unit
      "ws" -> {
        val headers = JSONObject()
        if (host.isNotBlank()) headers.put("Host", host)
        out.put("transport", JSONObject().put("type", "ws")
          .put("path", path.ifBlank { "/" }).put("headers", headers))
      }
      "grpc" -> out.put("transport", JSONObject().put("type", "grpc")
        .put("service_name", serviceName.ifBlank { path.trim('/') }))
      "httpupgrade" -> out.put("transport", JSONObject().put("type", "httpupgrade")
        .put("path", path.ifBlank { "/" }).put("host", host))
      else -> error("نوع انتقال پشتیبانی نمی‌شود: $network")
    }
  }

  private fun validPort(port: Int): Int {
    require(port in 1..65535) { "شماره پورت سرور نامعتبر است." }
    return port
  }
}
