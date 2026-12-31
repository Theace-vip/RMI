package udp.socket.bai1;

import java.net.InetAddress;
import java.net.SocketAddress;
import udp.socket.common.AppException;
import udp.socket.common.ApprovalProtocol;
import udp.socket.common.ApprovalUdpServer;
import udp.socket.common.UdpText;

/**
 * Server Bài 1: mỗi yêu cầu in hoa chuỗi phải được người vận hành duyệt trước khi
 * server in hoa (theo Locale tiếng Việt) và gửi kết quả về client.
 */
public final class UppercaseServer extends ApprovalUdpServer<String> {

    public static final String ACTION = "In hoa chuỗi";

    public UppercaseServer(InetAddress bindAddress, int port, int workerCount, Listener listener) {
        super(bindAddress, port, workerCount, listener);
    }

    @Override
    protected JobSpec<String> describeJob(ApprovalProtocol.Request request, SocketAddress client)
            throws AppException {
        String text = UppercaseProtocol.decodeRequest(request.payload());
        return new JobSpec<>(ACTION, "Chuỗi: \"" + UdpText.preview(text, 120) + "\"", text);
    }

    @Override
    protected byte[] executeApproved(String text) throws AppException {
        return UppercaseProtocol.encodeOk(UppercaseProtocol.uppercase(text));
    }
}
