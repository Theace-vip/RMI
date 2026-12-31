package udp.socket.bai2;

import java.net.InetAddress;
import java.net.SocketAddress;
import udp.socket.common.AppException;
import udp.socket.common.ApprovalProtocol;
import udp.socket.common.ApprovalUdpServer;

/**
 * Server Bài 2: mỗi phép tính phải được người vận hành duyệt trước khi server
 * tính kết quả trên luồng nền và gửi trả client.
 */
public final class CalculatorServer extends ApprovalUdpServer<CalculatorProtocol.Request> {

    public static final String ACTION = "Tính toán";

    public CalculatorServer(InetAddress bindAddress, int port, int workerCount, Listener listener) {
        super(bindAddress, port, workerCount, listener);
    }

    @Override
    protected JobSpec<CalculatorProtocol.Request> describeJob(ApprovalProtocol.Request request,
            SocketAddress client) throws AppException {
        CalculatorProtocol.Request parsed = CalculatorProtocol.decodeRequest(request.payload());
        return new JobSpec<>(ACTION, "Phép tính: " + parsed.expression() + " = ?", parsed);
    }

    @Override
    protected byte[] executeApproved(CalculatorProtocol.Request request) throws AppException {
        return CalculatorProtocol.encodeOk(CalculatorProtocol.compute(request));
    }
}
