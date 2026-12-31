package udp.socket.bai2;

import udp.socket.common.AppException;
import udp.socket.common.ApprovalClient;

/**
 * Client Bài 2: gửi phép tính tới server dưới dạng yêu cầu chờ duyệt và nhận
 * kết quả sau khi người vận hành server bấm Duyệt.
 */
public final class CalculatorClient {

    private CalculatorClient() {
    }

    public static String calculate(String host, int port, int first, char operator, int second,
            ApprovalClient.Listener listener) throws AppException {
        byte[] request = CalculatorProtocol.encodeRequest(first, String.valueOf(operator), second);
        byte[] payload = ApprovalClient.request(host, port, CalculatorServer.ACTION, request, listener);
        return CalculatorProtocol.decodeResponse(payload);
    }
}
