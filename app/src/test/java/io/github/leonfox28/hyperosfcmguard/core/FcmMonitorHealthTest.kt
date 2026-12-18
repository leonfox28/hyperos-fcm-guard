package io.github.leonfox28.hyperosfcmguard.core

import io.github.leonfox28.hyperosfcmguard.data.FcmEndpointResult
import io.github.leonfox28.hyperosfcmguard.data.HijackCheckResult
import io.github.leonfox28.hyperosfcmguard.data.OverallFcmHealth
import org.junit.Assert.assertEquals
import org.junit.Test

class FcmMonitorHealthTest {

    private val noHijack = HijackCheckResult(true, false, null, null, null)

    private fun ep(host: String, port: Int, primary: Boolean, ok: Boolean, latency: Long = 100L) =
        FcmEndpointResult(
            host = host,
            port = port,
            label = "$host:$port",
            isPrimary = primary,
            reachable = ok,
            latencyMs = latency,
            resolvedIp = "198.18.0.1",
            isFakeIp = true,
            certSubject = if (ok) "*.google.com" else null,
            certIssuer = if (ok) "WR2" else null,
            certValidGoogle = ok,
            errorMessage = if (ok) null else "连接超时",
        )

    @Test
    fun backupEndpointReachable_isHealthyWithoutAlarm() {
        val endpoints =
            listOf(
                ep("mtalk.google.com", 5228, primary = true, ok = false),
                ep("mtalk.google.com", 5229, primary = false, ok = false),
                ep("alt1-mtalk.google.com", 5228, primary = false, ok = true, latency = 320L),
            )
        val (health, _) = FcmMonitor.evaluateHealth(endpoints, noHijack, gmsProtected = true)
        assertEquals(OverallFcmHealth.HEALTHY, health)
    }

    @Test
    fun allEndpointsUnreachable_returnsError() {
        val endpoints =
            listOf(
                ep("mtalk.google.com", 5228, primary = true, ok = false),
                ep("alt1-mtalk.google.com", 5228, primary = false, ok = false),
            )
        val (health, _) = FcmMonitor.evaluateHealth(endpoints, noHijack, gmsProtected = true)
        assertEquals(OverallFcmHealth.ERROR, health)
    }

    @Test
    fun reachableButGmsUnprotected_returnsWarning() {
        val endpoints = listOf(ep("alt1-mtalk.google.com", 5228, primary = false, ok = true))
        val (health, _) = FcmMonitor.evaluateHealth(endpoints, noHijack, gmsProtected = false)
        assertEquals(OverallFcmHealth.WARNING, health)
    }
}
