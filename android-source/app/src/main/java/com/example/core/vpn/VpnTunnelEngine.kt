package com.example.core.vpn

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.VpnService
import com.example.core.model.ServerNode
import com.example.core.security.DeviceIdentityProvider

enum class TunnelFailureReason {
  NO_VERIFIED_GATEWAY,
  NO_NETWORK,
  PERMISSION_REQUIRED,
  ENGINE_FAILURE,
}

sealed class TunnelSessionResult {
  data class Established(val interfaceAddress: String) : TunnelSessionResult()

  data class Failure(
    val reason: TunnelFailureReason,
    val detail: String,
  ) : TunnelSessionResult()
}

interface TunnelDriver {
  suspend fun establishTunnel(service: VpnService, server: ServerNode): TunnelSessionResult

  suspend fun closeTunnel()

  fun isProtocolConfigured(): Boolean
}

/**
 * Placeholder-free honest driver: refuses to establish or fake a VPN connection until a real
 * protocol core and verified operational gateway configuration are provided and integrated.
 */
class GatewayVerificationPendingDriver : TunnelDriver {
  override fun isProtocolConfigured(): Boolean = false

  override suspend fun establishTunnel(
    service: VpnService,
    server: ServerNode,
  ): TunnelSessionResult {
    return TunnelSessionResult.Failure(
      reason = TunnelFailureReason.NO_VERIFIED_GATEWAY,
      detail = "Operational VPN gateway and protocol core have not been verified yet.",
    )
  }

  override suspend fun closeTunnel() = Unit
}

data class SystemDiagnosticsReport(
  val hasActiveInternet: Boolean,
  val activeTransport: String,
  val activeDnsServers: List<String>,
  val vpnPermissionGranted: Boolean,
  val keystoreP256Ready: Boolean,
  val hardwareBackedKeystore: Boolean,
  val deviceFingerprint: String,
  val workerContractVerified: Boolean,
  val protocolCoreVerified: Boolean,
  val operationalGatewayCount: Int,
)

class SystemDiagnosticsCollector(
  private val context: Context,
  private val deviceIdentityProvider: DeviceIdentityProvider,
  private val tunnelDriver: TunnelDriver,
) {
  fun collect(cachedServerCount: Int): SystemDiagnosticsReport {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val network = cm.activeNetwork
    val caps = network?.let { cm.getNetworkCapabilities(it) }
    val links = network?.let { cm.getLinkProperties(it) }

    val hasInternet =
      caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

    val transport =
      when {
        caps == null -> "None"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
        else -> "Other"
      }

    val dnsServers = links?.dnsServers?.mapNotNull { it.hostAddress }.orEmpty()
    val vpnPrepared = VpnService.prepare(context) == null
    val identity = deviceIdentityProvider.getOrCreateIdentity()

    return SystemDiagnosticsReport(
      hasActiveInternet = hasInternet,
      activeTransport = transport,
      activeDnsServers = dnsServers,
      vpnPermissionGranted = vpnPrepared,
      keystoreP256Ready = identity.isKeystoreBacked,
      hardwareBackedKeystore = identity.isHardwareBacked,
      deviceFingerprint = identity.fingerprintShort,
      workerContractVerified = false,
      protocolCoreVerified = tunnelDriver.isProtocolConfigured(),
      operationalGatewayCount = cachedServerCount,
    )
  }
}
