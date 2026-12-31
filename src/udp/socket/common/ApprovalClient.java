package udp.socket.common;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Gửi yêu cầu cần duyệt tới server và chờ kết quả cuối cùng.
 *
 * Giao thức: gửi yêu cầu → server trả PENDING ngay → người vận hành bấm Duyệt hoặc
 * Từ chối → server trả OK/ERROR. Client gửi lại yêu cầu mỗi 1,5 giây; server nhận
 * diện theo mã yêu cầu nên không tạo yêu cầu trùng trong hàng đợi.
 */
public final class ApprovalClient {

    public static final int RESEND_INTERVAL_MS = 1500;
    public static final int FIRST_RESPONSE_TIMEOUT_MS = 6000;
    public static final int APPROVAL_TIMEOUT_MS = 120_000;

    @FunctionalInterface
    public interface Listener {
        /**
         * Gọi một lần khi server xác nhận đã nhận yêu cầu và đang chờ duyệt.
         */
        void onPending(String action);
    }

    private ApprovalClient() {
    }

    /**
     * Mở socket tạm, kiểm tra địa chỉ server là IP Tailscale rồi gửi yêu cầu.
     */
    public static byte[] request(String host, int port, String action, byte[] payload, Listener listener)
            throws AppException {
        InetAddress address = TailscaleNet.resolveServer(host);
        UdpRequester.validatePort(port);
        try (DatagramSocket socket = new DatagramSocket()) {
            return request(socket, address, port, action, payload, listener);
        } catch (SocketException e) {
            throw new AppException("Không mở được socket UDP: " + UdpText.errorMessage(e));
        }
    }

    /**
     * Dùng socket có sẵn (FTP cần cùng cổng nguồn cho yêu cầu duyệt và các khối dữ liệu).
     * Hàm không đóng socket này.
     */
    public static byte[] request(DatagramSocket socket, InetAddress address, int port, String action,
            byte[] payload, Listener listener) throws AppException {
        UdpRequester.validatePort(port);
        String requestId = UUID.randomUUID().toString();
        byte[] requestBytes = ApprovalProtocol.encodeRequest(TailscaleNet.clientName(), requestId, payload);

        long start = System.nanoTime();
        long resendNanos = TimeUnit.MILLISECONDS.toNanos(RESEND_INTERVAL_MS);
        long firstTimeoutNanos = TimeUnit.MILLISECONDS.toNanos(FIRST_RESPONSE_TIMEOUT_MS);
        long hardDeadline = start + TimeUnit.MILLISECONDS.toNanos(APPROVAL_TIMEOUT_MS);
        long nextSend = 0L;
        boolean pendingSeen = false;
        byte[] buffer = new byte[UdpWorkerServer.MAX_DATAGRAM_BYTES];

        while (true) {
            if (Thread.currentThread().isInterrupted()) {
                throw new AppException("Thao tác đã bị hủy.");
            }
            if (socket.isClosed()) {
                throw new AppException("Socket UDP đã đóng.");
            }
            long now = System.nanoTime();
            if (now >= hardDeadline) {
                break;
            }
            if (!pendingSeen && now - start >= firstTimeoutNanos) {
                break;
            }
            if (now >= nextSend) {
                try {
                    socket.send(new DatagramPacket(requestBytes, requestBytes.length, address, port));
                } catch (IOException e) {
                    throw new AppException("Không gửi được yêu cầu: " + UdpText.errorMessage(e));
                }
                nextSend = now + resendNanos;
            }

            long until = Math.min(nextSend, hardDeadline);
            if (!pendingSeen) {
                until = Math.min(until, start + firstTimeoutNanos);
            }
            long remainingNanos = until - System.nanoTime();
            if (remainingNanos <= 0) {
                continue;
            }
            int waitMs = (int) Math.min(Integer.MAX_VALUE,
                    Math.max(1L, TimeUnit.NANOSECONDS.toMillis(remainingNanos) + 1L));
            try {
                socket.setSoTimeout(waitMs);
            } catch (SocketException e) {
                throw new AppException("Không cấu hình được thời gian chờ: " + UdpText.errorMessage(e));
            }

            DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
            try {
                socket.receive(packet);
            } catch (SocketTimeoutException e) {
                continue;
            } catch (IOException e) {
                if (socket.isClosed()) {
                    throw new AppException("Socket UDP đã đóng.");
                }
                throw new AppException("Lỗi nhận phản hồi: " + UdpText.errorMessage(e));
            }

            if (!packet.getAddress().equals(address) || packet.getPort() != port) {
                continue;
            }
            byte[] data = Arrays.copyOfRange(packet.getData(), packet.getOffset(),
                    packet.getOffset() + packet.getLength());
            if (!ApprovalProtocol.isResponse(data)) {
                continue;
            }
            ApprovalProtocol.Response response;
            try {
                response = ApprovalProtocol.decodeResponse(data);
            } catch (AppException e) {
                continue;
            }
            if (!response.requestId().equals(requestId)) {
                continue;
            }

            if (response.status() == ApprovalProtocol.STATUS_PENDING) {
                if (!pendingSeen) {
                    pendingSeen = true;
                    if (listener != null) {
                        listener.onPending(action);
                    }
                }
                continue;
            }
            if (response.status() == ApprovalProtocol.STATUS_OK) {
                return response.payload();
            }
            throw new AppException(ApprovalProtocol.errorMessage(response));
        }

        if (pendingSeen) {
            throw new AppException("Hết thời gian chờ server duyệt yêu cầu " + action
                    + " (" + (APPROVAL_TIMEOUT_MS / 1000) + " giây).");
        }
        throw new AppException("Không nhận được phản hồi từ server " + address.getHostAddress() + ":" + port
                + ". Hãy kiểm tra Tailscale, cổng và server đã bật chưa.");
    }
}
