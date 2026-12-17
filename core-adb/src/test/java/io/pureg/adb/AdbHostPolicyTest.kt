package io.pureg.adb

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class AdbHostPolicyTest {

    @Test
    fun `LocalOnly aceita apenas loopback ou enderecos locais`() {
        val localIp = InetAddress.getByName("192.168.1.10")
        val otherLanIp = InetAddress.getByName("192.168.1.50")
        val publicIp = InetAddress.getByName("8.8.8.8")

        assertTrue(AdbHostPolicy.LocalOnly.isAllowedAddress(InetAddress.getByName("127.0.0.1")))
        assertTrue(AdbHostPolicy.LocalOnly.isAllowedAddress(InetAddress.getByName("::1")))
        assertTrue(AdbHostPolicy.LocalOnly.isAllowedAddress(localIp, localAddresses = setOf(localIp)))

        assertFalse(AdbHostPolicy.LocalOnly.isAllowedAddress(otherLanIp, localAddresses = setOf(localIp)))
        assertFalse(AdbHostPolicy.LocalOnly.isAllowedAddress(publicIp, localAddresses = setOf(localIp)))
        assertFalse(AdbHostPolicy.LocalOnly.isAllowed(""))
    }

    @Test
    fun `PrivateLanOnly aceita redes privadas RFC 1918, link-local, ULA e loopback e rejeita WAN`() {
        val allowed = listOf(
            "127.0.0.1",
            "::1",
            "192.168.1.50",
            "10.0.0.10",
            "172.16.5.4",
            "172.31.255.1",
            "169.254.1.2",
            "fc00::1",
            "fd12:3456:789a::1",
            "fe80::1",
        )
        for (ip in allowed) {
            assertTrue("Deveria aceitar $ip", AdbHostPolicy.PrivateLanOnly.isAllowed(ip))
        }

        val rejected = listOf(
            "",
            "   ",
            "0.0.0.0",
            "224.0.0.251",
            "8.8.8.8",
            "1.1.1.1",
            "172.15.0.1",
            "172.32.0.1",
            "192.169.0.1",
            "203.0.113.10",
            "2001:4860:4860::8888",
        )
        for (ip in rejected) {
            assertFalse("Deveria rejeitar $ip", AdbHostPolicy.PrivateLanOnly.isAllowed(ip))
        }
    }
}
