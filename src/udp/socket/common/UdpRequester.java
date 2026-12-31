package udp.socket.common;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;

/**
 * Client UDP một yêu cầu - một phản hồi, có giới hạn thời gian chờ và gửi lại.
 */
public final class UdpRequester {

    private UdpRequester() {
    }

    public static InetAddress resolveHost(String host) throws AppException {
        if (host == null || host.isBlank()) {
            throw new AppException("Địa chỉ server không được để trống.");
        }
        try {
            return InetAddress.getByName(host.trim());
        } catch (UnknownHostException e) {
            throw new AppException("Không phân giải được địa chỉ server \"" + host.trim() + "\".");
        }
    }

    public static void validatePort(int port) throws AppException {
        if (port < 1 || port > 65535) {
            throw new AppException("Cổng phải nằm trong khoảng 1 đến 65535.");
        }
    }

    /**
     * Gửi {@code payload} tới server và trả về gói tin phản hồi đầu tiên từ đúng
     * địa chỉ và cổng server. Mỗi lần thử có tối đa {@code timeoutMs} mili giây.
     */
    public static byte[] request(InetAddress address, int port, byte[] payload,
            int timeoutMs, int attempts, int maxResponseBytes) throws AppException {
        validatePort(port);
        if (timeoutMs <= 0 || attempts <= 0) {
            throw new IllegalArgumentException("timeoutMs và attempts phải lớn hơn 0.");
        }
        if (payload == null || payload.length == 0) {
            throw new AppException("Gói tin yêu cầu rỗng.");
        }
        if (payload.length > UdpWorkerServer.MAX_DATAGRAM_BYTES) {
            throw new AppException("Gói tin yêu cầu vượt quá kích thước UDP cho phép.");
        }

        try (DatagramSocket socket = new DatagramSocket()) {
            for (int attempt = 1; attempt <= attempts; attempt++) {
                try {
                    socket.send(new DatagramPacket(payload, payload.length, address, port));
                } catch (IOException e) {
                    throw new AppException("Không gửi được gói tin: " + UdpText.errorMessage(e));
                }

                long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
                while (true) {
                    long remainingNanos = deadline - System.nanoTime();
                    if (remainingNanos <= 0) {
                        break;
                    }
                    int remainingMs = (int) Math.min(Integer.MAX_VALUE,
                            Math.max(1L, TimeUnit.NANOSECONDS.toMillis(remainingNanos)));
                    try {
                        socket.setSoTimeout(remainingMs);
                    } catch (SocketException e) {
                        throw new AppException("Không cấu hình được thời gian chờ: " + UdpText.errorMessage(e));
                    }

                    byte[] buffer = new byte[maxResponseBytes];
                    DatagramPacket response = new DatagramPacket(buffer, buffer.length);
                    try {
                        socket.receive(response);
                    } catch (SocketTimeoutException e) {
                        break;
                    } catch (IOException e) {
                        throw new AppException("Lỗi nhận phản hồi: " + UdpText.errorMessage(e));
                    }

                    if (!response.getAddress().equals(address) || response.getPort() != port) {
                        continue;
                    }
                    return Arrays.copyOf(response.getData(), response.getLength());
                }
            }
        } catch (SocketException e) {
            throw new AppException("Không mở được socket UDP: " + UdpText.errorMessage(e));
        }

        throw new AppException("Hết thời gian chờ phản hồi từ " + address.getHostAddress() + ":" + port
                + " sau " + attempts + " lần gửi. Hãy kiểm tra server đã chạy chưa.");
    }
}
