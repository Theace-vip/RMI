package udp.socket;

import javax.swing.SwingUtilities;
import udp.socket.ui.RoleChooserFrame;
import udp.socket.ui.UiKit;

/**
 * Điểm khởi chạy UDP Socket Lab: mở cửa sổ chọn vai trò Máy chủ hoặc Máy khách.
 * Có thể chạy thẳng giao diện riêng bằng {@link ServerMain} hoặc {@link ClientMain}.
 */
public class UDPSocket {

    /**
     * @param args không sử dụng
     */
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            UiKit.installLookAndFeel();
            RoleChooserFrame frame = new RoleChooserFrame();
            frame.setVisible(true);
        });
    }
}
