package com.multiapp.data.net

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

/** "Zugriff vom PC" and the WLAN-Übertragung only talk to devices in the local network. Pure JVM. */
object LocalNet {
    /** Private (10/8, 172.16/12, 192.168/16), link-local, loopback or IPv6 unique-local (fc00::/7) addresses. */
    fun isLocal(a: InetAddress?): Boolean {
        if (a == null) return false
        if (a.isLoopbackAddress || a.isLinkLocalAddress || a.isSiteLocalAddress) return true
        val b = a.address
        if (a is Inet6Address) {
            if ((b[0].toInt() and 0xFE) == 0xFC) return true // fc00::/7
            // IPv4-mapped ::ffff:a.b.c.d
            if (b.size == 16 && (0 until 10).all { b[it].toInt() == 0 } && b[10].toInt() == -1 && b[11].toInt() == -1)
                return isLocal(InetAddress.getByAddress(b.copyOfRange(12, 16)))
        }
        return false
    }

    /** Does [host] (name or address) lie in the local network? Asks the network: not on the main thread. */
    fun isLocalHost(host: String?): Boolean = host != null &&
        runCatching { InetAddress.getAllByName(host.removeSurrounding("[", "]")).let { l -> l.isNotEmpty() && l.all(::isLocal) } }.getOrDefault(false)

    /** Is [a] an IPv4 address the phone can show as its local address? */
    fun isLocalV4(a: InetAddress?) = a is Inet4Address && !a.isLoopbackAddress && (a.isSiteLocalAddress || a.isLinkLocalAddress)
}
