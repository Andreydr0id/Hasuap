package com.example.vpn

import android.content.Context
import android.net.ConnectivityManager
import android.net.DnsResolver
import android.net.IpPrefix
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.ProxyInfo
import android.net.VpnService
import android.os.Build
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.os.Process
import android.system.ErrnoException
import android.util.Base64
import com.example.core.LiveLogBuffer
import io.nekohasekai.libbox.ConnectionOwner
import io.nekohasekai.libbox.ExchangeContext
import io.nekohasekai.libbox.InterfaceUpdateListener
import io.nekohasekai.libbox.LocalDNSTransport
import io.nekohasekai.libbox.NetworkInterfaceIterator
import io.nekohasekai.libbox.Notification
import io.nekohasekai.libbox.PlatformInterface
import io.nekohasekai.libbox.RoutePrefixIterator
import io.nekohasekai.libbox.StringIterator
import io.nekohasekai.libbox.TunOptions
import io.nekohasekai.libbox.WIFIState
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.security.KeyStore
import java.security.cert.X509Certificate
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference
import io.nekohasekai.libbox.NetworkInterface as LibboxNetworkInterface

/**
 * Android implementation of sing-box `libbox.PlatformInterface`.
 * Bridges socket protection (`VpnService.protect`), TUN interface creation (`openTun`),
 * underlying physical network monitoring, system DNS transport, and CA certificates.
 */
class AndroidPlatformInterface(
    private val vpnService: VpnService,
    private val sessionLabelProvider: () -> String,
    private val fallbackMtuProvider: () -> Int,
    private val tunEnabledProvider: () -> Boolean = { true },
    private val discreetSessionProvider: () -> Boolean = { false },
    private val onTunOpened: (ParcelFileDescriptor) -> Unit
) : PlatformInterface {

    private val connectivityManager: ConnectivityManager? =
        vpnService.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val dnsExecutor = Executors.newCachedThreadPool()
    private val underlyingNetwork = AtomicReference<Network?>(null)

    @Volatile
    private var defaultNetworkCallback: ConnectivityManager.NetworkCallback? = null

    @Volatile
    private var monitorClosed: Boolean = true

    @Volatile
    private var cachedSystemCerts: List<String>? = null

    override fun usePlatformAutoDetectInterfaceControl(): Boolean = true

    override fun autoDetectInterfaceControl(fd: Int) {
        if (!tunEnabledProvider()) return
        runCatching {
            if (!vpnService.protect(fd)) {
                LiveLogBuffer.w("Platform", "VpnService.protect($fd) returned false")
            }
        }
    }

    override fun openTun(options: TunOptions): Int {
        val label = sessionLabelProvider().ifBlank { "Auto" }
        val sessionName = if (discreetSessionProvider()) "System Network" else "Hasuap ($label)"
        val mtu = options.mtu.takeIf { it in 1200..9000 } ?: fallbackMtuProvider()
        val builder = vpnService.Builder()
            .setSession(sessionName)
            .setMtu(mtu)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setMetered(false)
        }

        // IPv4 TUN addresses
        var hasIpv4Addr = false
        val inet4Addr = options.inet4Address
        while (inet4Addr != null && inet4Addr.hasNext()) {
            val p = inet4Addr.next()
            runCatching {
                builder.addAddress(p.address(), p.prefix())
                hasIpv4Addr = true
            }
        }
        if (!hasIpv4Addr) {
            builder.addAddress("172.19.0.1", 30)
        }

        // IPv6 TUN addresses
        var hasIpv6Addr = false
        val inet6Addr = options.inet6Address
        while (inet6Addr != null && inet6Addr.hasNext()) {
            val p = inet6Addr.next()
            runCatching {
                builder.addAddress(p.address(), p.prefix())
                hasIpv6Addr = true
            }
        }

        if (options.autoRoute) {
            val dnsAddr = runCatching { options.dnsServerAddress?.value }.getOrNull()
                ?.takeIf { it.isNotBlank() } ?: "172.19.0.2"
            runCatching { builder.addDnsServer(dnsAddr) }
                .onFailure { LiveLogBuffer.w("Platform", "addDnsServer($dnsAddr) failed: ${it.message}") }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                var addedV4 = false
                options.inet4RouteAddress?.let { iter ->
                    while (iter.hasNext()) {
                        val p = iter.next()
                        runCatching {
                            builder.addRoute(p.address(), p.prefix())
                            addedV4 = true
                        }.onFailure { err ->
                            LiveLogBuffer.w("Platform", "addRoute(${p.address()}/${p.prefix()}) failed: ${err.message}")
                        }
                    }
                }
                if (!addedV4) {
                    runCatching { builder.addRoute("0.0.0.0", 0) }
                }
                options.inet4RouteExcludeAddress?.let { iter ->
                    while (iter.hasNext()) {
                        val p = iter.next()
                        runCatching {
                            builder.excludeRoute(IpPrefix(InetAddress.getByName(p.address()), p.prefix()))
                        }
                    }
                }

                if (hasIpv6Addr) {
                    var addedV6 = false
                    options.inet6RouteAddress?.let { iter ->
                        while (iter.hasNext()) {
                            val p = iter.next()
                            runCatching {
                                builder.addRoute(p.address(), p.prefix())
                                addedV6 = true
                            }.onFailure { err ->
                                LiveLogBuffer.w("Platform", "addRoute6(${p.address()}/${p.prefix()}) failed: ${err.message}")
                            }
                        }
                    }
                    if (!addedV6) {
                        runCatching { builder.addRoute("::", 0) }
                    }
                    options.inet6RouteExcludeAddress?.let { iter ->
                        while (iter.hasNext()) {
                            val p = iter.next()
                            runCatching {
                                builder.excludeRoute(IpPrefix(InetAddress.getByName(p.address()), p.prefix()))
                            }
                        }
                    }
                }
            } else {
                val addedV4 = applyRouteIterator(builder, options.inet4RouteRange)
                if (!addedV4) {
                    runCatching { builder.addRoute("0.0.0.0", 0) }
                }
                if (hasIpv6Addr) {
                    val addedV6 = applyRouteIterator(builder, options.inet6RouteRange)
                    if (!addedV6) {
                        runCatching { builder.addRoute("::", 0) }
                    }
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && options.isHTTPProxyEnabled) {
                val host = options.httpProxyServer
                val port = options.httpProxyServerPort
                if (!host.isNullOrBlank() && port in 1..65535) {
                    val bypass = options.httpProxyBypassDomain.toList()
                    runCatching { builder.setHttpProxy(ProxyInfo.buildDirectProxy(host, port, bypass)) }
                }
            }

            // Per-app split tunneling (always keep our own UID outside TUN to prevent loops)
            val includePkgs = options.includePackage.toList()
                .filter { it.isNotBlank() && it != vpnService.packageName }
                .distinct()
            val excludePkgs = options.excludePackage.toList()
                .filter { it.isNotBlank() }
                .distinct()

            if (includePkgs.isNotEmpty()) {
                includePkgs.forEach { pkg ->
                    runCatching { builder.addAllowedApplication(pkg) }
                }
                LiveLogBuffer.d("Platform", "TUN split-tunnel ONLY (${includePkgs.size} apps)")
            } else {
                runCatching { builder.addDisallowedApplication(vpnService.packageName) }
                excludePkgs.forEach { pkg ->
                    if (pkg != vpnService.packageName) {
                        runCatching { builder.addDisallowedApplication(pkg) }
                    }
                }
                if (excludePkgs.isNotEmpty()) {
                    LiveLogBuffer.d("Platform", "TUN split-tunnel BYPASS (${excludePkgs.size} apps)")
                }
            }
        }

        // Bind VPN to current physical network when known so Android reports internet cleanly
        underlyingNetwork.get()?.let { net ->
            runCatching { builder.setUnderlyingNetworks(arrayOf(net)) }
        }

        val pfd = builder.establish()
            ?: error("android: VpnService.Builder.establish() returned null (VPN permission missing or revoked)")
        onTunOpened(pfd)
        LiveLogBuffer.i("Platform", "TUN established (fd=${pfd.fd}, mtu=$mtu, ipv6=$hasIpv6Addr, autoRoute=${options.autoRoute})")
        return pfd.fd
    }

    override fun startDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
        closeDefaultInterfaceMonitor(listener)
        monitorClosed = false

        // Emit current non-VPN network synchronously so sing-box knows the interface immediately
        findBestPhysicalNetwork()?.let { net ->
            publishNetworkUpdate(net, listener)
        }

        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (!monitorClosed) publishNetworkUpdate(network, listener)
            }

            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                if (!monitorClosed) publishNetworkUpdate(network, listener, linkProperties)
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                if (!monitorClosed && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) {
                    publishNetworkUpdate(network, listener, caps = caps)
                }
            }

            override fun onLost(network: Network) {
                if (monitorClosed) return
                if (underlyingNetwork.get() == network) {
                    val replacement = findBestPhysicalNetwork(exclude = network)
                    if (replacement != null) {
                        publishNetworkUpdate(replacement, listener)
                    } else {
                        underlyingNetwork.set(null)
                        runCatching { vpnService.setUnderlyingNetworks(null) }
                        if (!monitorClosed) {
                            runCatching { listener.updateDefaultInterface("", -1, false, false) }
                        }
                    }
                }
            }
        }

        defaultNetworkCallback = callback
        runCatching {
            connectivityManager?.registerNetworkCallback(request, callback)
        }.onFailure { err ->
            LiveLogBuffer.w("Platform", "registerNetworkCallback failed: ${err.message}")
        }
    }

    override fun closeDefaultInterfaceMonitor(listener: InterfaceUpdateListener?) {
        monitorClosed = true
        val cb = defaultNetworkCallback
        defaultNetworkCallback = null
        if (cb != null) {
            runCatching { connectivityManager?.unregisterNetworkCallback(cb) }
        }
    }

    override fun getInterfaces(): NetworkInterfaceIterator {
        val networkByIface = mutableMapOf<String, Pair<LinkProperties, NetworkCapabilities?>>()
        val cm = connectivityManager
        if (cm != null) {
            runCatching {
                @Suppress("DEPRECATION")
                cm.allNetworks.forEach { net ->
                    val lp = cm.getLinkProperties(net) ?: return@forEach
                    val name = lp.interfaceName ?: return@forEach
                    val caps = cm.getNetworkCapabilities(net)
                    networkByIface[name] = lp to caps
                }
            }
        }

        val result = mutableListOf<LibboxNetworkInterface>()
        runCatching {
            val sysIfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching
            while (sysIfaces.hasMoreElements()) {
                val nif = sysIfaces.nextElement()
                val name = nif.name ?: continue
                if (!runCatching { nif.isUp }.getOrDefault(false)) continue

                val netInfo = networkByIface[name]
                val lp = netInfo?.first
                val caps = netInfo?.second

                val addresses = mutableListOf<String>()
                lp?.linkAddresses?.forEach { la ->
                    val host = la.address?.hostAddress?.substringBefore('%') ?: return@forEach
                    addresses.add("$host/${la.prefixLength}")
                }
                if (addresses.isEmpty()) {
                    nif.interfaceAddresses?.forEach { ia ->
                        val host = ia.address?.hostAddress?.substringBefore('%') ?: return@forEach
                        val prefix = ia.networkPrefixLength.toInt().let { p ->
                            if (p >= 0) p else if (ia.address is Inet6Address) 128 else 32
                        }
                        addresses.add("$host/$prefix")
                    }
                }
                if (addresses.isEmpty()) continue

                val dnsServers = lp?.dnsServers
                    ?.mapNotNull { it.hostAddress?.substringBefore('%') }
                    ?: emptyList()

                var flags = 0
                if (runCatching { nif.isUp }.getOrDefault(false)) flags = flags or (1 shl 0) or (1 shl 5)
                if (runCatching { nif.isLoopback }.getOrDefault(false)) flags = flags or (1 shl 2)
                if (runCatching { nif.isPointToPoint }.getOrDefault(false)) flags = flags or (1 shl 3)
                if (runCatching { nif.supportsMulticast() }.getOrDefault(false)) flags = flags or (1 shl 4)

                val ifaceType = when {
                    caps == null -> INTERFACE_TYPE_OTHER
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> INTERFACE_TYPE_WIFI
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> INTERFACE_TYPE_CELLULAR
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> INTERFACE_TYPE_ETHERNET
                    else -> INTERFACE_TYPE_OTHER
                }
                val metered = caps?.let {
                    !it.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                } ?: false

                result.add(
                    LibboxNetworkInterface().apply {
                        setName(name)
                        setIndex(nif.index)
                        setMTU(runCatching { nif.mtu }.getOrDefault(1500).coerceAtLeast(1280))
                        setType(ifaceType)
                        setFlags(flags)
                        setMetered(metered)
                        setAddresses(ListStringIterator(addresses))
                        setDNSServer(ListStringIterator(dnsServers))
                    }
                )
            }
        }.onFailure { err ->
            LiveLogBuffer.w("Platform", "getInterfaces error: ${err.message}")
        }
        return ListNetworkInterfaceIterator(result)
    }

    override fun localDNSTransport(): LocalDNSTransport = object : LocalDNSTransport {
        override fun raw(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

        override fun exchange(ctx: ExchangeContext, message: ByteArray) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || dnsExecutor.isShutdown) {
                runCatching { ctx.errnoCode(1) }
                return
            }
            val signal = CancellationSignal()
            runCatching { ctx.onCancel { signal.cancel() } }
            val net = underlyingNetwork.get() ?: findBestPhysicalNetwork()
            try {
                DnsResolver.getInstance().rawQuery(
                    net,
                    message,
                    DnsResolver.FLAG_EMPTY,
                    dnsExecutor,
                    signal,
                    object : DnsResolver.Callback<ByteArray> {
                        override fun onAnswer(answer: ByteArray, rcode: Int) {
                            runCatching { ctx.rawSuccess(answer) }
                        }

                        override fun onError(error: DnsResolver.DnsException) {
                            val errno = (error.cause as? ErrnoException)?.errno ?: 1
                            runCatching { ctx.errnoCode(errno) }
                        }
                    }
                )
            } catch (e: Throwable) {
                LiveLogBuffer.w("LocalDNS", "rawQuery error: ${e.message}")
                runCatching { ctx.errnoCode(1) }
            }
        }

        override fun lookup(ctx: ExchangeContext, network: String, domain: String) {
            if (dnsExecutor.isShutdown) {
                runCatching { ctx.errorCode(3) }
                return
            }
            runCatching {
                dnsExecutor.execute {
                    try {
                        val net = underlyingNetwork.get() ?: findBestPhysicalNetwork()
                        val all = if (net != null) net.getAllByName(domain) else InetAddress.getAllByName(domain)
                        val filtered = when (network.lowercase()) {
                            "ip4" -> all.filterIsInstance<Inet4Address>()
                            "ip6" -> all.filterIsInstance<Inet6Address>()
                            else -> all.toList()
                        }
                        val joined = filtered.mapNotNull { it.hostAddress }.joinToString("\n")
                        runCatching { ctx.success(joined) }
                    } catch (_: Throwable) {
                        runCatching { ctx.errorCode(3) }
                    }
                }
            }.onFailure {
                runCatching { ctx.errorCode(3) }
            }
        }
    }

    override fun findConnectionOwner(
        ipProtocol: Int,
        sourceAddress: String,
        sourcePort: Int,
        destinationAddress: String,
        destinationPort: Int
    ): ConnectionOwner {
        val owner = ConnectionOwner()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val cm = connectivityManager ?: return owner
            runCatching {
                val uid = cm.getConnectionOwnerUid(
                    ipProtocol,
                    InetSocketAddress(sourceAddress, sourcePort),
                    InetSocketAddress(destinationAddress, destinationPort)
                )
                if (uid != Process.INVALID_UID) {
                    owner.userId = uid
                    vpnService.packageManager.getPackagesForUid(uid)?.firstOrNull()?.let { pkg ->
                        owner.androidPackageName = pkg
                    }
                }
            }
        }
        return owner
    }

    override fun underNetworkExtension(): Boolean = false

    override fun includeAllNetworks(): Boolean = false

    override fun useProcFS(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q

    override fun clearDNSCache() = Unit

    override fun readWIFIState(): WIFIState? = null

    override fun systemCertificates(): StringIterator {
        val certs = cachedSystemCerts ?: loadAndroidSystemCerts().also { cachedSystemCerts = it }
        return ListStringIterator(certs)
    }

    override fun sendNotification(notification: Notification) {
        runCatching {
            val title = notification.title.orEmpty()
            val body = notification.body.orEmpty()
            LiveLogBuffer.i("sing-box", listOf(title, body).filter { it.isNotBlank() }.joinToString(": "))
        }
    }

    fun shutdown() {
        closeDefaultInterfaceMonitor(null)
        runCatching { dnsExecutor.shutdownNow() }
    }

    private fun findBestPhysicalNetwork(exclude: Network? = null): Network? {
        val cm = connectivityManager ?: return null
        return runCatching {
            val active = cm.activeNetwork
            if (active != null && active != exclude) {
                val caps = cm.getNetworkCapabilities(active)
                if (caps != null &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                ) {
                    return@runCatching active
                }
            }
            @Suppress("DEPRECATION")
            cm.allNetworks.firstOrNull { net ->
                if (net == exclude) return@firstOrNull false
                val caps = cm.getNetworkCapabilities(net) ?: return@firstOrNull false
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            }
        }.getOrNull()
    }

    private fun publishNetworkUpdate(
        network: Network,
        listener: InterfaceUpdateListener,
        linkProperties: LinkProperties? = null,
        caps: NetworkCapabilities? = null
    ) {
        if (monitorClosed) return
        val cm = connectivityManager ?: return
        runCatching {
            if (monitorClosed) return
            val resolvedCaps = caps ?: cm.getNetworkCapabilities(network)
            if (resolvedCaps != null && !resolvedCaps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) {
                return
            }
            val lp = linkProperties ?: cm.getLinkProperties(network) ?: return
            val ifaceName = lp.interfaceName?.takeIf { it.isNotBlank() } ?: return
            val ifaceIndex = runCatching { NetworkInterface.getByName(ifaceName)?.index ?: -1 }
                .getOrDefault(-1)
            val isExpensive = resolvedCaps?.let {
                !it.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
            } ?: false

            val changed = underlyingNetwork.getAndSet(network) != network
            runCatching { vpnService.setUnderlyingNetworks(arrayOf(network)) }
            if (!monitorClosed) {
                listener.updateDefaultInterface(ifaceName, ifaceIndex, isExpensive, false)
            }
            if (changed) {
                LiveLogBuffer.d("Platform", "Underlying network -> $ifaceName (idx=$ifaceIndex, metered=$isExpensive)")
            }
        }.onFailure { err ->
            LiveLogBuffer.w("Platform", "publishNetworkUpdate failed: ${err.message}")
        }
    }

    private fun applyRouteIterator(builder: VpnService.Builder, iter: RoutePrefixIterator?): Boolean {
        if (iter == null) return false
        var added = false
        while (iter.hasNext()) {
            val p = iter.next()
            runCatching {
                builder.addRoute(p.address(), p.prefix())
                added = true
            }.onFailure { err ->
                LiveLogBuffer.w("Platform", "addRouteRange(${p.address()}/${p.prefix()}) failed: ${err.message}")
            }
        }
        return added
    }

    private fun loadAndroidSystemCerts(): List<String> = runCatching {
        val ks = KeyStore.getInstance("AndroidCAStore").apply { load(null) }
        val aliases = ks.aliases()
        val pemList = mutableListOf<String>()
        while (aliases.hasMoreElements()) {
            val cert = ks.getCertificate(aliases.nextElement()) as? X509Certificate ?: continue
            val b64 = Base64.encodeToString(cert.encoded, Base64.NO_WRAP)
            pemList.add("-----BEGIN CERTIFICATE-----\n$b64\n-----END CERTIFICATE-----")
        }
        pemList
    }.getOrDefault(emptyList())

    private fun StringIterator?.toList(): List<String> {
        if (this == null) return emptyList()
        val out = mutableListOf<String>()
        while (hasNext()) out.add(next())
        return out
    }

    private class ListStringIterator(private val items: List<String>) : StringIterator {
        private var index = 0
        override fun hasNext(): Boolean = index < items.size
        override fun len(): Int = items.size
        override fun next(): String = if (index < items.size) items[index++] else ""
    }

    private class ListNetworkInterfaceIterator(
        private val items: List<LibboxNetworkInterface>
    ) : NetworkInterfaceIterator {
        private var index = 0
        override fun hasNext(): Boolean = index < items.size
        override fun next(): LibboxNetworkInterface =
            if (index < items.size) items[index++] else LibboxNetworkInterface()
    }

    companion object {
        private const val INTERFACE_TYPE_WIFI = 0
        private const val INTERFACE_TYPE_CELLULAR = 1
        private const val INTERFACE_TYPE_ETHERNET = 2
        private const val INTERFACE_TYPE_OTHER = 3
    }
}
