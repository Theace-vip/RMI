package maiquocloi.rmi;

/** Lỗi nghiệp vụ, có thể chuyển từ Server đến ATM Client. */
public class AtmException extends Exception {
    public static final String ACCOUNT_LOCKED = "Tài khoản đã bị khóa. Vui lòng liên hệ quản trị viên.";
    private static final long serialVersionUID = 1L;
    public AtmException(String message) { super(message); }
}
