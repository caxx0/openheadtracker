package com.openheadtracker;

import org.junit.Test;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class OpenTrackUdpSenderTest {
    @Test
    public void packetContainsSixLittleEndianDoubles() {
        byte[] data = OpenTrackUdpSender.toByteArray(new HeadPose(1, 2, 3, 4, 5, 6));

        assertEquals(48, data.length);
        ByteBuffer buffer = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(1, buffer.getDouble(), 0);
        assertEquals(2, buffer.getDouble(), 0);
        assertEquals(3, buffer.getDouble(), 0);
        assertEquals(4, buffer.getDouble(), 0);
        assertEquals(5, buffer.getDouble(), 0);
        assertEquals(6, buffer.getDouble(), 0);
        assertEquals(0, buffer.remaining());
    }

    @Test
    public void validatesIpv4Addresses() {
        assertTrue(OpenTrackUdpSender.isValidIpv4("192.168.1.20"));
        assertTrue(OpenTrackUdpSender.isValidIpv4("127.0.0.1"));
        assertFalse(OpenTrackUdpSender.isValidIpv4("192.168.1"));
        assertFalse(OpenTrackUdpSender.isValidIpv4("192.168.1.256"));
        assertFalse(OpenTrackUdpSender.isValidIpv4("localhost"));
    }

    @Test
    public void sendsPacketToLoopbackReceiver() throws Exception {
        DatagramSocket receiver = new DatagramSocket(0, InetAddress.getByName("127.0.0.1"));
        OpenTrackUdpSender sender = new OpenTrackUdpSender();
        try {
            receiver.setSoTimeout(3000);
            sender.start("127.0.0.1", receiver.getLocalPort());
            sender.send(new HeadPose(1, 2, 3, 4, 5, 6));

            byte[] data = new byte[48];
            DatagramPacket packet = new DatagramPacket(data, data.length);
            receiver.receive(packet);

            assertEquals(48, packet.getLength());
            ByteBuffer buffer = ByteBuffer.wrap(packet.getData()).order(ByteOrder.LITTLE_ENDIAN);
            assertEquals(1, buffer.getDouble(), 0);
            assertEquals(6, buffer.getDouble(40), 0);
        } finally {
            sender.close();
            receiver.close();
        }
    }
}
