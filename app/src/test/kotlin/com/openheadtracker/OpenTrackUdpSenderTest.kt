package com.openheadtracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder

class OpenTrackUdpSenderTest {
    @Test
    fun packetContainsSixLittleEndianDoubles() {
        val data = OpenTrackUdpSender.toByteArray(HeadPose(1.0, 2.0, 3.0, 4.0, 5.0, 6.0))

        assertEquals(48, data.size)
        val buffer = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(1.0, buffer.double, 0.0)
        assertEquals(2.0, buffer.double, 0.0)
        assertEquals(3.0, buffer.double, 0.0)
        assertEquals(4.0, buffer.double, 0.0)
        assertEquals(5.0, buffer.double, 0.0)
        assertEquals(6.0, buffer.double, 0.0)
        assertEquals(0, buffer.remaining())
    }

    @Test
    fun validatesIpv4Addresses() {
        assertTrue(OpenTrackUdpSender.isValidIpv4("192.168.1.20"))
        assertTrue(OpenTrackUdpSender.isValidIpv4("127.0.0.1"))
        assertFalse(OpenTrackUdpSender.isValidIpv4("192.168.1"))
        assertFalse(OpenTrackUdpSender.isValidIpv4("192.168.1.256"))
        assertFalse(OpenTrackUdpSender.isValidIpv4("localhost"))
        assertFalse(OpenTrackUdpSender.isValidIpv4("192.168.1.4."))
    }

    @Test
    fun sendsPacketToLoopbackReceiver() {
        val receiver = DatagramSocket(0, InetAddress.getByName("127.0.0.1"))
        val sender = OpenTrackUdpSender()
        try {
            receiver.soTimeout = 3000
            sender.start("127.0.0.1", receiver.localPort)
            sender.send(HeadPose(1.0, 2.0, 3.0, 4.0, 5.0, 6.0))

            val data = ByteArray(48)
            val packet = DatagramPacket(data, data.size)
            receiver.receive(packet)

            assertEquals(48, packet.length)
            val buffer = ByteBuffer.wrap(packet.data).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals(1.0, buffer.double, 0.0)
            assertEquals(6.0, buffer.getDouble(40), 0.0)
        } finally {
            sender.close()
            receiver.close()
        }
    }
}
