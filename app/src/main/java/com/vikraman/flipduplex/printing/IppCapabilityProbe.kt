package com.vikraman.flipduplex.printing

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.Inet6Address
import java.net.InetAddress

data class IppProbeResult(
    val httpStatus: Int,
    val ippStatus: Int,
    val attributes: Map<String, List<String>>
)

object IppCapabilityProbe {
    suspend fun probe(host: String, port: Int, resource: String): IppProbeResult = withContext(Dispatchers.IO) {
        require(host.isNotBlank()) { "Enter the printer IP address or host name." }
        require(host.none { it.isWhitespace() || it in "/?#@" }) { "Enter only a printer IP address or host name." }
        require(port in 1..65535) { "Port must be between 1 and 65535." }
        require(
            resource.startsWith("/") &&
                !resource.contains("..") &&
                !resource.contains('?') &&
                !resource.contains('#') &&
                resource.none { it.isWhitespace() }
        ) { "Enter a valid IPP resource path beginning with /." }
        val lookupHost = host.removePrefix("[").removeSuffix("]")
        val addresses = try {
            InetAddress.getAllByName(lookupHost)
        } catch (_: Exception) {
            throw IllegalArgumentException("Could not resolve this printer on the local network.")
        }
        val isLocalAddress = addresses.isNotEmpty() && addresses.all { address ->
            address.isSiteLocalAddress || address.isLinkLocalAddress || address.isLoopbackAddress ||
                (address is Inet6Address && (address.address[0].toInt() and 0xfe) == 0xfc)
        }
        require(isLocalAddress) { "For safety, the IPP check is limited to printers on a private or local network." }
        val urlHost = if (lookupHost.contains(':')) "[$lookupHost]" else lookupHost
        val printerUri = "ipp://$urlHost:$port$resource"
        val body = buildRequest(printerUri)
        val connection = (URL("http://$urlHost:$port$resource").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 5000
            readTimeout = 8000
            doOutput = true
            setRequestProperty("Content-Type", "application/ipp")
            setRequestProperty("Accept", "application/ipp")
            setFixedLengthStreamingMode(body.size)
        }
        try {
            connection.outputStream.use { it.write(body) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.use { it.readBytes() } ?: byteArrayOf()
            if (status !in 200..299) throw IllegalStateException("Printer returned HTTP $status. Check the IPP path and port.")
            if (response.size < 8) throw IllegalStateException("The device responded, but did not return a valid IPP response.")
            val majorVersion = response[0].toInt() and 0xff
            if (majorVersion !in 1..2) throw IllegalStateException("Unsupported IPP response version.")
            val ippStatus = ((response[2].toInt() and 0xff) shl 8) or (response[3].toInt() and 0xff)
            IppProbeResult(status, ippStatus, parseAttributes(response))
        } finally {
            connection.disconnect()
        }
    }

    private fun buildRequest(uri: String): ByteArray {
        val out = ByteArrayOutputStream()
        fun byte(value: Int) { out.write(value and 0xff) }
        fun short(value: Int) { byte(value shr 8); byte(value) }
        fun attr(tag: Int, name: String, value: String) {
            val n = name.toByteArray(Charsets.UTF_8)
            val v = value.toByteArray(Charsets.UTF_8)
            byte(tag); short(n.size); out.write(n); short(v.size); out.write(v)
        }
        byte(2); byte(0); short(0x000b); out.write(byteArrayOf(0, 0, 0, 1))
        byte(0x01)
        attr(0x47, "attributes-charset", "utf-8")
        attr(0x48, "attributes-natural-language", "en")
        attr(0x45, "printer-uri", uri)
        listOf("printer-name", "printer-state", "printer-state-reasons", "document-format-supported",
            "media-supported", "printer-resolution-supported", "sides-supported",
            "print-color-mode-supported", "copies-supported", "urf-supported",
            "pwg-raster-document-type-supported").forEachIndexed { index, requestedAttribute ->
            // IPP multi-valued attributes repeat the value with an empty name after the first item.
            attr(0x44, if (index == 0) "requested-attributes" else "", requestedAttribute)
        }
        byte(0x03)
        return out.toByteArray()
    }

    private fun parseAttributes(bytes: ByteArray): Map<String, List<String>> {
        val result = linkedMapOf<String, MutableList<String>>()
        var i = 8
        var currentName = ""
        while (i < bytes.size) {
            val tag = bytes[i++].toInt() and 0xff
            if (tag == 0x03) break
            if (tag <= 0x0f) continue
            if (i + 2 > bytes.size) break
            val nameLength = u16(bytes, i); i += 2
            if (i + nameLength + 2 > bytes.size) break
            if (nameLength > 0) currentName = String(bytes, i, nameLength, Charsets.UTF_8)
            i += nameLength
            val valueLength = u16(bytes, i); i += 2
            if (i + valueLength > bytes.size) break
            val raw = bytes.copyOfRange(i, i + valueLength); i += valueLength
            if (currentName.isNotBlank()) {
                val value = when (tag) {
                    0x21, 0x23, 0x35 -> if (raw.size >= 4) java.nio.ByteBuffer.wrap(raw).int.toString() else raw.joinToString("") { "%02x".format(it) }
                    else -> String(raw, Charsets.UTF_8).ifBlank { raw.joinToString("") { "%02x".format(it) } }
                }
                result.getOrPut(currentName) { mutableListOf() }.add(value)
            }
        }
        return result
    }

    private fun u16(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xff) shl 8) or (bytes[offset + 1].toInt() and 0xff)
}
