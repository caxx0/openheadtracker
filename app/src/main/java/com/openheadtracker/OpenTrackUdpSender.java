package com.openheadtracker;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class OpenTrackUdpSender {
    public static final int PACKET_SIZE = 48;

    public interface ErrorListener {
        void onError(String message);
    }

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private DatagramSocket socket;
    private InetAddress address;
    private int port;
    private volatile boolean closed;
    private ErrorListener errorListener;

    public void setErrorListener(ErrorListener errorListener) {
        this.errorListener = errorListener;
    }

    public void start(String host, int port) throws IOException {
        byte[] ipv4 = parseIpv4(host);
        if (ipv4 == null) {
            throw new IllegalArgumentException("IPv4 invalide");
        }
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("Port invalide");
        }
        address = InetAddress.getByAddress(ipv4);
        this.port = port;
        socket = new DatagramSocket();
        closed = false;
    }

    public void send(HeadPose pose) {
        if (closed || socket == null) {
            return;
        }
        byte[] data = toByteArray(pose);
        executor.execute(() -> {
            try {
                DatagramPacket packet = new DatagramPacket(data, data.length, address, port);
                socket.send(packet);
            } catch (IOException e) {
                if (!closed && errorListener != null) {
                    errorListener.onError(e.toString());
                }
            }
        });
    }

    public void close() {
        closed = true;
        executor.shutdownNow();
        if (socket != null) {
            socket.close();
        }
    }

    public static byte[] toByteArray(HeadPose pose) {
        ByteBuffer buffer = ByteBuffer.allocate(PACKET_SIZE).order(ByteOrder.LITTLE_ENDIAN);
        buffer.putDouble(pose.getX());
        buffer.putDouble(pose.getY());
        buffer.putDouble(pose.getZ());
        buffer.putDouble(pose.getYaw());
        buffer.putDouble(pose.getPitch());
        buffer.putDouble(pose.getRoll());
        return buffer.array();
    }

    public static boolean isValidIpv4(String value) {
        return parseIpv4(value) != null;
    }

    private static byte[] parseIpv4(String value) {
        if (value == null) {
            return null;
        }
        String[] parts = value.trim().split("\\.", -1);
        if (parts.length != 4) {
            return null;
        }
        byte[] result = new byte[4];
        for (int i = 0; i < parts.length; i++) {
            if (parts[i].isEmpty()) {
                return null;
            }
            try {
                int octet = Integer.parseInt(parts[i]);
                if (octet < 0 || octet > 255) {
                    return null;
                }
                result[i] = (byte) octet;
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return result;
    }
}
