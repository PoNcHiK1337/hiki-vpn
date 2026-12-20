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
import com.hiki.vpn.diagnostics.DiagnosticsLog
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
                val cleanServer = InterfaceAddressFormatter.sanitizeHost(server) ?: continue
                runCatching { builder.addDnsServer(InetAddress.getByName(cleanServer)) }
                    .onFailure { DiagnosticsLog.warn(TAG, "addDnsServer failed", it) }
            }
        }

        for (pkg in options.getIncludePackage().toList()) {
            runCatching { builder.addAllowedApplication(pkg) }
                .onFailure { DiagnosticsLog.warn(TAG, "addAllowedApplication failed", it) }
        }
        for (pkg in options.getExcludePackage().toList()) {
            runCatching { builder.addDisallowedApplication(pkg) }
                .onFailure { DiagnosticsLog.warn(TAG, "addDisallowedApplication failed", it) }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setMetered(false)
        }

        val pfd = try {
            builder.establish()
        } catch (t: Throwable) {
            DiagnosticsLog.error(TAG, "VpnService.Builder.establish() threw", t)
            throw t
        } ?: run {
            val error = IllegalStateException("VpnService.establish() вернул null (VPN не разрешён?)")
            DiagnosticsLog.error(TAG, "VpnService.Builder.establish() returned null", error)
            throw error
        }

        closeTun()
        tunFd = pfd
        DiagnosticsLog.info(TAG, "TUN established: fd=${pfd.fd}, mtu=$mtu")
        return pfd.fd
    }

    private fun addRoutes(builder: VpnService.Builder, prefixes: List<RoutePrefix>) {
        for (prefix in prefixes) {
            val address = InterfaceAddressFormatter.sanitizeHost(prefix.address()) ?: continue
            val prefixLength = prefix.prefix()
            val maxPrefix = if (address.contains(':')) 128 else 32
            if (prefixLength !in 0..maxPrefix) continue
            runCatching { builder.addRoute(address, prefixLength) }
                .onFailure { DiagnosticsLog.warn(TAG, "addRoute failed", it) }
        }
    }

    /** Закрывать fd разрешено только после остановки движка. */
    fun closeTun() {
        val fd = tunFd ?: return
        tunFd = null
        runCatching { fd.close() }.onFailure { DiagnosticsLog.warn(TAG, "close TUN failed", it) }
    }

    /** Полное освобождение ресурсов моста после остановки или ошибки запуска. */
    fun release() {
        closeTun()
        closeDefaultInterfaceMonitor(null)
    }

    // --------------------------------------------------------- protect / net

    override fun usePlatformAutoDetectInterfaceControl(): Boolean = true

    override fun autoDetectInterfaceControl(fd: Int) {
        val ok = runCatching { vpnService.protect(fd) }.getOrElse { error ->
            DiagnosticsLog.error(TAG, "protect(fd=$fd) threw", error)
            false
        }
        if (!ok) {
            DiagnosticsLog.warn(TAG, "protect(fd=$fd) returned false")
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
                    .onFailure { DiagnosticsLog.warn(TAG, "updateDefaultInterface(lost) failed", it) }
            }
        }

        networkCallback = callback
        runCatching { cm.registerDefaultNetworkCallback(callback) }
            .onFailure {
                networkCallback = null
                DiagnosticsLog.error(TAG, "registerDefaultNetworkCallback failed", it)
            }
    }

    private fun notifyInterface(network: Network, listener: InterfaceUpdateListener) {
        val cm = connectivityManager ?: return
        val linkProperties = cm.getLinkProperties(network) ?: return
        val name = linkProperties.interfaceName ?: return
        val index = runCatching { AndroidNetworkInterface.getByName(name)?.index ?: -1 }
            .getOrDefault(-1)
        val caps = cm.getNetworkCapabilities(network)
        val expensive = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)?.not() ?: false
        val constrained = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED)?.not() ?: false
        runCatching { listener.updateDefaultInterface(name, index, expensive, constrained) }
            .onFailure { DiagnosticsLog.warn(TAG, "updateDefaultInterface failed", it) }
    }

    override fun closeDefaultInterfaceMonitor(listener: InterfaceUpdateListener?) {
        val callback = networkCallback ?: return
        networkCallback = null
        runCatching { connectivityManager?.unregisterNetworkCallback(callback) }
            .onFailure { DiagnosticsLog.warn(TAG, "unregisterNetworkCallback failed", it) }
    }

    override fun getInterfaces(): NetworkInterfaceIterator {
        val list = ArrayList<LibboxNetworkInterface>()
        val seenNames = HashSet<String>()
        val cm = connectivityManager
        if (cm != null) {
            val activeNetworks = runCatching { cm.allNetworks }.getOrNull()
            val allInterfaces = systemInterfaces()
            if (activeNetworks != null && allInterfaces.isNotEmpty()) {
                for (network in activeNetworks) {
                    val linkProperties = runCatching { cm.getLinkProperties(network) }.getOrNull() ?: continue
                    val caps = runCatching { cm.getNetworkCapabilities(network) }.getOrNull() ?: continue
                    val name = linkProperties.interfaceName ?: continue
                    if (!seenNames.add(name)) continue
                    val ni = allInterfaces.firstOrNull { it.name == name } ?: continue
                    val entry = runCatching { buildActiveInterface(ni, linkProperties, caps) }.getOrNull() ?: continue
                    list.add(entry)
                }
            }
        }

        // Резервный путь: некоторые прошивки не отдают active networks через
        // ConnectivityManager. Возвращаем системные интерфейсы, но с такими же
        // безопасно отформатированными адресами (без IPv6 zone-id).
        if (list.isEmpty()) {
            for (ni in systemInterfaces()) {
                if (ni.name in seenNames) continue
                val entry = runCatching { buildFallbackInterface(ni) }.getOrNull() ?: continue
                seenNames.add(ni.name)
                list.add(entry)
            }
        }

        return object : NetworkInterfaceIterator {
            private var position = 0
            override fun hasNext(): Boolean = position < list.size
            override fun next(): LibboxNetworkInterface = list[position++]
        }
    }

    private fun systemInterfaces(): List<AndroidNetworkInterface> {
        val result = ArrayList<AndroidNetworkInterface>()
        val enumeration = runCatching { AndroidNetworkInterface.getNetworkInterfaces() }.getOrNull() ?: return result
        while (enumeration.hasMoreElements()) {
            val ni = runCatching { enumeration.nextElement() }.getOrNull() ?: continue
            result.add(ni)
        }
        return result
    }

    private fun buildActiveInterface(
        ni: AndroidNetworkInterface,
        linkProperties: LinkProperties,
        caps: NetworkCapabilities,
    ): LibboxNetworkInterface {
        val entry = LibboxNetworkInterface()
        entry.setIndex(ni.index)
        entry.setName(ni.name)
        entry.setMTU(runCatching { ni.mtu }.getOrDefault(1500).takeIf { it > 0 } ?: 1500)
        entry.setMetered(!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED))

        entry.setType(
            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> Libbox.InterfaceTypeWIFI
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> Libbox.InterfaceTypeCellular
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> Libbox.InterfaceTypeEthernet
                else -> Libbox.InterfaceTypeOther
            },
        )

        var flags = 0
        if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
            flags = flags or OsConstants.IFF_UP or OsConstants.IFF_RUNNING
        }
        if (runCatching { ni.isLoopback }.getOrDefault(false)) {
            flags = flags or OsConstants.IFF_LOOPBACK
        }
        if (runCatching { ni.isPointToPoint }.getOrDefault(false)) {
            flags = flags or OsConstants.IFF_POINTOPOINT
        }
        if (runCatching { ni.supportsMulticast() }.getOrDefault(false)) {
            flags = flags or OsConstants.IFF_MULTICAST
        }
        entry.setFlags(flags)

        entry.setAddresses(ListStringIterator(formattedPrefixes(ni)))
        entry.setDNSServer(
            ListStringIterator(
                linkProperties.dnsServers.mapNotNull { InterfaceAddressFormatter.sanitizeHost(it.hostAddress) },
            ),
        )
        entry.setGateway(
            ListStringIterator(
                linkProperties.routes
                    .filter { it.destination?.prefixLength == 0 }
                    .mapNotNull { it.gateway }
                    .filterNot { it.isAnyLocalAddress }
                    .mapNotNull { InterfaceAddressFormatter.sanitizeHost(it.hostAddress) },
            ),
        )
        return entry
    }

    private fun buildFallbackInterface(ni: AndroidNetworkInterface): LibboxNetworkInterface {
        val entry = LibboxNetworkInterface()
        entry.setIndex(ni.index)
        entry.setName(ni.name)
        entry.setMTU(runCatching { ni.mtu }.getOrDefault(1500).takeIf { it > 0 } ?: 1500)
        entry.setMetered(false)
        entry.setType(interfaceType(ni.name))

        var flags = 0
        if (runCatching { ni.isUp }.getOrDefault(false)) {
            flags = flags or OsConstants.IFF_UP or OsConstants.IFF_RUNNING
        }
        if (runCatching { ni.isLoopback }.getOrDefault(false)) {
            flags = flags or OsConstants.IFF_LOOPBACK
        }
        if (runCatching { ni.isPointToPoint }.getOrDefault(false)) {
            flags = flags or OsConstants.IFF_POINTOPOINT
        }
        if (runCatching { ni.supportsMulticast() }.getOrDefault(false)) {
            flags = flags or OsConstants.IFF_MULTICAST
        }
        entry.setFlags(flags)

        entry.setAddresses(ListStringIterator(formattedPrefixes(ni)))
        entry.setDNSServer(ListStringIterator(emptyList()))
        entry.setGateway(ListStringIterator(emptyList()))
        return entry
    }

    /**
     * Возвращает только префиксы, которые гарантированно примет Go netip.MustParsePrefix:
     * без IPv6 zone-id ("%wlan0"/"%3") и с допустимой длиной префикса.
     */
    private fun formattedPrefixes(ni: AndroidNetworkInterface): List<String> {
        val result = ArrayList<String>()
        val interfaceAddresses = runCatching { ni.interfaceAddresses }.getOrNull() ?: return result
        for (interfaceAddress in interfaceAddresses) {
            if (interfaceAddress == null) continue
            val host = runCatching { interfaceAddress.address?.hostAddress }.getOrNull() ?: continue
            val prefixLength = runCatching { interfaceAddress.networkPrefixLength.toInt() }.getOrNull() ?: continue
            val formatted = InterfaceAddressFormatter.formatPrefix(host, prefixLength) ?: continue
            result.add(formatted)
        }
        return result
    }

    private fun interfaceType(name: String): Int = when {
        name.startsWith("wlan") -> Libbox.InterfaceTypeWIFI
        name.startsWith("rmnet") || name.startsWith("ccmni") || name.startsWith("pdp") ->
            Libbox.InterfaceTypeCellular
        name.startsWith("eth") -> Libbox.InterfaceTypeEthernet
        else -> Libbox.InterfaceTypeOther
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
