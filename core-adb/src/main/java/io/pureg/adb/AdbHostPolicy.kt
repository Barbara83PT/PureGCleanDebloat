package io.pureg.adb

import java.net.Inet6Address
import java.net.InetAddress
import java.net.NetworkInterface

/**
 * Política de endereços permitidos pelo motor ADB:
 * - [LocalOnly]: restringe estritamente ao próprio dispositivo (usado pela versão TV).
 * - [PrivateLanOnly]: permite apenas redes locais privadas (RFC 1918, link-local, ULA IPv6 e loopback),
 *   bloqueando sempre endereços públicos/WAN (usado pela versão telemóvel).
 */
sealed interface AdbHostPolicy {

    fun isAllowed(host: String): Boolean {
        val trimmed = host.trim().removePrefix("[").removeSuffix("]")
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() || it.code < 0x20 }) {
            return false
        }
        // Parsing numérico puro de IPv4 (evita InetAddress.getByName / NetworkOnMainThreadException na UI)
        val ipv4 = parseNumericIpv4(trimmed)
        if (ipv4 != null) {
            return isAllowedAddress(ipv4)
        }
        // Parsing numérico de IPv6 literal (sem resolução DNS)
        val ipv6 = parseNumericIpv6(trimmed)
        if (ipv6 != null) {
            return isAllowedAddress(ipv6)
        }
        // Apenas recorre a InetAddress.getByName para hostnames literais (ex.: "localhost")
        if (trimmed.equals("localhost", ignoreCase = true)) {
            val loopback = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
            return isAllowedAddress(loopback)
        }
        val address = runCatching { InetAddress.getByName(trimmed) }.getOrNull() ?: return false
        return isAllowedAddress(address)
    }

    fun isAllowedAddress(
        address: InetAddress,
        localAddresses: Set<InetAddress>? = null,
    ): Boolean

    data object LocalOnly : AdbHostPolicy {
        override fun isAllowedAddress(
            address: InetAddress,
            localAddresses: Set<InetAddress>?,
        ): Boolean {
            if (address.isAnyLocalAddress || address.isMulticastAddress) return false
            if (address.isLoopbackAddress) return true
            if (localAddresses != null) {
                return address in localAddresses
            }
            return runCatching { NetworkInterface.getByInetAddress(address) != null }
                .getOrDefault(false)
        }
    }

    data object PrivateLanOnly : AdbHostPolicy {
        override fun isAllowedAddress(
            address: InetAddress,
            localAddresses: Set<InetAddress>?,
        ): Boolean {
            if (address.isAnyLocalAddress || address.isMulticastAddress) return false
            if (address.isLoopbackAddress) return true
            if (address.isSiteLocalAddress || address.isLinkLocalAddress) return true
            if (address is Inet6Address) {
                val bytes = address.address
                // IPv6 Unique Local Address (ULA): fc00::/7
                if (bytes.size == 16 && (bytes[0].toInt() and 0xFE) == 0xFC) {
                    return true
                }
            }
            return false
        }
    }

    companion object {
        fun parseNumericIpv4(host: String): InetAddress? {
            val parts = host.split('.')
            if (parts.size != 4) return null
            val bytes = ByteArray(4)
            for (i in 0 until 4) {
                val p = parts[i]
                if (p.isEmpty() || p.length > 3 || !p.all(Char::isDigit)) return null
                val value = p.toIntOrNull() ?: return null
                if (value !in 0..255) return null
                bytes[i] = value.toByte()
            }
            return runCatching { InetAddress.getByAddress(bytes) }.getOrNull()
        }

        private fun parseNumericIpv6(host: String): InetAddress? {
            if (':' !in host) return null
            val withoutZone = host.substringBefore('%')
            if (withoutZone.isEmpty()) return null
            if (!withoutZone.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' || it == ':' || it == '.' }) {
                return null
            }
            return runCatching {
                val expanded = expandIpv6Bytes(withoutZone) ?: return null
                InetAddress.getByAddress(expanded)
            }.getOrNull()
        }

        private fun expandIpv6Bytes(ip: String): ByteArray? {
            val doubleColonCount = ip.windowed(2).count { it == "::" }
            if (doubleColonCount > 1) return null
            val halves = ip.split("::")
            val headGroups = if (halves[0].isEmpty()) emptyList() else halves[0].split(':')
            val tailGroups = if (halves.size == 2 && halves[1].isNotEmpty()) halves[1].split(':') else emptyList()
            val missing = if (halves.size == 2) 8 - (headGroups.size + tailGroups.size) else 0
            if (missing < 0 || (halves.size == 1 && headGroups.size != 8)) return null
            val fullGroups = headGroups + List(missing) { "0" } + tailGroups
            if (fullGroups.size != 8) return null
            val bytes = ByteArray(16)
            for (i in 0 until 8) {
                val g = fullGroups[i]
                if (g.isEmpty() || g.length > 4) return null
                val v = g.toIntOrNull(16) ?: return null
                bytes[i * 2] = ((v ushr 8) and 0xFF).toByte()
                bytes[i * 2 + 1] = (v and 0xFF).toByte()
            }
            return bytes
        }
    }
}
