package com.eventmanager.app.data.remote

import java.net.InetAddress
import java.net.ServerSocket
import kotlin.test.Test
import kotlin.test.assertFails

class DesktopOAuthLoopbackReceiverTest {
    private fun freePort(): Int = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }

    @Test
    fun aReceiverCancelledBeforeItStartsNeverOpensItsPort() {
        val port = freePort()
        val receiver = DesktopOAuthLoopbackReceiver(listOf(port))
        receiver.cancel()
        assertFails { receiver.start() }
        // The port is still free: nothing listens on it.
        ServerSocket(port, 1, InetAddress.getByName("127.0.0.1")).close()
    }
}
