package udp.socket.bai1;

import java.util.Arrays;
import java.util.Locale;
import udp.socket.common.AppException;
import udp.socket.common.UdpText;

/**
 * Định dạng gói tin Bài 1.
 *
 * Yêu cầu:  [UTF-8 text] (tối đa 4096 byte)
 * Phản hồi: [1 byte trạng thái][UTF-8 text]
 *            0 = thành công, 1 = lỗi (text là thông điệp lỗi)
 */
public final class UppercaseProtocol {

    public static final int STATUS_OK = 0;
    public static final int STATUS_ERROR = 1;
    public static final int MAX_TEXT_BYTES = 4096;
    public static final int MAX_RESPONSE_BYTES = 16 * 1024;
    public static final int CLIENT_TIMEOUT_MS = 2500;
    public static final int CLIENT_ATTEMPTS = 3;

    private static final Locale VIETNAMESE = Locale.forLanguageTag("vi");
    private static final String REQUEST_TOO_LONG =
            "Chuỗi quá dài: tối đa " + MAX_TEXT_BYTES + " byte UTF-8.";

    private UppercaseProtocol() {
    }

    public static byte[] encodeRequest(String text) throws AppException {
        if (text == null || text.isEmpty()) {
            throw new AppException("Chuỗi không được để trống.");
        }
        return UdpText.encode(text, MAX_TEXT_BYTES, REQUEST_TOO_LONG);
    }

    public static String decodeRequest(byte[] data) throws AppException {
        if (data == null || data.length == 0) {
            throw new AppException("Chuỗi không được để trống.");
        }
        String text = UdpText.decode(data, MAX_TEXT_BYTES, REQUEST_TOO_LONG);
        if (text.isEmpty()) {
            throw new AppException("Chuỗi không được để trống.");
        }
        return text;
    }

    public static String uppercase(String text) {
        return text.toUpperCase(VIETNAMESE);
    }

    public static byte[] encodeOk(String text) throws AppException {
        return frame(STATUS_OK, text);
    }

    public static byte[] encodeError(String message) {
        String safeMessage = (message == null || message.isBlank())
                ? "Lỗi xử lý yêu cầu."
                : UdpText.preview(message, 300);
        byte[] payload = safeMessage.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] result = new byte[1 + payload.length];
        result[0] = (byte) STATUS_ERROR;
        System.arraycopy(payload, 0, result, 1, payload.length);
        return result;
    }

    private static byte[] frame(int status, String text) throws AppException {
        if (text == null || text.isEmpty()) {
            throw new AppException("Kết quả rỗng.");
        }
        byte[] payload = UdpText.encode(text, MAX_RESPONSE_BYTES - 1,
                "Kết quả in hoa vượt quá kích thước gói tin cho phép.");
        byte[] result = new byte[1 + payload.length];
        result[0] = (byte) status;
        System.arraycopy(payload, 0, result, 1, payload.length);
        return result;
    }

    public static String decodeResponse(byte[] data) throws AppException {
        if (data == null || data.length < 1) {
            throw new AppException("Phản hồi từ server rỗng hoặc không hợp lệ.");
        }
        if (data.length > MAX_RESPONSE_BYTES) {
            throw new AppException("Phản hồi từ server vượt quá kích thước cho phép.");
        }
        int status = data[0] & 0xFF;
        String payload = UdpText.decode(Arrays.copyOfRange(data, 1, data.length),
                MAX_RESPONSE_BYTES - 1, "Phản hồi từ server quá dài.");
        if (status == STATUS_ERROR) {
            throw new AppException(payload.isBlank() ? "Server báo lỗi." : payload);
        }
        if (status != STATUS_OK) {
            throw new AppException("Mã trạng thái phản hồi không hợp lệ: " + status + ".");
        }
        return payload;
    }
}
