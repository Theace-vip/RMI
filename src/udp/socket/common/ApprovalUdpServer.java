package udp.socket.common;

import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketAddress;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server UDP mà mọi yêu cầu của client đều phải được người vận hành duyệt.
 *
 * Luồng xử lý một yêu cầu:
 * 1. Giải mã khung yêu cầu (ApprovalProtocol).
 * 2. Nếu yêu cầu đã có kết quả cuối (đang chờ client gửi lại) → gửi lại kết quả đó.
 * 3. Nếu đang chờ duyệt → trả PENDING.
 * 4. {@link #describeJob} kiểm tra dữ liệu; dữ liệu sai bị trả lỗi ngay, không vào hàng đợi.
 * 5. Đưa vào hàng đợi duyệt và trả PENDING. Người vận hành bấm Duyệt → chạy
 *    {@link #executeApproved} trên luồng nền rồi gửi OK; bấm Từ chối → gửi ERROR.
 */
public abstract class ApprovalUdpServer<J> extends UdpWorkerServer implements ApprovalProvider {

    public static final long OUTCOME_TTL_MS = 120_000;

    /**
     * Yêu cầu đã được kiểm tra dữ liệu, sẵn sàng hiển thị để duyệt và thực hiện.
     */
    public record JobSpec<J>(String action, String details, J job) {

        public JobSpec {
            Objects.requireNonNull(action, "action");
            Objects.requireNonNull(job, "job");
            details = details == null ? "" : details;
        }
    }

    private record CachedOutcome(byte[] response, long expiresAt) {
    }

    private final ApprovalQueue<JobSpec<J>> approvals;
    private final Map<String, CachedOutcome> outcomes = new ConcurrentHashMap<>();
    private final Listener outerListener;

    protected ApprovalUdpServer(InetAddress bindAddress, int port, int workerCount, Listener listener) {
        super(bindAddress, port, workerCount, Objects.requireNonNull(listener, "listener"));
        this.outerListener = listener;
        this.approvals = new ApprovalQueue<>(listener::onApprovalsChanged,
                error -> listener.onLog("Lỗi khi xử lý quyết định duyệt: " + UdpText.errorMessage(error)));
    }

    /**
     * Listener gốc mà giao diện đã truyền vào, để lớp con báo thêm sự kiện riêng.
     */
    protected final Listener outerListener() {
        return outerListener;
    }

    /**
     * Kiểm tra dữ liệu yêu cầu và mô tả yêu cầu cho người vận hành. Ném
     * {@link AppException} nếu dữ liệu không hợp lệ (server trả lỗi ngay).
     */
    protected abstract JobSpec<J> describeJob(ApprovalProtocol.Request request, SocketAddress client)
            throws AppException;

    /**
     * Thực hiện yêu cầu sau khi đã được duyệt. Trả về payload của phản hồi OK.
     */
    protected abstract byte[] executeApproved(J job) throws AppException;

    @Override
    protected void handleRequest(byte[] request, SocketAddress client, DatagramSocket serverSocket) {
        ApprovalProtocol.Request decoded;
        try {
            decoded = ApprovalProtocol.decodeRequest(request);
        } catch (AppException e) {
            log("Bỏ qua gói tin không phải yêu cầu hợp lệ từ " + describeClient(client) + ": "
                    + e.getMessage());
            return;
        }

        String requestId = decoded.requestId();
        String key = ApprovalProtocol.requestKey(client, requestId);
        try {
            byte[] cached = cachedOutcome(key);
            if (cached != null) {
                sendToClient(client, cached);
                return;
            }
            if (approvals.isPending(key)) {
                sendToClient(client, ApprovalProtocol.encodePending(requestId));
                return;
            }

            JobSpec<J> spec;
            try {
                spec = describeJob(decoded, client);
            } catch (AppException e) {
                byte[] error = ApprovalProtocol.encodeError(requestId, e.getMessage());
                cacheOutcome(key, error);
                log(describeClient(client) + " · Yêu cầu bị loại ngay: " + e.getMessage());
                sendToClient(client, error);
                return;
            }

            String action = spec.action();
            JobSpec<J> submitted = spec;
            ApprovalQueue.SubmitResult result = approvals.submit(key, decoded.clientName(), spec.action(),
                    spec.details(), spec, (jobSpec, approved) -> finish(key, client, decoded, jobSpec, approved));
            if (result == ApprovalQueue.SubmitResult.FULL) {
                sendToClient(client, ApprovalProtocol.encodeError(requestId,
                        "Hàng đợi duyệt của server đã đầy (" + ApprovalQueue.MAX_PENDING
                                + " yêu cầu). Hãy thử lại sau."));
                return;
            }
            if (result == ApprovalQueue.SubmitResult.ADDED) {
                log("Chờ duyệt · " + action + " · " + describeClient(client) + " · " + submitted.details());
            }
            sendToClient(client, ApprovalProtocol.encodePending(requestId));
        } catch (AppException e) {
            log("Lỗi xử lý yêu cầu từ " + describeClient(client) + ": " + e.getMessage());
            byte[] error = errorResponse(requestId, e.getMessage());
            if (error.length > 0) {
                sendToClient(client, error);
            }
        }
    }

    private void finish(String key, SocketAddress client, ApprovalProtocol.Request request,
            JobSpec<J> spec, boolean approved) {
        String requestId = request.requestId();
        byte[] response;
        try {
            if (approved) {
                byte[] payload = executeApproved(spec.job());
                response = ApprovalProtocol.encodeOk(requestId, payload == null ? new byte[0] : payload);
                log("ĐÃ DUYỆT · " + spec.action() + " · " + describeClient(client) + " · " + spec.details());
            } else {
                response = ApprovalProtocol.encodeError(requestId,
                        "Người vận hành server đã từ chối yêu cầu: " + spec.action() + ".");
                log("ĐÃ TỪ CHỐI · " + spec.action() + " · " + describeClient(client) + " · "
                        + spec.details());
            }
        } catch (AppException e) {
            response = errorResponse(requestId, e.getMessage());
            log("Không thực hiện được yêu cầu đã duyệt · " + spec.action() + ": " + e.getMessage());
        } catch (RuntimeException e) {
            response = errorResponse(requestId, "Lỗi server: " + UdpText.errorMessage(e));
            log("Lỗi server khi thực hiện yêu cầu · " + spec.action() + ": " + UdpText.errorMessage(e));
        }
        if (response.length == 0) {
            return;
        }
        cacheOutcome(key, response);
        sendToClient(client, response);
    }

    private static byte[] errorResponse(String requestId, String message) {
        try {
            return ApprovalProtocol.encodeError(requestId, message);
        } catch (AppException e) {
            return new byte[0];
        }
    }

    private byte[] cachedOutcome(String key) {
        CachedOutcome entry = outcomes.get(key);
        if (entry == null) {
            return null;
        }
        if (entry.expiresAt() < System.currentTimeMillis()) {
            outcomes.remove(key, entry);
            return null;
        }
        return entry.response();
    }

    private void cacheOutcome(String key, byte[] response) {
        long now = System.currentTimeMillis();
        if (outcomes.size() > 128) {
            outcomes.entrySet().removeIf(entry -> entry.getValue().expiresAt() < now);
        }
        outcomes.put(key, new CachedOutcome(response, now + OUTCOME_TTL_MS));
    }

    @Override
    public List<ApprovalQueue.View> pendingApprovals() {
        return approvals.snapshot();
    }

    @Override
    public void decideApproval(String id, boolean approved) {
        approvals.decide(id, approved);
    }

    @Override
    public void close() {
        try {
            // Từ chối mọi yêu cầu còn chờ để client nhận được thông báo trước khi socket đóng.
            approvals.decideAll(false);
        } catch (RuntimeException e) {
            log("Lỗi khi từ chối yêu cầu còn chờ: " + UdpText.errorMessage(e));
        }
        outcomes.clear();
        super.close();
    }
}
