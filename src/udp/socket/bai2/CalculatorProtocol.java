package udp.socket.bai2;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import udp.socket.common.AppException;
import udp.socket.common.UdpText;

/**
 * Định dạng gói tin Bài 2.
 *
 * Yêu cầu:  "a|op|b" (UTF-8/ASCII), op thuộc {+, -, *, /}
 * Phản hồi: [1 byte trạng thái][UTF-8 payload]
 *            0 = thành công (payload là kết quả), 1 = lỗi (payload là thông điệp lỗi)
 *
 * Kết quả là số nguyên kiểu long. Phép chia lấy phần nguyên (giống Java int / int).
 */
public final class CalculatorProtocol {

    public static final int STATUS_OK = 0;
    public static final int STATUS_ERROR = 1;
    public static final int MAX_REQUEST_BYTES = 256;
    public static final int MAX_RESPONSE_BYTES = 4096;
    public static final int CLIENT_TIMEOUT_MS = 2500;
    public static final int CLIENT_ATTEMPTS = 3;

    private static final String[] OPERATORS = {"+", "-", "*", "/"};

    private CalculatorProtocol() {
    }

    public record Request(int first, String operator, int second) {

        public String expression() {
            return first + " " + operator + " " + second;
        }
    }

    public static String[] supportedOperators() {
        return OPERATORS.clone();
    }

    public static boolean isSupportedOperator(String operator) {
        for (String item : OPERATORS) {
            if (item.equals(operator)) {
                return true;
            }
        }
        return false;
    }

    public static byte[] encodeRequest(int first, String operator, int second) throws AppException {
        if (!isSupportedOperator(operator)) {
            throw new AppException("Phép toán không hợp lệ. Chỉ hỗ trợ +, -, *, /.");
        }
        String text = first + "|" + operator + "|" + second;
        return UdpText.encode(text, MAX_REQUEST_BYTES, "Yêu cầu vượt quá kích thước cho phép.");
    }

    public static Request decodeRequest(byte[] data) throws AppException {
        if (data == null || data.length == 0) {
            throw new AppException("Yêu cầu rỗng.");
        }
        String text = UdpText.decode(data, MAX_REQUEST_BYTES, "Yêu cầu vượt quá kích thước cho phép.");
        String[] parts = text.split("\\|", -1);
        if (parts.length != 3) {
            throw new AppException("Định dạng yêu cầu phải là: số thứ nhất|phép toán|số thứ hai.");
        }
        int first = parseInt(parts[0], "Số thứ nhất");
        int second = parseInt(parts[2], "Số thứ hai");
        String operator = parts[1].trim();
        if (!isSupportedOperator(operator)) {
            throw new AppException("Phép toán không hợp lệ. Chỉ hỗ trợ +, -, *, /.");
        }
        return new Request(first, operator, second);
    }

    private static int parseInt(String raw, String name) throws AppException {
        String value = raw.trim();
        if (value.isEmpty()) {
            throw new AppException(name + " không được để trống.");
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new AppException(name + " không hợp lệ. Hãy nhập số nguyên trong khoảng "
                    + Integer.MIN_VALUE + " đến " + Integer.MAX_VALUE + ".");
        }
    }

    /**
     * Thực hiện phép toán bằng kiến trúc long để tránh tràn số khi nhân/chia.
     */
    public static long compute(Request request) throws AppException {
        long first = request.first();
        long second = request.second();
        return switch (request.operator()) {
            case "+" -> first + second;
            case "-" -> first - second;
            case "*" -> first * second;
            case "/" -> {
                if (second == 0) {
                    throw new AppException("Không thể chia cho 0.");
                }
                yield first / second;
            }
            default -> throw new AppException("Phép toán không hợp lệ.");
        };
    }

    public static byte[] encodeOk(long result) throws AppException {
        return frame(STATUS_OK, Long.toString(result));
    }

    public static byte[] encodeError(String message) {
        String safeMessage = (message == null || message.isBlank())
                ? "Lỗi xử lý yêu cầu."
                : UdpText.preview(message, 300);
        byte[] payload = safeMessage.getBytes(StandardCharsets.UTF_8);
        byte[] result = new byte[1 + payload.length];
        result[0] = (byte) STATUS_ERROR;
        System.arraycopy(payload, 0, result, 1, payload.length);
        return result;
    }

    private static byte[] frame(int status, String text) throws AppException {
        byte[] payload = UdpText.encode(text, MAX_RESPONSE_BYTES - 1,
                "Kết quả vượt quá kích thước gói tin cho phép.");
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
        if (payload.isBlank()) {
            throw new AppException("Server trả về kết quả rỗng.");
        }
        return payload;
    }
}
