package udp.socket.ui;

import java.util.Locale;
import javax.swing.JLabel;

/**
 * Các trạng thái hiển thị trên huy hiệu của cửa sổ client:
 * Sẵn sàng → Chờ server duyệt → Hoàn tất / Bị từ chối / Thất bại.
 */
public final class ClientStatus {

    private ClientStatus() {
    }

    public static void ready(JLabel badge) {
        UiKit.setBadge(badge, "Sẵn sàng", UiKit.BADGE_GRAY_BG, UiKit.MUTED);
    }

    public static void pending(JLabel badge) {
        UiKit.setBadge(badge, "Chờ server duyệt", UiKit.BADGE_BLUE_BG, UiKit.BADGE_BLUE_FG);
    }

    public static void done(JLabel badge) {
        UiKit.setBadge(badge, "Hoàn tất", UiKit.BADGE_GREEN_BG, UiKit.BADGE_GREEN_FG);
    }

    public static void rejected(JLabel badge) {
        UiKit.setBadge(badge, "Bị từ chối", UiKit.BADGE_RED_BG, UiKit.BADGE_RED_FG);
    }

    public static void failed(JLabel badge) {
        UiKit.setBadge(badge, "Thất bại", UiKit.BADGE_RED_BG, UiKit.BADGE_RED_FG);
    }

    /**
     * Server trả lỗi "từ chối" thì hiển thị Bị từ chối, còn lại là Thất bại.
     */
    public static void fail(JLabel badge, String errorMessage) {
        if (isRejection(errorMessage)) {
            rejected(badge);
        } else {
            failed(badge);
        }
    }

    public static boolean isRejection(String message) {
        return message != null && message.toLowerCase(Locale.ROOT).contains("từ chối");
    }
}
