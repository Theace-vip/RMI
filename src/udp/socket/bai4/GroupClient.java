package udp.socket.bai4;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import udp.socket.common.AppException;
import udp.socket.common.ApprovalClient;
import udp.socket.common.ApprovalProtocol;
import udp.socket.common.TailscaleNet;
import udp.socket.common.UdpRequester;
import udp.socket.common.UdpText;

/**
 * Client Bài 4: thành viên nhóm multicast mô phỏng qua server.
 *
 * Client giữ một socket UDP cố định: luồng nhận phân biệt phản hồi duyệt (0x52)
 * và thông điệp nhóm do server đẩy tới (0x47). Tham gia, gửi, rời nhóm đều chờ
 * người vận hành server duyệt; thông điệp chỉ tới các thành viên sau khi duyệt.
 */
public final class GroupClient implements AutoCloseable {

    public interface Listener {
        default void onMessage(GroupProtocol.Push push) {
        }

        default void onLog(String message) {
        }
    }

    private static final class Pending {
        private final CompletableFuture<ApprovalProtocol.Response> finalResponse = new CompletableFuture<>();
        private final AtomicBoolean pendingSeen = new AtomicBoolean(false);
    }

    private final InetAddress serverAddress;
    private final int serverPort;
    private final Listener listener;
    private final DatagramSocket socket;
    private final ConcurrentHashMap<String, Pending> pendingRequests = new ConcurrentHashMap<>();
    private final AtomicBoolean running = new AtomicBoolean(true);

    private volatile String joinedGroup;
    private volatile int joinedPort;

    public GroupClient(String host, int port, Listener listener) throws AppException {
        this.serverAddress = TailscaleNet.resolveServer(host);
        UdpRequester.validatePort(port);
        this.serverPort = port;
        this.listener = Objects.requireNonNull(listener, "listener");
        try {
            this.socket = new DatagramSocket();
        } catch (SocketException e) {
            throw new AppException("Không mở được socket UDP: " + UdpText.errorMessage(e));
        }
        startReceiver();
    }

    private void startReceiver() {
        Thread receiver = new Thread(() -> receiveLoop(socket), "group-client-receiver");
        receiver.setDaemon(true);
        receiver.start();
    }

    public boolean isJoined() {
        return joinedGroup != null;
    }

    public String joinedGroupLabel() {
        String group = joinedGroup;
        return group == null ? "" : group + ":" + joinedPort;
    }

    // ------------------------------------------------------------------ public API

    /**
     * Gửi yêu cầu tham gia nhóm; chỉ thành viên sau khi server duyệt.
     */
    public String joinGroup(String groupAddress, int groupPort, ApprovalClient.Listener progress)
            throws AppException {
        String group = GroupProtocol.normalizeMulticastGroup(groupAddress);
        GroupProtocol.requireValidGroupPort(groupPort);
        byte[] payload = GroupProtocol.encodeJoin(group, groupPort);
        byte[] result = request(GroupServer.ACTION_JOIN, payload, progress);
        joinedGroup = group;
        joinedPort = groupPort;
        return decodeServerText(result);
    }

    /**
     * Gửi thông điệp tới nhóm; server chỉ chuyển tới các thành viên sau khi duyệt.
     */
    public String sendMessage(String text, ApprovalClient.Listener progress) throws AppException {
        if (joinedGroup == null) {
            throw new AppException("Bạn chưa tham gia nhóm.");
        }
        byte[] payload = GroupProtocol.encodeSend(text);
        byte[] result = request(GroupServer.ACTION_SEND, payload, progress);
        return decodeServerText(result);
    }

    /**
     * Gửi yêu cầu rời nhóm; chỉ rời sau khi server duyệt.
     */
    public String leaveGroup(ApprovalClient.Listener progress) throws AppException {
        if (joinedGroup == null) {
            throw new AppException("Bạn chưa tham gia nhóm.");
        }
        byte[] result = request(GroupServer.ACTION_LEAVE, GroupProtocol.encodeLeave(), progress);
        joinedGroup = null;
        joinedPort = 0;
        return decodeServerText(result);
    }

    // ------------------------------------------------------------------ approval request engine

    private byte[] request(String action, byte[] payload, ApprovalClient.Listener progress)
            throws AppException {
        if (!running.get() || socket.isClosed()) {
            throw new AppException("Socket UDP đã đóng.");
        }
        String requestId = UUID.randomUUID().toString();
        byte[] requestBytes = ApprovalProtocol.encodeRequest(TailscaleNet.clientName(), requestId, payload);
        Pending entry = new Pending();
        pendingRequests.put(requestId, entry);
        try {
            long start = System.nanoTime();
            long resendNanos = TimeUnit.MILLISECONDS.toNanos(ApprovalClient.RESEND_INTERVAL_MS);
            long firstNanos = TimeUnit.MILLISECONDS.toNanos(ApprovalClient.FIRST_RESPONSE_TIMEOUT_MS);
            long hardNanos = TimeUnit.MILLISECONDS.toNanos(ApprovalClient.APPROVAL_TIMEOUT_MS);
            long nextSend = 0L;
            boolean sawPending = false;

            while (true) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new AppException("Thao tác đã bị hủy.");
                }
                if (socket.isClosed()) {
                    throw new AppException("Socket UDP đã đóng.");
                }
                long now = System.nanoTime();
                long elapsed = now - start;
                if (elapsed >= hardNanos) {
                    throw new AppException(sawPending
                            ? "Hết thời gian chờ server duyệt yêu cầu " + action + " ("
                                    + (ApprovalClient.APPROVAL_TIMEOUT_MS / 1000) + " giây)."
                            : noResponseMessage());
                }
                if (!sawPending && elapsed >= firstNanos) {
                    throw new AppException(noResponseMessage());
                }
                if (now >= nextSend) {
                    try {
                        socket.send(new DatagramPacket(requestBytes, requestBytes.length,
                                serverAddress, serverPort));
                    } catch (IOException e) {
                        throw new AppException("Không gửi được yêu cầu: " + UdpText.errorMessage(e));
                    }
                    nextSend = now + resendNanos;
                }
                if (!sawPending && entry.pendingSeen.get()) {
                    sawPending = true;
                    if (progress != null) {
                        progress.onPending(action);
                    }
                }

                long until = Math.min(nextSend, start + hardNanos);
                if (!sawPending) {
                    until = Math.min(until, start + firstNanos);
                }
                long waitNanos = until - System.nanoTime();
                if (waitNanos <= 0) {
                    continue;
                }
                // Chờ từng lát ngắn để phát hiện PENDING và báo giao diện sớm.
                long waitMs = Math.min(100L, Math.max(1L, TimeUnit.NANOSECONDS.toMillis(waitNanos) + 1L));
                try {
                    ApprovalProtocol.Response response = entry.finalResponse.get(waitMs,
                            TimeUnit.MILLISECONDS);
                    if (response.status() == ApprovalProtocol.STATUS_OK) {
                        return response.payload();
                    }
                    throw new AppException(ApprovalProtocol.errorMessage(response));
                } catch (TimeoutException e) {
                    // Hết lượt chờ ngắn: kiểm tra lại thời hạn và gửi lại nếu cần.
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new AppException("Thao tác đã bị hủy.");
                } catch (ExecutionException e) {
                    throw new AppException(UdpText.errorMessage(e.getCause()));
                }
            }
        } finally {
            pendingRequests.remove(requestId, entry);
        }
    }

    private String noResponseMessage() {
        return "Không nhận được phản hồi từ server " + serverAddress.getHostAddress() + ":" + serverPort
                + ". Hãy kiểm tra Tailscale, cổng và server đã bật chưa.";
    }

    private static String decodeServerText(byte[] data) throws AppException {
        return UdpText.decode(data, GroupProtocol.MAX_SERVER_MESSAGE_BYTES, "Phản hồi từ server quá dài.");
    }

    // ------------------------------------------------------------------ receiver

    private void receiveLoop(DatagramSocket receiveSocket) {
        byte[] buffer = new byte[GroupProtocol.MAX_DATAGRAM_BYTES];
        while (running.get() && !receiveSocket.isClosed()) {
            try {
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                receiveSocket.receive(packet);
                if (!packet.getAddress().equals(serverAddress) || packet.getPort() != serverPort) {
                    continue;
                }
                byte[] data = Arrays.copyOfRange(packet.getData(), packet.getOffset(),
                        packet.getOffset() + packet.getLength());
                if (ApprovalProtocol.isResponse(data)) {
                    handleApprovalResponse(data);
                } else if (GroupProtocol.isPush(data)) {
                    handlePush(data);
                }
            } catch (SocketException e) {
                if (running.get() && !receiveSocket.isClosed()) {
                    listener.onLog("Lỗi socket nhóm: " + UdpText.errorMessage(e));
                }
                break;
            } catch (IOException e) {
                if (!running.get() || receiveSocket.isClosed()) {
                    break;
                }
                listener.onLog("Lỗi nhận gói tin nhóm: " + UdpText.errorMessage(e));
            }
        }
    }

    private void handleApprovalResponse(byte[] data) {
        ApprovalProtocol.Response response;
        try {
            response = ApprovalProtocol.decodeResponse(data);
        } catch (AppException e) {
            return;
        }
        Pending entry = pendingRequests.get(response.requestId());
        if (entry == null) {
            return;
        }
        if (response.status() == ApprovalProtocol.STATUS_PENDING) {
            entry.pendingSeen.set(true);
            return;
        }
        pendingRequests.remove(response.requestId(), entry);
        entry.finalResponse.complete(response);
    }

    private void handlePush(byte[] data) {
        GroupProtocol.Push push;
        try {
            push = GroupProtocol.decodePush(data);
        } catch (AppException e) {
            listener.onLog("Bỏ qua thông điệp nhóm sai định dạng từ server.");
            return;
        }
        String group = joinedGroup;
        if (group == null || !push.groupAddress().equals(group) || push.groupPort() != joinedPort) {
            return;
        }
        listener.onMessage(push);
    }

    @Override
    public void close() {
        running.set(false);
        socket.close();
        AppException closedError = new AppException("Đã đóng kết nối nhóm.");
        for (Pending entry : pendingRequests.values()) {
            entry.finalResponse.completeExceptionally(closedError);
        }
        pendingRequests.clear();
    }
}
