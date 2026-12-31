package udp.socket.bai1;

import udp.socket.common.AppException;
import udp.socket.common.ApprovalClient;

/**
 * Client Bài 1: gửi chuỗi cần in hoa tới server dưới dạng yêu cầu chờ duyệt.
 * Kết quả chỉ trả về sau khi người vận hành server bấm Duyệt.
 */
public final class UppercaseClient {

    private UppercaseClient() {
    }

    public static String uppercase(String host, int port, String text, ApprovalClient.Listener listener)
            throws AppException {
        byte[] request = UppercaseProtocol.encodeRequest(text);
        byte[] payload = ApprovalClient.request(host, port, UppercaseServer.ACTION, request, listener);
        return UppercaseProtocol.decodeResponse(payload);
    }
}
