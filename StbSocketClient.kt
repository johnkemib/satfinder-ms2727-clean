package com.gmscreen.satfinderpro

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.net.Socket

/**
 * Handles TCP/IP socket communication with Sunplus / G-MScreen Set-Top Boxes (STB).
 * Default port for many G-MScreen decoders is 20000.
 */
class StbSocketClient(
    var host: String = "192.168.1.100",
    var port: Int = 20000
) {
    private var socket: Socket? = null
    private var output: OutputStream? = null

    suspend fun connect(): Boolean = withContext(Dispatchers.IO) {
        try {
            socket?.close()
            socket = Socket(host, port).apply { soTimeout = 3000 }
            output = socket?.getOutputStream()
            true
        } catch (e: Exception) {
            false
        }
    }

    suspend fun sendKeyCommand(keyCode: String): Boolean = withContext(Dispatchers.IO) {
        try {
            output?.write(keyCode.toByteArray())
            output?.flush()
            true
        } catch (e: Exception) {
            false
        }
    }

    fun disconnect() {
        try {
            socket?.close()
        } catch (_: Exception) {}
        socket = null
        output = null
    }
}
