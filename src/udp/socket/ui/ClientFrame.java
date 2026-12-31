package udp.socket.ui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.WindowConstants;
import udp.socket.bai1.UppercaseClientPanel;
import udp.socket.bai2.CalculatorClientPanel;
import udp.socket.bai3.FtpClientPanel;
import udp.socket.bai4.GroupClientPanel;
import udp.socket.common.TailscaleNet;

/**
 * Cửa sổ MÁY KHÁCH riêng: 4 tab client của 4 bài. Mọi thao tác gửi tới server
 * Tailscale và chỉ được thực hiện sau khi người vận hành server duyệt.
 */
public final class ClientFrame extends JFrame {

    private final UppercaseClientPanel uppercasePanel = new UppercaseClientPanel();
    private final CalculatorClientPanel calculatorPanel = new CalculatorClientPanel();
    private final FtpClientPanel ftpPanel = new FtpClientPanel();
    private final GroupClientPanel groupPanel = new GroupClientPanel();

    public ClientFrame() {
        super("UDP Socket Lab · Máy khách (Client)");
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(1060, 720));
        setSize(1220, 840);
        setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(UiKit.BG);
        TailscaleNet.Info info = TailscaleNet.detect();
        root.add(new AppHeader("UDP Socket Lab · Máy khách",
                "Tailscale · Mọi yêu cầu đều qua server và chờ server duyệt",
                "Máy: " + TailscaleNet.clientName() + " · IP Tailscale: " + info.label()),
                BorderLayout.NORTH);

        JTabbedPane tabs = ServerFrame.createTabs();
        tabs.addTab("Bài 1 · In hoa", uppercasePanel);
        tabs.addTab("Bài 2 · Máy tính", calculatorPanel);
        tabs.addTab("Bài 3 · FTP UDP", ftpPanel);
        tabs.addTab("Bài 4 · Nhóm (mô phỏng multicast)", groupPanel);
        root.add(tabs, BorderLayout.CENTER);
        setContentPane(root);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                closeAll();
            }
        });
    }

    private void closeAll() {
        groupPanel.close();
    }
}
