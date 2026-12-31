package udp.socket.common;

/**
 * Lỗi nghiệp vụ có thông điệp tiếng Việt để hiển thị trực tiếp trên giao diện.
 */
public class AppException extends Exception {

    public AppException(String message) {
        super(message);
    }

    public AppException(String message, Throwable cause) {
        super(message, cause);
    }
}
