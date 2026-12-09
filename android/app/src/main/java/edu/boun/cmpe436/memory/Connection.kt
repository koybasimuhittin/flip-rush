package edu.boun.cmpe436.memory

import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

// TCP link to the server: a sender thread writes queued commands, a reader thread passes server lines on.
class Connection(
    private val host: String,
    private val port: Int,
    private val onLine: (String) -> Unit,
    private val onClosed: (String) -> Unit,
) {
    private val queue = LinkedBlockingQueue<String>()
    private var socket: Socket? = null
    private var closed = false

    init {
        thread(name = "net-sender", isDaemon = true) { senderLoop() }
    }

    // Called from the UI thread: only queues the line (no network on the UI thread).
    fun send(line: String) {
        queue.put(line)
    }

    fun close() {
        markClosed()
        queue.put(STOP)
        closeSocket()
    }

    private fun senderLoop() {
        val s = Socket()
        try {
            s.connect(InetSocketAddress(host, port), 4000)
            s.tcpNoDelay = true
        } catch (e: Exception) {
            fail("Cannot reach server $host:$port")
            return
        }
        synchronized(this) { socket = s }
        if (isClosed()) {
            closeSocket()
            return
        }
        thread(name = "net-reader", isDaemon = true) { readerLoop(s) }
        try {
            val out = s.getOutputStream().bufferedWriter(Charsets.UTF_8)
            while (true) {
                // Nothing to send for a while: tell the server this phone is still here.
                val line = queue.poll(PING_SECONDS, TimeUnit.SECONDS) ?: "PING"
                if (line == STOP) break
                out.write(line)
                out.write("\n")
                out.flush()
            }
        } catch (e: Exception) {
            fail("Connection lost")
        }
    }

    private fun readerLoop(s: Socket) {
        try {
            val input = s.getInputStream().bufferedReader(Charsets.UTF_8)
            while (true) {
                val line = input.readLine() ?: break
                onLine(line)
            }
            fail("Server closed the connection")
        } catch (e: Exception) {
            fail("Connection lost")
        }
    }

    private fun fail(reason: String) {
        if (markClosed()) {
            queue.put(STOP)
            closeSocket()
            onClosed(reason)
        }
    }

    @Synchronized
    private fun markClosed(): Boolean {
        if (closed) return false
        closed = true
        return true
    }

    @Synchronized
    private fun isClosed() = closed

    private fun closeSocket() {
        val s = synchronized(this) { socket }
        try {
            s?.close()
        } catch (e: Exception) {
        }
    }

    companion object {
        private const val STOP = "\u0000stop"
        private const val PING_SECONDS = 5L
    }
}
