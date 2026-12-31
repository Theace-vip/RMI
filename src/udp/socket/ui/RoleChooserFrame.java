package udp.socket.ui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.WindowConstants;
import javax.swing.border.EmptyBorder;
import udp.socket.common.TailscaleNet;

/**
 * Cửa sổ chọn vai trò: mở giao diện Máy chủ hoặc Máy khách (hai cửa sổ tách riêng).
 */
public final class RoleChooserFrame extends JFrame {

    public RoleChooserFrame() {
        super("UDP Socket Lab · Chọn vai trò");
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(760, 420));
        setSize(820, 460);
        setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(UiKit.BG);
        TailscaleNet.Info info = TailscaleNet.detect();
        root.add(new AppHeader("UDP Socket Lab",
                "Chọn vai trò để mở giao diện riêng · Kết nối qua Tailscale",
                "IP Tailscale: " + info.label()), BorderLayout.NORTH);

        JPanel cards = new JPanel(new GridLayout(1, 2, 14, 14));
        cards.setOpaque(false);
        cards.setBorder(new EmptyBorder(18, 18, 18, 18));
        cards.add(buildRoleCard("MÁY CHỦ (SERVER)",
                "Bật server trên IP Tailscale, xem yêu cầu của client và bấm Duyệt hoặc Từ chối.",
                "Mở giao diện Server", true));
        cards.add(buildRoleCard("MÁY KHÁCH (CLIENT)",
                "Gửi yêu cầu tới IP Tailscale của server. Mọi thao tác chỉ thực hiện sau khi server duyệt.",
                "Mở giao diện Client", false));
        root.add(cards, BorderLayout.CENTER);
        setContentPane(root);
    }

    private JPanel buildRoleCard(String title, String subtitle, String buttonText, boolean server) {
        JButton button = UiKit.button(buttonText, UiKit.ButtonStyle.PRIMARY);
        button.addActionListener(event -> open(server));

        JPanel content = UiKit.vertical(
                UiKit.hint(subtitle),
                UiKit.vgap(14),
                UiKit.buttonRow(button));

        JPanel card = UiKit.card(title, server ? "Duyệt yêu cầu · 4 bài thực hành UDP" : "Gửi yêu cầu · 4 bài thực hành UDP",
                null, content);
        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.setOpaque(false);
        wrapper.add(card, BorderLayout.NORTH);
        return wrapper;
    }

    private void open(boolean server) {
        dispose();
        if (server) {
            new ServerFrame().setVisible(true);
        } else {
            new ClientFrame().setVisible(true);
        }
    }
}
