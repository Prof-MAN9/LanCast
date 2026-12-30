package com.example.castor

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log
import com.example.model.ReceiverDevice
import com.example.model.ReceiverType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URI
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

data class DlnaPositionInfo(
    val positionSeconds: Long,
    val durationSeconds: Long,
)

/**
 * Real local-network SSDP/UPnP MediaRenderer discovery and SOAP AVTransport/RenderingControl
 * casting engine with CDATA-safe XML parsing and deterministic device IDs.
 */
class DlnaDiscoveryManager(private val context: Context) {

    private val tag = "DlnaDiscovery"
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    suspend fun scanLanDevices(timeoutMs: Int = 3500): List<ReceiverDevice> = withContext(Dispatchers.IO) {
        val discoveredLocations = linkedSetOf<String>()
        val wifiMgr = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val multicastLock = wifiMgr?.createMulticastLock("LanCastSsdpLock")?.apply {
            setReferenceCounted(false)
            try {
                acquire()
            } catch (_: Exception) {
            }
        }

        val searchTargets = listOf(
            "urn:schemas-upnp-org:device:MediaRenderer:1",
            "urn:schemas-upnp-org:service:AVTransport:1",
            "ssdp:all",
        )

        var socket: DatagramSocket? = null
        try {
            socket = DatagramSocket()
            socket.soTimeout = 600
            val multicastAddr = InetAddress.getByName("239.255.255.250")

            for (st in searchTargets) {
                val msg = buildString {
                    append("M-SEARCH * HTTP/1.1\r\n")
                    append("HOST: 239.255.255.250:1900\r\n")
                    append("MAN: \"ssdp:discover\"\r\n")
                    append("MX: 2\r\n")
                    append("ST: $st\r\n\r\n")
                }.toByteArray(StandardCharsets.US_ASCII)
                try {
                    socket.send(DatagramPacket(msg, msg.size, multicastAddr, 1900))
                } catch (e: Exception) {
                    Log.w(tag, "SSDP send failed for $st: ${e.message}")
                }
            }

            val buf = ByteArray(4096)
            val deadline = System.currentTimeMillis() + timeoutMs
            while (System.currentTimeMillis() < deadline) {
                val packet = DatagramPacket(buf, buf.size)
                try {
                    socket.receive(packet)
                    val response = String(packet.data, 0, packet.length, StandardCharsets.UTF_8)
                    val loc = extractHeader(response, "LOCATION") ?: continue
                    discoveredLocations.add(loc)
                } catch (_: SocketTimeoutException) {
                } catch (_: Exception) {
                    break
                }
            }
        } catch (e: Exception) {
            Log.w(tag, "SSDP scan error: ${e.message}")
        } finally {
            try {
                socket?.close()
            } catch (_: Exception) {
            }
            try {
                if (multicastLock?.isHeld == true) multicastLock.release()
            } catch (_: Exception) {
            }
        }

        val locations = discoveredLocations.take(24)
        val sem = Semaphore(8)
        val fetched = coroutineScope {
            locations.map { location ->
                async(Dispatchers.IO) {
                    sem.withPermit { fetchDeviceDescription(location) }
                }
            }.awaitAll()
        }
        val devices = mutableListOf<ReceiverDevice>()
        val seenIds = mutableSetOf<String>()
        for (device in fetched) {
            if (device != null && seenIds.add(device.id)) {
                devices.add(device)
            }
        }
        devices.sortedBy { it.name.lowercase(Locale.US) }
    }

    private fun fetchDeviceDescription(locationUrl: String): ReceiverDevice? {
        return try {
            val req = Request.Builder().url(locationUrl).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val xml = resp.body?.string().orEmpty()
                if (xml.isBlank()) return null

                val hasAvTransport = xml.contains("AVTransport", ignoreCase = true)
                val isRenderer = xml.contains("MediaRenderer", ignoreCase = true)
                if (!hasAvTransport && !isRenderer) return null

                val friendlyName = extractXmlTag(xml, "friendlyName") ?: return null
                val manufacturer = extractXmlTag(xml, "manufacturer").orEmpty()
                val modelName = extractXmlTag(xml, "modelName").orEmpty()
                val udn = extractXmlTag(xml, "UDN") ?: locationUrl

                val uri = URI(locationUrl)
                val ip = uri.host ?: return null
                val port = if (uri.port > 0) uri.port else 80

                val avControl = extractServiceControlUrl(xml, "AVTransport", locationUrl)
                val rcControl = extractServiceControlUrl(xml, "RenderingControl", locationUrl)

                ReceiverDevice(
                    id = "dlna_${stableShortId(udn)}",
                    name = friendlyName,
                    ip = ip,
                    port = port,
                    type = ReceiverType.DLNA_UPNP,
                    manufacturer = manufacturer,
                    model = modelName,
                    avTransportUrl = avControl,
                    renderingControlUrl = rcControl,
                    isOnline = true,
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun castToDlnaDevice(
        device: ReceiverDevice,
        streamUrl: String,
        title: String,
        contentType: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val controlUrl = device.avTransportUrl
            ?: return@withContext Result.failure(
                IllegalStateException("${device.name} has no UPnP AVTransport control endpoint. Use /watch in the TV browser instead."),
            )

        val escapedUrl = escapeXml(streamUrl)
        val escapedTitle = escapeXml(title.ifBlank { "LanCast Stream" })
        val escapedMime = escapeXml(contentType.ifBlank { "video/mp4" })
        val metadata = escapeXml(
            """<DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/"><item id="0" parentID="-1" restricted="1"><dc:title>$escapedTitle</dc:title><upnp:class>object.item.videoItem</upnp:class><res protocolInfo="http-get:*:$escapedMime:*">$escapedUrl</res></item></DIDL-Lite>""",
        )

        val setUriBody = """
            <u:SetAVTransportURI xmlns:u="urn:schemas-upnp-org:service:AVTransport:1">
                <InstanceID>0</InstanceID>
                <CurrentURI>$escapedUrl</CurrentURI>
                <CurrentURIMetaData>$metadata</CurrentURIMetaData>
            </u:SetAVTransportURI>
        """.trimIndent()

        val setRes = sendSoap(
            url = controlUrl,
            serviceType = "urn:schemas-upnp-org:service:AVTransport:1",
            action = "SetAVTransportURI",
            bodyXml = setUriBody,
        )
        if (setRes.isFailure) return@withContext setRes.map { }

        playDlna(device)
    }

    suspend fun playDlna(device: ReceiverDevice): Result<Unit> = withContext(Dispatchers.IO) {
        val url = device.avTransportUrl ?: return@withContext Result.failure(IllegalStateException("No AVTransport URL"))
        sendSoap(
            url = url,
            serviceType = "urn:schemas-upnp-org:service:AVTransport:1",
            action = "Play",
            bodyXml = """<u:Play xmlns:u="urn:schemas-upnp-org:service:AVTransport:1"><InstanceID>0</InstanceID><Speed>1</Speed></u:Play>""",
        ).map { }
    }

    suspend fun pauseDlna(device: ReceiverDevice): Result<Unit> = withContext(Dispatchers.IO) {
        val url = device.avTransportUrl ?: return@withContext Result.failure(IllegalStateException("No AVTransport URL"))
        sendSoap(
            url = url,
            serviceType = "urn:schemas-upnp-org:service:AVTransport:1",
            action = "Pause",
            bodyXml = """<u:Pause xmlns:u="urn:schemas-upnp-org:service:AVTransport:1"><InstanceID>0</InstanceID></u:Pause>""",
        ).map { }
    }

    suspend fun stopDlna(device: ReceiverDevice): Result<Unit> = withContext(Dispatchers.IO) {
        val url = device.avTransportUrl ?: return@withContext Result.failure(IllegalStateException("No AVTransport URL"))
        sendSoap(
            url = url,
            serviceType = "urn:schemas-upnp-org:service:AVTransport:1",
            action = "Stop",
            bodyXml = """<u:Stop xmlns:u="urn:schemas-upnp-org:service:AVTransport:1"><InstanceID>0</InstanceID></u:Stop>""",
        ).map { }
    }

    suspend fun seekDlna(device: ReceiverDevice, positionSeconds: Long): Result<Unit> = withContext(Dispatchers.IO) {
        val url = device.avTransportUrl ?: return@withContext Result.failure(IllegalStateException("No AVTransport URL"))
        val hrs = positionSeconds / 3600
        val mins = (positionSeconds % 3600) / 60
        val secs = positionSeconds % 60
        val target = String.format(Locale.US, "%02d:%02d:%02d", hrs, mins, secs)
        sendSoap(
            url = url,
            serviceType = "urn:schemas-upnp-org:service:AVTransport:1",
            action = "Seek",
            bodyXml = """<u:Seek xmlns:u="urn:schemas-upnp-org:service:AVTransport:1"><InstanceID>0</InstanceID><Unit>REL_TIME</Unit><Target>$target</Target></u:Seek>""",
        ).map { }
    }

    suspend fun setVolumeDlna(device: ReceiverDevice, volume01: Float): Result<Unit> = withContext(Dispatchers.IO) {
        val url = device.renderingControlUrl ?: return@withContext Result.failure(IllegalStateException("No RenderingControl URL"))
        val volInt = (volume01.coerceIn(0f, 1f) * 100f).toInt()
        sendSoap(
            url = url,
            serviceType = "urn:schemas-upnp-org:service:RenderingControl:1",
            action = "SetVolume",
            bodyXml = """<u:SetVolume xmlns:u="urn:schemas-upnp-org:service:RenderingControl:1"><InstanceID>0</InstanceID><Channel>Master</Channel><DesiredVolume>$volInt</DesiredVolume></u:SetVolume>""",
        ).map { }
    }

    suspend fun getPositionDlna(device: ReceiverDevice): DlnaPositionInfo? = withContext(Dispatchers.IO) {
        val url = device.avTransportUrl ?: return@withContext null
        val resp = sendSoap(
            url = url,
            serviceType = "urn:schemas-upnp-org:service:AVTransport:1",
            action = "GetPositionInfo",
            bodyXml = """<u:GetPositionInfo xmlns:u="urn:schemas-upnp-org:service:AVTransport:1"><InstanceID>0</InstanceID></u:GetPositionInfo>""",
        ).getOrNull() ?: return@withContext null
        val relTime = extractXmlTag(resp, "RelTime") ?: return@withContext null
        val dur = extractXmlTag(resp, "TrackDuration") ?: return@withContext null
        DlnaPositionInfo(
            positionSeconds = parseHms(relTime),
            durationSeconds = parseHms(dur),
        )
    }

    private fun sendSoap(
        url: String,
        serviceType: String,
        action: String,
        bodyXml: String,
    ): Result<String> {
        return try {
            val envelope = """
                <?xml version="1.0" encoding="utf-8"?>
                <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
                    <s:Body>$bodyXml</s:Body>
                </s:Envelope>
            """.trimIndent()
            val req = Request.Builder()
                .url(url)
                .header("SOAPAction", "\"$serviceType#$action\"")
                .post(envelope.toRequestBody("text/xml; charset=\"utf-8\"".toMediaType()))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val txt = resp.body?.string().orEmpty()
                if (resp.isSuccessful) Result.success(txt)
                else Result.failure(IllegalStateException("TV returned HTTP ${resp.code} for $action"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun extractHeader(raw: String, name: String): String? {
        return raw.lines()
            .firstOrNull { it.startsWith("$name:", ignoreCase = true) }
            ?.substringAfter(':')
            ?.trim()
    }

    private fun extractXmlTag(xml: String, tag: String): String? {
        val m = Regex("""<$tag[^>]*>(.*?)</$tag>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(xml)
        val raw = m?.groupValues?.get(1)?.trim() ?: return null
        val withoutCdata = raw
            .removePrefix("<![CDATA[")
            .removeSuffix("]]>")
            .trim()
        return unescapeXml(withoutCdata)
    }

    private fun extractServiceControlUrl(xml: String, serviceKeyword: String, locationUrl: String): String? {
        val blocks = Regex("""<service[^>]*>(.*?)</service>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .findAll(xml)
        for (b in blocks) {
            val content = b.groupValues[1]
            if (content.contains(serviceKeyword, ignoreCase = true)) {
                val ctrl = extractXmlTag(content, "controlURL") ?: continue
                return try {
                    URI(locationUrl).resolve(ctrl).toString()
                } catch (_: Exception) {
                    null
                }
            }
        }
        return null
    }

    private fun stableShortId(input: String): String {
        return try {
            val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(StandardCharsets.UTF_8))
            bytes.take(6).joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            input.hashCode().toUInt().toString(16)
        }
    }

    private fun parseHms(hms: String): Long {
        val parts = hms.trim().split(":")
        if (parts.size != 3) return 0L
        val h = parts[0].toLongOrNull() ?: 0L
        val m = parts[1].toLongOrNull() ?: 0L
        val s = parts[2].substringBefore('.').toLongOrNull() ?: 0L
        return h * 3600L + m * 60L + s
    }

    private fun escapeXml(s: String): String =
        s.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

    private fun unescapeXml(s: String): String =
        s.replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
}
