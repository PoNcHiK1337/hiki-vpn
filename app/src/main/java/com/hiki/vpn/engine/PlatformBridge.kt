package com.hiki.vpn.engine

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.Process
import android.system.OsConstants
import android.util.Log
import com.hiki.libbox.BridgeOptions
import com.hiki.libbox.BridgeSession
import com.hiki.libbox.ConnectionOwner
import com.hiki.libbox.InterfaceUpdateListener
import com.hiki.libbox.Libbox
import com.hiki.libbox.LocalDNSTransport
import com.hiki.libbox.NeighborUpdateListener
import com.hiki.libbox.Notification
import com.hiki.libbox.PlatformInterface
import com.hiki.libbox.PlatformUser
import com.hiki.libbox.RoutePrefix
import com.hiki.libbox.RoutePrefixIterator
import com.hiki.libbox.ShellSession
import com.hiki.libbox.StringIterator
import com.hiki.libbox.TunOptions
import com.hiki.libbox.WIFIState
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface as AndroidNetworkInterface
import com.hiki.libbox.NetworkInterface as LibboxNetworkInterface
import com.hiki.libbox.NetworkInterfaceIterator

/**
 * Мост между libbox (Go) и Android VpnService.
 *
 * Ключевые обязанности:
 *  - openTun(): создать TUN через VpnService.Builder и вернуть fd в Go (fd не закрывать);
 *  - autoDetectInterfaceControl(): protect(fd) для исходящих сокетов sing-box,
 *    иначе трафик движка уйдёт обратно в туннель (петля);
 *  - мониторинг default network для корректного выбора интерфейса.
 */
class PlatformBridge(
    private val context: Context,
    private val vpnService: VpnService,
) : PlatformInterface {

    private val connectivityManager: ConnectivityManager? =
        context.getSystemService(ConnectivityManager::class.java)

    @Volatile
    private var tunFd: ParcelFileDescriptor? = null

    @Volatile
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    @Volatile
    private var myInterface: String = ""

    // ---------------------------------------------------------------- TUN

    override fun openTun(options: TunOptions?): Int {
        requireNotNull(options) { "TunOptions == null" }
        val builder = vpnService.Builder()
        builder.setSession("HIKI VPN")

        val mtu = options.getMTU().takeIf { it > 0 } ?: 9000
        builder.setMtu(mtu)

        val v4 = options.getInet4Address().toList()
        val v6 = options.getInet6Address().toList()
        for (prefix in v4) {
            builder.addAddress(prefix.address(), prefix.prefix())
        }
        for (prefix in v6) {
            builder.addAddress(prefix.address(), prefix.prefix())
        }

        if (options.getAutoRoute()) {
            builder.addRoute("0.0.0.0", 0)
            builder.addRoute("::", 0)
        } else {
            addRoutes(builder, options.getInet4RouteAddress().toList())
            addRoutes(builder, options.getInet6RouteAddress().toList())
        }

        // DNS-адреса TUN (при dns_mode=hijack именно они уходят в Builder).
        val dnsMode = options.getDNSMode()?.value
        if (dnsMode == "hijack" || dnsMode == "native") {
            for (server in options.getDNSServerAddress().toList()) {
                runCatching { builder.addDnsServer(InetAddress.getByName(server)) }
                    .onFailure { Log.w(TAG, "addDnsServer($server) failed", it) }
            }
        }

        for (pkg in options.getIncludePackage().toList()) {
            runCatching { builder.addAllowedApplication(pkg) }
                .onFailure { Log.w(TAG, "addAllowedApplication($pkg) failed", it) }
        }
        for (pkg in options.getExcludePackage().toList()) {
            runCatching { builder.addDisallowedApplication(pkg) }
                .onFailure { Log.w(TAG, "addDisallowedApplication($pkg) failed", it) }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setMetered(false)
        }

        val pfd = builder.establish()
            ?: throw IllegalStateException("VpnService.establish() вернул null (VPN не разрешён?)")

        closeTun()
        tunFd = pfd
        Log.i(TAG, "TUN established: fd=${pfd.fd}, mtu=$mtu")
        return pfd.fd
    }

    private fun addRoutes(builder: VpnService.Builder, prefixes: List<RoutePrefix>) {
        for (prefix in prefixes) {
            runCatching { builder.addRoute(prefix.address(), prefix.prefix()) }
                .onFailure { Log.w(TAG, "addRoute(${prefix.address()}/${prefix.prefix()}) failed", it) }
        }
    }

    /** Закрывать fd разрешено только после остановки движка. */
    fun closeTun() {
        val fd = tunFd ?: return
        tunFd = null
        runCatching { fd.close() }.onFailure { Log.w(TAG, "close TUN failed", it) }
    }

    // --------------------------------------------------------- protect / net

    override fun usePlatformAutoDetectInterfaceControl(): Boolean = true

    override fun autoDetectInterfaceControl(fd: Int) {
        val ok = vpnService.protect(fd)
        if (!ok) {
            Log.w(TAG, "protect(fd=$fd) returned false")
        }
    }

    override fun startDefaultInterfaceMonitor(listener: InterfaceUpdateListener?) {
        if (listener == null) return
        val cm = connectivityManager ?: return
        closeDefaultInterfaceMonitor(listener)

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                notifyInterface(network, listener)
            }

            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                notifyInterface(network, listener)
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                notifyInterface(network, listener)
            }

            override fun onLost(network: Network) {
                runCatching { listener.updateDefaultInterface("", -1, false, false) }
            }
        }

        runCatching { cm.registerDefaultNetworkCallback(callback) }
            .onFailure { Log.w(TAG, "registerDefaultNetworkCallback failed", it) }
        networkCallback = callback
    }

    private fun notifyInterface(network: Network, listener: InterfaceUpdateListener) {
        val cm = connectivityManager ?: return
        val linkProperties = cm.getLinkProperties(network) ?: return
        val name = linkProperties.interfaceName ?: return
        val index = runCatching { AndroidNetworkInterface.getByName(name)?.index ?: -1 }
            .getOrDefault(-1)
        val caps = cm.getNetworkCapabilities(network)
        val expensive = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)?.not() ?: false
        val constrained = false
        runCatching { listener.updateDefaultInterface(name, index, expensive, constrained) }
            .onFailure { Log.w(TAG, "updateDefaultInterface failed", it) }
    }

    override fun closeDefaultInterfaceMonitor(listener: InterfaceUpdateListener?) {
        val callback = networkCallback ?: return
        networkCallback = null
        runCatching { connectivityManager?.unregisterNetworkCallback(callback) }
            .onFailure { Log.w(TAG, "unregisterNetworkCallback failed", it) }
    }

    override fun getInterfaces(): NetworkInterfaceIterator {
        val list = ArrayList<LibboxNetworkInterface>()
        val all = runCatching { AndroidNetworkInterface.getNetworkInterfaces() }.getOrNull()
        if (all != null) {
            for (ni in all) {
                val entry = runCatching { buildInterface(ni) }.getOrNull() ?: continue
                list.add(entry)
            }
        }
        return object : NetworkInterfaceIterator {
            private var position = 0
            override fun hasNext(): Boolean = position < list.size
            override fun next(): LibboxNetworkInterface = list[position++]
        }
    }

    private fun buildInterface(ni: AndroidNetworkInterface): LibboxNetworkInterface {
        val entry = LibboxNetworkInterface()
        entry.setIndex(ni.index)
        entry.setName(ni.name)
        entry.setMTU(runCatching { ni.mtu }.getOrDefault(1500))
        entry.setMetered(false)
        entry.setType(interfaceType(ni.name))

        var flags = 0
        if (runCatching { ni.isUp }.getOrDefault(false)) {
            flags = flags or OsConstants.IFF_UP
        }
        if (runCatching { ni.isLoopback }.getOrDefault(false)) {
            flags = flags or OsConstants.IFF_LOOPBACK
        }
        if (runCatching { ni.isPointToPoint }.getOrDefault(false)) {
            flags = flags or OsConstants.IFF_POINTOPOINT
        }
        entry.setFlags(flags)

        val addresses = ArrayList<String>()
        val interfaceAddresses = ni.interfaceAddresses
        if (interfaceAddresses != null) {
            for (address in interfaceAddresses) {
                val host = address?.address?.hostAddress ?: continue
                addresses.add("$host/${address.networkPrefixLength}")
            }
        }
        entry.setAddresses(ListStringIterator(addresses))
        entry.setDNSServer(ListStringIterator(emptyList()))
        entry.setGateway(ListStringIterator(emptyList()))
        return entry
    }

    private fun interfaceType(name: String): Int = when {
        name.startsWith("wlan") -> 0 // InterfaceTypeWIFI
        name.startsWith("rmnet") || name.startsWith("ccmni") || name.startsWith("pdp") -> 1 // cellular
        name.startsWith("eth") -> 2 // ethernet
        else -> 3 // other
    }

    override fun registerMyInterface(name: String?) {
        myInterface = name ?: ""
    }

    // ------------------------------------------------------------- no-ops

    override fun findConnectionOwner(
        ipProtocol: Int,
        sourceAddress: String?,
        sourcePort: Int,
        destinationAddress: String?,
        destinationPort: Int,
    ): ConnectionOwner {
        val source = sourceAddress ?: throw IllegalArgumentException("sourceAddress == null")
        val destination = destinationAddress ?: throw IllegalArgumentException("destinationAddress == null")

        var uid = Process.INVALID_UID
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            uid = runCatching {
                connectivityManager?.getConnectionOwnerUid(
                    ipProtocol,
                    InetSocketAddress(source, sourcePort),
                    InetSocketAddress(destination, destinationPort),
                ) ?: Process.INVALID_UID
            }.getOrDefault(Process.INVALID_UID)
        }

        if (uid == Process.INVALID_UID) {
            // Fallback: /proc-поиск внутри libbox (как в SFA для API < 29).
            val fallback = runCatching {
                Libbox.findConnectionOwner(
                    ipProtocol,
                    source,
                    sourcePort,
                    destination,
                    destinationPort,
                )
            }.getOrNull()
            if (fallback != null) return fallback
            throw IllegalStateException("connection owner not found")
        }

        val owner = ConnectionOwner()
        owner.setUserId(uid)
        owner.setUserName(runCatching { context.packageManager.getNameForUid(uid) }.getOrNull() ?: "")
        owner.setProcessPath("")
        return owner
    }

    override fun sendNotification(notification: Notification?) = Unit

    override fun cancelNotification(identifier: String?, typeID: Int) = Unit

    override fun clearDNSCache() = Unit

    override fun startNeighborMonitor(listener: NeighborUpdateListener?) = Unit

    override fun closeNeighborMonitor(listener: NeighborUpdateListener?) = Unit

    override fun localDNSTransport(): LocalDNSTransport? = null

    override fun readWIFIState(): WIFIState? = null

    override fun underNetworkExtension(): Boolean = false

    override fun underAppStore(): Boolean = false

    override fun includeAllNetworks(): Boolean = false

    override fun usePlatformShell(): Boolean = false

    override fun checkPlatformShell() = Unit

    override fun openShellSession(
        user: PlatformUser?,
        command: String?,
        environ: StringIterator?,
        term: String?,
        rows: Int,
        cols: Int,
    ): ShellSession = throw UnsupportedOperationException("shell session не поддерживается")

    override fun lookupUser(username: String?): PlatformUser? = null

    override fun lookupSFTPServer(): String? = null

    override fun readSystemSSHHostKey(): String? = null

    override fun tailscaleHostname(): String = ""

    override fun usePlatformBridge(): Boolean = false

    override fun createBridge(options: BridgeOptions?): BridgeSession =
        throw UnsupportedOperationException("bridge не поддерживается")

    companion object {
        private const val TAG = "HikiPlatform"
    }
}

/** Простой StringIterator для gomobile-структур. */
internal class ListStringIterator(private val items: List<String>) : StringIterator {
    private var position = 0

    override fun hasNext(): Boolean = position < items.size

    override fun len(): Int = items.size - position

    override fun next(): String = items[position++]
}

internal fun StringIterator.toList(): List<String> {
    val result = ArrayList<String>()
    while (hasNext()) {
        result.add(next())
    }
    return result
}

internal fun RoutePrefixIterator.toList(): List<RoutePrefix> {
    val result = ArrayList<RoutePrefix>()
    while (hasNext()) {
        result.add(next())
    }
    return result
}
