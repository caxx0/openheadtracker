package com.openheadtracker

import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

class OpenTrackUdpSender {
    fun interface ErrorListener {
        fun onError(message: String)
    }

    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private var socket: DatagramSocket? = null
    private var address: InetAddress? = null
    private var port: Int = 0

    @Volatile
    private var closed: Boolean = false
    private var errorListener: ErrorListener? = null

    fun setErrorListener(listener: ErrorListener?) {
        errorListener = listener
    }

    @Throws(IOException::class)
    fun start(host: String, port: Int) {
        val ipv4 = parseIpv4(host) ?: throw IllegalArgumentException("IPv4 invalide")
        require(port in 1..65535) { "Port invalide" }
        address = InetAddress.getByAddress(ipv4)
        this.port = port
        socket = DatagramSocket()
        closed = false
    }

    fun send(pose: HeadPose) {
        if (closed) {
            return
        }
        val targetSocket = socket ?: return
        val targetAddress = address ?: return
        val targetPort = port
        val data = toByteArray(pose)
        try {
            executor.execute {
                try {
                    val packet = DatagramPacket(data, data.size, targetAddress, targetPort)
                    targetSocket.send(packet)
                } catch (e: IOException) {
                    if (!closed) {
                        errorListener?.onError(e.toString())
                    }
                }
            }
        } catch (ignored: RejectedExecutionException) {
        }
    }

    fun close() {
        closed = true
        executor.shutdownNow()
        socket?.close()
    }

    companion object {
        const val PACKET_SIZE: Int = 48

        @JvmStatic
        fun toByteArray(pose: HeadPose): ByteArray {
            val buffer = ByteBuffer.allocate(PACKET_SIZE).order(ByteOrder.LITTLE_ENDIAN)
            buffer.putDouble(pose.x)
            buffer.putDouble(pose.y)
            buffer.putDouble(pose.z)
            buffer.putDouble(pose.yaw)
            buffer.putDouble(pose.pitch)
            buffer.putDouble(pose.roll)
            return buffer.array()
        }

        @JvmStatic
        fun isValidIpv4(value: String?): Boolean {
            return parseIpv4(value) != null
        }

        private fun parseIpv4(value: String?): ByteArray? {
            val trimmed = value?.trim() ?: return null
            if (trimmed.endsWith(".")) {
                return null
            }
            val parts = trimmed.split('.')
            if (parts.size != 4) {
                return null
            }
            val result = ByteArray(4)
            for ((index, part) in parts.withIndex()) {
                if (part.isEmpty()) {
                    return null
                }
                val octet = part.toIntOrNull() ?: return null
                if (octet !in 0..255) {
                    return null
                }
                result[index] = octet.toByte()
            }
            return result
        }
    }
}
