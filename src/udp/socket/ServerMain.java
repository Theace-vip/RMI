package udp.socket;

import javax.swing.SwingUtilities;
import udp.socket.ui.ServerFrame;
import udp.socket.ui.UiKit;

/**
 * Điểm khởi chạy giao diện MÁY CHỦ (server) riêng.
 */
public final class ServerMain {

    private ServerMain() {
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            UiKit.installLookAndFeel();
            ServerFrame frame = new ServerFrame();
            frame.setVisible(true);
        });
    }
}
