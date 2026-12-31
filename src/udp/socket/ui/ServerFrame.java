package udp.socket.ui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.WindowConstants;
import javax.swing.border.EmptyBorder;
import udp.socket.bai1.UppercaseServerPanel;
import udp.socket.bai2.CalculatorServerPanel;
import udp.socket.bai3.FtpServerPanel;
import udp.socket.bai4.GroupServerPanel;
import udp.socket.common.TailscaleNet;

/**
 * Cửa sổ MÁY CHỦ riêng: 4 tab server của 4 bài. Người vận hành bật server trên IP
 * Tailscale và duyệt hoặc từ chối từng yêu cầu của client.
 */
public final class ServerFrame extends JFrame {

    private final UppercaseServerPanel uppercasePanel = new UppercaseServerPanel();
    private final CalculatorServerPanel calculatorPanel = new CalculatorServerPanel();
    private final FtpServerPanel ftpPanel = new FtpServerPanel();
    private final GroupServerPanel groupPanel = new GroupServerPanel();

    public ServerFrame() {
        super("UDP Socket Lab · Máy chủ (Server)");
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(1080, 740));
        setSize(1260, 860);
        setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(UiKit.BG);
        TailscaleNet.Info info = TailscaleNet.detect();
        root.add(new AppHeader("UDP Socket Lab · Máy chủ",
                "Tailscale · Duyệt yêu cầu của client · 4 bài thực hành UDP",
                "IP Tailscale: " + info.label()), BorderLayout.NORTH);

        JTabbedPane tabs = createTabs();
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

    static JTabbedPane createTabs() {
        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(UiKit.FONT_PLAIN.deriveFont(Font.BOLD, 13f));
        tabs.setForeground(UiKit.TEXT);
        tabs.setBackground(UiKit.BG);
        tabs.setBorder(new EmptyBorder(8, 12, 10, 12));
        return tabs;
    }

    private void closeAll() {
        uppercasePanel.close();
        calculatorPanel.close();
        ftpPanel.close();
        groupPanel.close();
    }
}
