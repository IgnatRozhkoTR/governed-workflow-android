package com.ignatrozhko.governedworkflow.terminal.view

import com.ignatrozhko.governedworkflow.terminal.core.TerminalSocketOpener
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.util.concurrent.CopyOnWriteArrayList

/** Stands in for the panel's pty bridge: records what the terminal writes and echoes it back like a shell. */
internal class EchoPty {
    private val frames = CopyOnWriteArrayList<String>()

    val opener = TerminalSocketOpener { _, listener -> EchoSocket(listener).also(EchoSocket::open) }

    @Volatile
    private var socket: EchoSocket? = null

    val received: String get() = frames.joinToString("")

    val isOpen: Boolean get() = socket != null

    fun print(output: String) = checkNotNull(socket) { "The terminal is not connected" }.print(output)

    private inner class EchoSocket(private val listener: WebSocketListener) : WebSocket {
        private val request = Request.Builder().url("http://localhost/").build()

        fun open() {
            val response = Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(101).message("").build()
            listener.onOpen(this, response)
            print(ENABLE_BRACKETED_PASTE)
            socket = this
        }

        fun print(output: String) = listener.onMessage(this, output)

        override fun send(text: String): Boolean {
            if (text.startsWith(RESIZE_PREFIX)) return true
            frames += text
            print(text)
            return true
        }

        override fun send(bytes: ByteString): Boolean = send(bytes.utf8())
        override fun request(): Request = request
        override fun queueSize(): Long = 0
        override fun close(code: Int, reason: String?): Boolean = true
        override fun cancel() = Unit
    }

    private companion object {
        const val ENABLE_BRACKETED_PASTE = "\u001b[?2004h"
        const val RESIZE_PREFIX = "{\"resize\""
    }
}
