package org.server.scrcpy;


import android.util.Log;

import org.server.scrcpy.model.ByteUtils;
import org.server.scrcpy.model.CommandPacket;
import org.server.scrcpy.model.ControlPacket;
import org.server.scrcpy.model.MediaPacket;

import java.io.Closeable;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;

public final class DroidConnection implements Closeable {


    private static Socket socket = null;
    private OutputStream outputStream;
    private DataInputStream inputStream;

    private DroidConnection(Socket socket) throws IOException {
        this.socket = socket;

        inputStream = new DataInputStream(socket.getInputStream());
        outputStream = socket.getOutputStream();
    }


    private static Socket listenAndAccept(InetAddress bindAddr) throws IOException {
        ServerSocket serverSocket = new ServerSocket();
        try {
            serverSocket.setReuseAddress(true);
            serverSocket.bind(new InetSocketAddress(bindAddr, 7007), 1);
            return serverSocket.accept();
        } finally {
            serverSocket.close();
        }
    }

    public static DroidConnection open(String ip) throws IOException {
        String host = (ip == null || ip.isEmpty()) ? "127.0.0.1" : ip;
        InetAddress bindAddr = InetAddress.getByName(host);
        Socket accepted = listenAndAccept(bindAddr);
        InetAddress remoteAddr = accepted.getInetAddress();
        boolean allowed = remoteAddr != null && (
                remoteAddr.getHostAddress().equals(bindAddr.getHostAddress())
                        || (bindAddr.isLoopbackAddress() && remoteAddr.isLoopbackAddress())
        );
        if (!allowed) {
            String remoteHost = remoteAddr != null ? remoteAddr.getHostAddress() : "null";
            Ln.w("Rejected socket connect from " + remoteHost + " (expected " + bindAddr.getHostAddress() + ")");
            try {
                accepted.close();
            } catch (IOException ignored) {
            }
            throw new IOException("Unauthorized peer address: " + remoteHost);
        }
        socket = accepted;
        return new DroidConnection(socket);
    }

    public void close() throws IOException {
        if (socket != null) {
            try {
                socket.shutdownInput();
            } catch (IOException ignored) {
            }
            try {
                socket.shutdownOutput();
            } catch (IOException ignored) {
            }
            socket.close();
        }
    }

    public OutputStream getOutputStream() {
        return outputStream;
    }


    /**
     *
     * @return
     * @throws IOException
     */
    public MediaPacket NewReceiveEvent() throws IOException {

        byte[] packetSize = new byte[4];
        inputStream.readFully(packetSize, 0, packetSize.length);

        int size = ByteUtils.bytesToInt(packetSize);

        if (size > 4 * 1024 * 1024) {  // 如果单个数据包大于 4m ，直接断开连接
            throw new EOFException("Event controller socket closed");
        }
        byte[] packet = new byte[size];
        inputStream.readFully(packet, 0, size);

        MediaPacket.Type type = MediaPacket.Type.getType(packet[0]);
        switch (type) {
            case CONTROL:
                return new ControlPacket().fromArray(packet);
            case COMMAND:
                return new CommandPacket().fromArray(packet);
        }


//        byte[] buf = new byte[20];
//        int n = inputStream.read(buf, 0, 20);
//        if (n == -1) {
//            throw new EOFException("Event controller socket closed");
//        }
//
//        final int[] array = new int[buf.length / 4];
//        for (int i = 0; i < array.length; i++)
//            array[i] = (((int) (buf[i * 4]) << 24) & 0xFF000000) |
//                    (((int) (buf[i * 4 + 1]) << 16) & 0xFF0000) |
//                    (((int) (buf[i * 4 + 2]) << 8) & 0xFF00) |
//                    ((int) (buf[i * 4 + 3]) & 0xFF);
//        return array;


        return null;

    }

}

