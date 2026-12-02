package edu.boun.cmpe436.memory

import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.LinkedBlockingQueue
import kotlin.concurrent.thread

// TCP connection to the game server, one text line per message.
//
// Two threads, the same idea as the server:
//   sender thread: connects, then writes queued commands one by one
//   reader thread: reads server lines and hands them to onLine
// Android does not allow network calls on the UI thread, so the UI only
// calls send(), which just puts the line in a queue.
class Connection(
    private val host: String,
    private val port: Int,
    private val onLine: (String) -> Unit,      // called on the reader thread
    private val onClosed: (String) -> Unit,    // called once if the connection breaks
) {
    private val queue = LinkedBlockingQueue<String>()
    private var socket: Socket? = null
    private var closed = false

    init {
        thread(name = "net-sender", isDaemon = true) { senderLoop() }
    }

    fun send(line: String) {
        queue.put(line)
    }

    // Closed by the app on purpose: no onClosed callback.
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
                val line = queue.take()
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

    // Returns true only for the first caller.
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
    }
}
