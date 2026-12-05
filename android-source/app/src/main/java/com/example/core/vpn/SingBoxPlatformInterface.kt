package com.example.core.vpn

import android.net.VpnService
import android.os.Build
import android.util.Log
import io.nekohasekai.libbox.AutoRedirectHandler
import io.nekohasekai.libbox.AutoRedirectSession
import io.nekohasekai.libbox.BridgeOptions
import io.nekohasekai.libbox.BridgeSession
import io.nekohasekai.libbox.CommandServerHandler
import io.nekohasekai.libbox.ConnectionOwner
import io.nekohasekai.libbox.InterfaceUpdateListener
import io.nekohasekai.libbox.LocalDNSTransport
import io.nekohasekai.libbox.NeighborUpdateListener
import io.nekohasekai.libbox.NetworkInterfaceIterator
import io.nekohasekai.libbox.PlatformInterface
import io.nekohasekai.libbox.PlatformUser
import io.nekohasekai.libbox.ShellSession
import io.nekohasekai.libbox.StringIterator
import io.nekohasekai.libbox.SystemProxyStatus
import io.nekohasekai.libbox.TunOptions
import io.nekohasekai.libbox.WIFIState

/**
 * Minimal Android platform bridge for sing-box. Features requiring root, shell, bridge,
 * or auto-redirect are deliberately unsupported; ordinary VPN/TUN routing is supported.
 */
class SingBoxPlatformInterface(private val vpn: NexVpnService) : PlatformInterface {
  override fun usePlatformAutoDetectInterfaceControl(): Boolean = false
  override fun autoDetectInterfaceControl(fd: Int) { vpn.protect(fd) }
  override fun openTun(options: TunOptions): Int = vpn.openSingBoxTun(options)
  override fun findConnectionOwner(ipProtocol: Int, sourceAddress: String, sourcePort: Int, destinationAddress: String, destinationPort: Int): ConnectionOwner =
    ConnectionOwner()
  override fun startDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {}
  override fun closeDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {}
  override fun getInterfaces(): NetworkInterfaceIterator = EmptyNetworkInterfaceIterator()
  override fun underNetworkExtension(): Boolean = false
  override fun includeAllNetworks(): Boolean = false
  override fun readWIFIState(): WIFIState? = null
  override fun localDNSTransport(): LocalDNSTransport? = null
  override fun clearDNSCache() {}
  override fun startNeighborMonitor(listener: NeighborUpdateListener?) {}
  override fun closeNeighborMonitor(listener: NeighborUpdateListener?) {}
  override fun registerMyInterface(name: String?) {}
  override fun usePlatformShell(): Boolean = false
  override fun checkPlatformShell() { error("Platform shell is not supported") }
  override fun openShellSession(user: PlatformUser?, command: String?, environ: StringIterator?, term: String?, rows: Int, cols: Int): ShellSession =
    error("Platform shell is not supported")
  override fun lookupUser(username: String?): PlatformUser = PlatformUser().apply {
    this.username = username ?: ""
    uid = android.os.Process.myUid()
    gid = android.os.Process.myUid()
    homeDir = vpn.filesDir.absolutePath
  }
  override fun lookupSFTPServer(): String = ""
  override fun readSystemSSHHostKey(): String = ""
  override fun tailscaleHostname(): String = "${Build.MANUFACTURER} ${Build.MODEL}"
  override fun usePlatformBridge(): Boolean = false
  override fun createBridge(options: BridgeOptions?): BridgeSession = error("Platform bridge is not supported")
  override fun usePlatformAutoRedirect(): Boolean = false
  override fun createAutoRedirect(options: ByteArray?, handler: AutoRedirectHandler?): AutoRedirectSession =
    error("Platform auto-redirect is not supported")

  private class EmptyNetworkInterfaceIterator : NetworkInterfaceIterator {
    override fun hasNext(): Boolean = false
    override fun next(): io.nekohasekai.libbox.NetworkInterface = error("No interface metadata available")
  }
}

class SingBoxCommandHandler(private val vpn: NexVpnService) : CommandServerHandler {
  override fun serviceStop() { vpn.stopSingBox() }
  override fun serviceReload() {}
  override fun getSystemProxyStatus(): SystemProxyStatus? = null
  override fun setSystemProxyEnabled(isEnabled: Boolean) {}
  override fun triggerNativeCrash() { Log.w("NEXVPN", "Native crash trigger ignored") }
  override fun writeDebugMessage(message: String?) { Log.d("NEXVPN-sing-box", message.orEmpty()) }
  override fun connectSSHAgent(): Int = -1
}
