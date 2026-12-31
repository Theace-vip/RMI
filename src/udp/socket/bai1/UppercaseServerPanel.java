package udp.socket.bai1;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.io.IOException;
import java.net.InetAddress;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import udp.socket.common.AppException;
import udp.socket.common.ApprovalQueue;
import udp.socket.common.TailscaleNet;
import udp.socket.common.UdpText;
import udp.socket.common.UdpWorkerServer;
import udp.socket.ui.ApprovalListPanel;
import udp.socket.ui.UiKit;

/**
 * Giao diện MÁY CHỦ Bài 1: bật server trên IP Tailscale, xem yêu cầu chờ duyệt,
 * bấm Duyệt hoặc Từ chối rồi xem kết quả trong nhật ký.
 */
public final class UppercaseServerPanel extends JPanel implements AutoCloseable {

    private final JTextField serverPortField = UiKit.textField("5001");
    private final JSpinner workerSpinner = UiKit.workerSpinner(4);
    private final JButton toggleServerButton = UiKit.button("Bắt đầu server", UiKit.ButtonStyle.PRIMARY);
    private final JLabel serverBadge = UiKit.badge("Chưa chạy", UiKit.BADGE_GRAY_BG, UiKit.MUTED);
    private final JLabel addressLabel = UiKit.subtitle("");
    private final JLabel serverStats = UiKit.subtitle("Đang xử lý: 0 · Tối đa 4 luồng");
    private final ApprovalListPanel approvalPanel = new ApprovalListPanel(this::decideApproval);
    private final JTextArea serverLog = UiKit.logArea();

    private UppercaseServer server;
    private int maxWorkers = 4;

    public UppercaseServerPanel() {
        super(new BorderLayout(0, 12));
        setBackground(UiKit.BG);
        setBorder(new EmptyBorder(14, 16, 14, 16));

        add(buildIntro(), BorderLayout.NORTH);
        add(buildCard(), BorderLayout.CENTER);

        toggleServerButton.addActionListener(event -> toggleServer());
        updateAddressLabel();
    }

    private JPanel buildIntro() {
        JPanel intro = new JPanel(new BorderLayout(0, 4));
        intro.setOpaque(false);
        intro.add(UiKit.title("Bài 1 · Máy chủ in hoa chuỗi (có duyệt)"), BorderLayout.NORTH);
        intro.add(UiKit.subtitle("Mọi yêu cầu từ client phải được người vận hành bấm Duyệt trước khi server in hoa và trả kết quả. "
                + "Server chỉ nghe trên IP Tailscale của máy này."), BorderLayout.CENTER);
        return intro;
    }

    private JPanel buildCard() {
        workerSpinner.setPreferredSize(new Dimension(90, 34));

        JPanel top = UiKit.vertical(
                UiKit.row("Cổng lắng nghe", serverPortField, "Số luồng xử lý", workerSpinner),
                UiKit.buttonRow(toggleServerButton),
                UiKit.vgap(6),
                addressLabel,
                UiKit.vgap(2),
                serverStats);

        JPanel content = new JPanel(new BorderLayout(0, 10));
        content.setOpaque(false);
        content.add(top, BorderLayout.NORTH);
        content.add(approvalPanel, BorderLayout.CENTER);
        content.add(UiKit.logPanel("NHẬT KÝ SERVER", serverLog), BorderLayout.SOUTH);

        return UiKit.card("MÁY CHỦ · BÀI 1 · IN HOA CHUỖI",
                "Nhận yêu cầu qua Tailscale, duyệt rồi xử lý trên bể luồng", serverBadge, content);
    }

    private void updateAddressLabel() {
        TailscaleNet.Info info = TailscaleNet.detect();
        addressLabel.setText(info.available()
                ? "IP Tailscale của máy: " + info.label()
                : "Chưa bật Tailscale trên máy này.");
    }

    private void refreshApprovals() {
        UppercaseServer current = server;
        approvalPanel.setApprovals(current == null ? List.of() : current.pendingApprovals());
    }

    private void decideApproval(String id, boolean approved) {
        UppercaseServer current = server;
        if (current != null) {
            current.decideApproval(id, approved);
        } else {
            refreshApprovals();
        }
    }

    // ------------------------------------------------------------------ server

    private void toggleServer() {
        if (server != null) {
            UppercaseServer current = server;
            server = null;
            current.close();
            approvalPanel.setApprovals(List.of());
            applyServerState(false, "Đã dừng");
            return;
        }

        int port = UiKit.parsePort(serverPortField.getText());
        if (port < 0) {
            UiKit.appendLog(serverLog, "Lỗi: " + UiKit.portError(serverPortField.getText()));
            UiKit.setBadge(serverBadge, "Cổng không hợp lệ", UiKit.BADGE_RED_BG, UiKit.BADGE_RED_FG);
            serverPortField.requestFocusInWindow();
            return;
        }

        InetAddress bindAddress;
        try {
            bindAddress = TailscaleNet.localBindAddress();
        } catch (AppException e) {
            UiKit.appendLog(serverLog, "Không thể khởi động server: " + e.getMessage());
            UiKit.setBadge(serverBadge, "Thiếu Tailscale", UiKit.BADGE_RED_BG, UiKit.BADGE_RED_FG);
            updateAddressLabel();
            return;
        }

        int workers = (Integer) workerSpinner.getValue();
        UppercaseServer candidate = new UppercaseServer(bindAddress, port, workers,
                new UdpWorkerServer.Listener() {
                    @Override
                    public void onLog(String message) {
                        SwingUtilities.invokeLater(() -> UiKit.appendLog(serverLog, message));
                    }

                    @Override
                    public void onStateChanged(boolean running, String message) {
                        SwingUtilities.invokeLater(() -> applyServerState(running, message));
                    }

                    @Override
                    public void onActiveWorkersChanged(int active) {
                        SwingUtilities.invokeLater(() -> updateServerStats(active));
                    }

                    @Override
                    public void onApprovalsChanged() {
                        SwingUtilities.invokeLater(UppercaseServerPanel.this::refreshApprovals);
                    }
                });

        try {
            maxWorkers = workers;
            candidate.start();
            server = candidate;
            updateServerStats(0);
        } catch (IOException | RuntimeException e) {
            server = null;
            String message = UdpText.errorMessage(e);
            String friendly = e instanceof IOException
                    ? "Không thể mở cổng " + port + " trên " + bindAddress.getHostAddress()
                            + " (" + message + "). Cổng có thể đang được dùng."
                    : message;
            UiKit.appendLog(serverLog, "Không thể khởi động server: " + friendly);
            UiKit.setBadge(serverBadge, "Không khởi động được", UiKit.BADGE_RED_BG, UiKit.BADGE_RED_FG);
            serverPortField.setEnabled(true);
            workerSpinner.setEnabled(true);
        }
        refreshApprovals();
    }

    private void applyServerState(boolean running, String message) {
        if (running) {
            UiKit.setBadge(serverBadge, message, UiKit.BADGE_GREEN_BG, UiKit.BADGE_GREEN_FG);
            toggleServerButton.setText("Dừng server");
            toggleServerButton.setBackground(UiKit.DANGER_BG);
            toggleServerButton.setForeground(UiKit.DANGER_FG);
            serverPortField.setEnabled(false);
            workerSpinner.setEnabled(false);
        } else {
            UiKit.setBadge(serverBadge, "Chưa chạy", UiKit.BADGE_GRAY_BG, UiKit.MUTED);
            toggleServerButton.setText("Bắt đầu server");
            toggleServerButton.setBackground(UiKit.PRIMARY);
            toggleServerButton.setForeground(Color.WHITE);
            serverPortField.setEnabled(true);
            workerSpinner.setEnabled(true);
            updateServerStats(0);
        }
    }

    private void updateServerStats(int active) {
        serverStats.setText("Đang xử lý: " + active + " · Tối đa " + maxWorkers + " luồng");
    }

    @Override
    public void close() {
        UppercaseServer current = server;
        server = null;
        if (current != null) {
            current.close();
        }
    }
}
