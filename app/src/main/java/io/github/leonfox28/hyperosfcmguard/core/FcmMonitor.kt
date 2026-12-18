package io.github.leonfox28.hyperosfcmguard.core

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import io.github.leonfox28.hyperosfcmguard.data.FcmEndpointResult
import io.github.leonfox28.hyperosfcmguard.data.FcmProbeReport
import io.github.leonfox28.hyperosfcmguard.data.HijackCheckResult
import io.github.leonfox28.hyperosfcmguard.data.OverallFcmHealth
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.cert.X509Certificate
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

object FcmMonitor {

    private const val CONNECT_TIMEOUT_MS = 8000
    private const val SO_TIMEOUT_MS = 8000
    const val ACTION_MCS_HEARTBEAT = "com.google.android.intent.action.MCS_HEARTBEAT"

    /**
     * Broadcasts `MCS_HEARTBEAT` directly to Google Play Services, prompting `GcmService` to send
     * a live heartbeat ping on the active MCS/FCM TCP socket (which also exposes and recovers
     * zombie half-open sockets).
     */
    fun triggerGmsHeartbeat(context: Context): Result<Unit> =
        runCatching {
            val intent =
                Intent(ACTION_MCS_HEARTBEAT).apply {
                    setPackage(MilletGuardManager.GMS_PACKAGE)
                }
            context.sendBroadcast(intent)
        }

    private data class EndpointSpec(
        val host: String,
        val port: Int,
        val label: String,
        val isPrimary: Boolean,
    )

    private val ENDPOINTS =
        listOf(
            EndpointSpec("mtalk.google.com", 5228, "主推送端口 (5228)", true),
            EndpointSpec("mtalk.google.com", 5229, "备用端口 (5229)", false),
            EndpointSpec("mtalk.google.com", 5230, "备用端口 (5230)", false),
            EndpointSpec("mtalk.google.com", 443, "HTTPS 备用 (443)", false),
            EndpointSpec("alt1-mtalk.google.com", 5228, "备用集群 alt1 (5228)", false),
        )

    suspend fun runFullProbe(context: Context): FcmProbeReport =
        withContext(Dispatchers.IO) {
            val (netAvailable, netSummary, vpnActive) = inspectNetwork(context)
            val gmsProtected = MilletGuardManager.isGmsProtected(context)

            if (!netAvailable) {
                return@withContext FcmProbeReport(
                    timestampMs = System.currentTimeMillis(),
                    networkAvailable = false,
                    networkSummary = netSummary,
                    vpnActive = vpnActive,
                    endpoints = emptyList(),
                    hijackCheck =
                        HijackCheckResult(
                            checked = false,
                            suspectedHijack = false,
                            httpStatusLine = null,
                            serverHeader = null,
                            detail = "当前无可用网络连接",
                        ),
                    overallHealth = OverallFcmHealth.ERROR,
                    summaryText = "无网络连接，FCM 通道不可达",
                )
            }

            val (endpointResults, hijackResult) =
                coroutineScope {
                    val probeJobs =
                        ENDPOINTS.map { spec ->
                            async {
                                val first = probeEndpoint(spec)
                                if (!first.reachable && spec.isPrimary) {
                                    probeEndpoint(spec)
                                } else {
                                    first
                                }
                            }
                        }
                    val hijackJob = async { checkHttpHijack("mtalk.google.com") }
                    probeJobs.awaitAll() to hijackJob.await()
                }

            val (health, summary) =
                evaluateHealth(
                    endpoints = endpointResults,
                    hijackCheck = hijackResult,
                    gmsProtected = gmsProtected,
                )

            FcmProbeReport(
                timestampMs = System.currentTimeMillis(),
                networkAvailable = true,
                networkSummary = netSummary,
                vpnActive = vpnActive,
                endpoints = endpointResults,
                hijackCheck = hijackResult,
                overallHealth = health,
                summaryText = summary,
            )
        }

    internal fun evaluateHealth(
        endpoints: List<FcmEndpointResult>,
        hijackCheck: HijackCheckResult,
        gmsProtected: Boolean,
    ): Pair<OverallFcmHealth, String> {
        val healthyEndpoints = endpoints.filter { it.reachable && it.certValidGoogle }
        val reachableCount = healthyEndpoints.size
        val bestEndpoint =
            healthyEndpoints.firstOrNull { it.isPrimary }
                ?: healthyEndpoints.minByOrNull { it.latencyMs }

        return when {
            reachableCount == 0 && hijackCheck.suspectedHijack ->
                OverallFcmHealth.ERROR to
                    "检测到代理劫持（${hijackCheck.serverHeader ?: "异常响应"}），全部 FCM 端口不可达；请将谷歌 FCM 规则设为 DIRECT 或更换节点"
            reachableCount == 0 ->
                OverallFcmHealth.ERROR to "全部 FCM 端口不可达，请检查网络或代理设置"
            !gmsProtected ->
                OverallFcmHealth.WARNING to
                    "FCM 通道可用（${bestEndpoint!!.latencyMs}ms · $reachableCount/${endpoints.size}），但 GMS 未在白名单"
            reachableCount < endpoints.size ->
                OverallFcmHealth.HEALTHY to
                    "${bestEndpoint!!.host}:${bestEndpoint.port} · ${bestEndpoint.latencyMs}ms（$reachableCount/${endpoints.size} 端点可用）"
            else ->
                OverallFcmHealth.HEALTHY to
                    "${bestEndpoint!!.host}:${bestEndpoint.port} · ${bestEndpoint.latencyMs}ms（全部 ${endpoints.size} 端点可用）"
        }
    }

    private fun probeEndpoint(spec: EndpointSpec): FcmEndpointResult {
        val startNs = System.nanoTime()
        var resolvedIp: String? = null
        var fakeIp = false
        var rawSocket: Socket? = null
        var sslSocket: SSLSocket? = null
        return try {
            val addr = InetAddress.getByName(spec.host)
            resolvedIp = addr.hostAddress
            fakeIp = isFakeIpAddress(addr)

            rawSocket = Socket()
            rawSocket.soTimeout = SO_TIMEOUT_MS
            rawSocket.connect(InetSocketAddress(addr, spec.port), CONNECT_TIMEOUT_MS)

            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            sslSocket =
                factory.createSocket(rawSocket, spec.host, spec.port, true) as SSLSocket
            sslSocket.soTimeout = SO_TIMEOUT_MS
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                val params = sslSocket.sslParameters
                params.serverNames = listOf(SNIHostName(spec.host))
                sslSocket.sslParameters = params
            }
            sslSocket.startHandshake()

            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            val peerCert = sslSocket.session.peerCertificates.firstOrNull() as? X509Certificate
            val subject = peerCert?.subjectX500Principal?.name
            val issuer = peerCert?.issuerX500Principal?.name
            val validGoogle = verifyGoogleCertificate(peerCert, spec.host)

            FcmEndpointResult(
                host = spec.host,
                port = spec.port,
                label = spec.label,
                isPrimary = spec.isPrimary,
                reachable = true,
                latencyMs = elapsedMs,
                resolvedIp = resolvedIp,
                isFakeIp = fakeIp,
                certSubject = extractCommonName(subject),
                certIssuer = extractCommonName(issuer),
                certValidGoogle = validGoogle,
                errorMessage = if (validGoogle) null else "证书非 Google 签发，疑似代理劫持",
            )
        } catch (t: Throwable) {
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            val detail =
                when {
                    t.message?.contains("EOF", ignoreCase = true) == true ||
                        t.message?.contains("reset", ignoreCase = true) == true ||
                        t.message?.contains("closed", ignoreCase = true) == true ->
                        "连接被重置/中断（常见于节点劫持 5228 端口）"
                    t.message?.contains("timed out", ignoreCase = true) == true -> "连接超时"
                    t.message?.contains("Unable to resolve", ignoreCase = true) == true -> "DNS 解析失败"
                    else -> t.message ?: t.javaClass.simpleName
                }
            FcmEndpointResult(
                host = spec.host,
                port = spec.port,
                label = spec.label,
                isPrimary = spec.isPrimary,
                reachable = false,
                latencyMs = elapsedMs,
                resolvedIp = resolvedIp,
                isFakeIp = fakeIp,
                certSubject = null,
                certIssuer = null,
                certValidGoogle = false,
                errorMessage = detail,
            )
        } finally {
            runCatching { sslSocket?.close() }
            runCatching { rawSocket?.close() }
        }
    }

    /**
     * Checks whether a proxy/DNS unlock node hijacks `*.google.com` via a reverse proxy (e.g., nginx
     * returning 502 Bad Gateway on `mtalk.google.com:80`, which breaks native TLS on 5228-5230).
     */
    private fun checkHttpHijack(host: String): HijackCheckResult {
        var socket: Socket? = null
        return try {
            val addr = InetAddress.getByName(host)
            socket = Socket()
            socket.soTimeout = 3000
            socket.connect(InetSocketAddress(addr, 80), 3000)
            val request =
                "HEAD / HTTP/1.1\r\nHost: $host\r\nConnection: close\r\nUser-Agent: FcmGuardProbe/1.0\r\n\r\n"
            socket.getOutputStream().write(request.toByteArray(Charsets.US_ASCII))
            socket.getOutputStream().flush()

            val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
            val statusLine = reader.readLine()
            var serverHeader: String? = null
            var lineCount = 0
            while (lineCount < 25) {
                val line = reader.readLine() ?: break
                if (line.isBlank()) break
                if (line.startsWith("Server:", ignoreCase = true)) {
                    serverHeader = line.substringAfter(':').trim()
                }
                lineCount++
            }

            val lowerServer = serverHeader?.lowercase().orEmpty()
            val suspected =
                lowerServer.contains("nginx") ||
                    lowerServer.contains("openresty") ||
                    lowerServer.contains("caddy") ||
                    lowerServer.contains("haproxy") ||
                    (statusLine?.contains("502") == true && !lowerServer.contains("gws"))

            HijackCheckResult(
                checked = true,
                suspectedHijack = suspected,
                httpStatusLine = statusLine,
                serverHeader = serverHeader,
                detail =
                    if (suspected) {
                        "80 端口返回 ${statusLine ?: ""} / Server: ${serverHeader ?: "未知"}，疑似代理节点劫持了 Google 域名"
                    } else {
                        "未发现代理劫持特征"
                    },
            )
        } catch (_: Throwable) {
            // Native mtalk.google.com:80 normally closes/times out without nginx response — healthy!
            HijackCheckResult(
                checked = true,
                suspectedHijack = false,
                httpStatusLine = null,
                serverHeader = null,
                detail = "未发现代理劫持特征",
            )
        } finally {
            runCatching { socket?.close() }
        }
    }

    private fun verifyGoogleCertificate(cert: X509Certificate?, host: String): Boolean {
        if (cert == null) return false
        val subject = cert.subjectX500Principal?.name.orEmpty().lowercase()
        val issuer = cert.issuerX500Principal?.name.orEmpty().lowercase()
        val sanMatch =
            runCatching {
                cert.subjectAlternativeNames
                    ?.mapNotNull { it.getOrNull(1) as? String }
                    ?.any { san ->
                        val lower = san.lowercase()
                        lower == host.lowercase() ||
                            lower == "*.google.com" ||
                            lower.endsWith(".google.com")
                    } == true
            }
                .getOrDefault(false)
        val subjectMatch = subject.contains("google.com") || sanMatch
        val issuerMatch =
            issuer.contains("google") || issuer.contains("gts") || issuer.contains("wr2") || issuer.contains("we2")
        return subjectMatch && issuerMatch
    }

    private fun extractCommonName(dn: String?): String? {
        if (dn.isNullOrBlank()) return null
        return dn.split(',')
            .map { it.trim() }
            .firstOrNull { it.startsWith("CN=", ignoreCase = true) }
            ?.substringAfter('=')
            ?: dn
    }

    private fun isFakeIpAddress(addr: InetAddress): Boolean {
        if (addr !is Inet4Address) return false
        val bytes = addr.address
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        return b0 == 198 && (b1 == 18 || b1 == 19)
    }

    private fun inspectNetwork(context: Context): Triple<Boolean, String, Boolean> {
        val cm =
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return Triple(false, "无法获取网络状态", false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val active = cm.activeNetwork ?: return Triple(false, "未连接网络", false)
            val caps = cm.getNetworkCapabilities(active) ?: return Triple(false, "未连接网络", false)
            val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            val transports = mutableListOf<String>()
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) transports.add("Wi-Fi")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) transports.add("蜂窝网络")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) transports.add("以太网")
            val vpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            if (vpn) transports.add("VPN 代理")
            val summary = if (transports.isEmpty()) "在线" else transports.joinToString(" + ")
            return Triple(hasInternet, summary, vpn)
        }
        @Suppress("DEPRECATION")
        val info = cm.activeNetworkInfo
        @Suppress("DEPRECATION")
        val connected = info?.isConnected == true
        @Suppress("DEPRECATION")
        return Triple(connected, info?.typeName ?: if (connected) "在线" else "未连接网络", false)
    }
}
