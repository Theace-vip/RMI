package udp.socket.common;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

/**
 * Các hàm dùng chung để mã hóa, kiểm tra UTF-8 và rút gọn chuỗi cho nhật ký.
 */
public final class UdpText {

    private UdpText() {
    }

    public static byte[] encode(String text, int maxBytes, String tooLongMessage) throws AppException {
        if (text == null) {
            throw new AppException("Nội dung không được để trống.");
        }
        byte[] data = text.getBytes(StandardCharsets.UTF_8);
        if (data.length > maxBytes) {
            throw new AppException(tooLongMessage);
        }
        return data;
    }

    public static String decode(byte[] data, int maxBytes, String tooLongMessage) throws AppException {
        if (data == null) {
            throw new AppException("Gói tin rỗng.");
        }
        if (data.length > maxBytes) {
            throw new AppException(tooLongMessage);
        }
        CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        try {
            return decoder.decode(ByteBuffer.wrap(data)).toString();
        } catch (CharacterCodingException e) {
            throw new AppException("Dữ liệu không phải UTF-8 hợp lệ.");
        }
    }

    public static String preview(String text, int maxChars) {
        if (text == null) {
            return "";
        }
        String oneLine = text.replace("\r", "\\r")
                .replace("\n", "\\n")
                .replace("\t", "\\t");
        if (oneLine.length() <= maxChars) {
            return oneLine;
        }
        return oneLine.substring(0, Math.max(0, maxChars - 3)) + "...";
    }

    public static String errorMessage(Throwable error) {
        Throwable current = error;
        while (current != null && current.getCause() != null
                && (current.getMessage() == null || current.getMessage().isBlank())) {
            current = current.getCause();
        }
        if (current == null) {
            return "Lỗi không xác định.";
        }
        String message = current.getMessage();
        if (message == null || message.isBlank()) {
            return current.getClass().getSimpleName();
        }
        return message;
    }
}
