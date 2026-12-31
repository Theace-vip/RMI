package udp.socket;

import javax.swing.SwingUtilities;
import udp.socket.ui.ClientFrame;
import udp.socket.ui.UiKit;

/**
 * Điểm khởi chạy giao diện MÁY KHÁCH (client) riêng.
 */
public final class ClientMain {

    private ClientMain() {
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            UiKit.installLookAndFeel();
            ClientFrame frame = new ClientFrame();
            frame.setVisible(true);
        });
    }
}
