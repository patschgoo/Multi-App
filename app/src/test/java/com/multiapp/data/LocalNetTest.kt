package com.multiapp.data

import com.multiapp.data.net.LocalNet
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class LocalNetTest {
    private fun ip(s: String) = InetAddress.getByName(s)

    @Test fun homeNetworksAreLocal() {
        listOf("192.168.1.20", "10.0.0.5", "172.16.3.4", "172.31.255.1", "169.254.10.1", "127.0.0.1", "fe80::1", "fd12:3456::1", "::1")
            .forEach { assertTrue(it, LocalNet.isLocal(ip(it))) }
    }

    @Test fun internetAndCarrierAddressesAreNot() {
        listOf("8.8.8.8", "100.64.1.1", "172.32.0.1", "2a00:1450:4001::200e", "11.0.0.1")
            .forEach { assertFalse(it, LocalNet.isLocal(ip(it))) }
    }
}
