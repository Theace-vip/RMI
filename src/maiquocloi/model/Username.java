package maiquocloi.model;

public final class Username {
    public static final String RULE = "Tên đăng nhập từ 6 đến 100 ký tự, không dấu, không khoảng trắng.";

    private Username() { }

    public static boolean isValid(String value) {
        // Các ký tự ASCII hiển thị được, trừ khoảng trắng.
        return value != null && value.matches("[!-~]{6,100}");
    }
}