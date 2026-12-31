package udp.socket.bai4;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.io.IOException;
import java.net.InetAddress;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import udp.socket.common.AppException;
import udp.socket.common.TailscaleNet;
import udp.socket.common.UdpText;
import udp.socket.ui.ApprovalListPanel;
import udp.socket.ui.UiKit;

/**
 * Giao diện MÁY CHỦ Bài 4: nhóm multicast mô phỏng qua server. Người vận hành
 * duyệt/từ chối từng yêu cầu tham gia, gửi, rời nhóm; thông điệp đã duyệt được
 * server chuyển bằng UDP unicast tới mọi thành viên.
 */
public final class GroupServerPanel extends JPanel implements AutoCloseable {

    private static final Color LIST_BG = new Color(0xF8FAFC);
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final JTextField serverPortField = UiKit.textField("5004");
    private final JSpinner workerSpinner = UiKit.workerSpinner(4);
    private final JTextField groupField = UiKit.textField("230.0.0.1");
    private final JTextField groupPortField = UiKit.textField("4446");
    private final JButton toggleServerButton = UiKit.button("Bắt đầu server", UiKit.ButtonStyle.PRIMARY);
    private final JButton refreshMembersButton = UiKit.button("Làm mới", UiKit.ButtonStyle.SECONDARY);
    private final JLabel serverBadge = UiKit.badge("Chưa chạy", UiKit.BADGE_GRAY_BG, UiKit.MUTED);
    private final JLabel addressLabel = UiKit.subtitle("");
    private final JLabel serverStats = UiKit.subtitle("Đang xử lý: 0 · Tối đa 4 luồng");
    private final JTextArea membersArea = createMembersArea();
    private final ApprovalListPanel approvalPanel = new ApprovalListPanel(this::decideApproval);
    private final JTextArea serverLog = UiKit.logArea();

    private GroupServer server;
    private int maxWorkers = 4;

    public GroupServerPanel() {
        super(new BorderLayout(0, 12));
        setBackground(UiKit.BG);
        setBorder(new EmptyBorder(14, 16, 14, 16));

        add(buildIntro(), BorderLayout.NORTH);
        add(buildCard(), BorderLayout.CENTER);

        toggleServerButton.addActionListener(event -> toggleServer());
        refreshMembersButton.addActionListener(event -> refreshMembers());
        updateAddressLabel();
        refreshMembers();
    }

    private static JTextArea createMembersArea() {
        JTextArea area = new JTextArea(4, 18);
        area.setEditable(false);
        area.setFont(UiKit.FONT_LOG);
        area.setForeground(UiKit.TEXT);
        area.setBackground(LIST_BG);
        area.setBorder(new EmptyBorder(8, 9, 8, 9));
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        return area;
    }

    private JPanel buildIntro() {
        JPanel intro = new JPanel(new BorderLayout(0, 4));
        intro.setOpaque(false);
        intro.add(UiKit.title("Bài 4 · Máy chủ nhóm multicast mô phỏng qua server (có duyệt)"),
                BorderLayout.NORTH);
        intro.add(UiKit.subtitle("Tailscale không truyền IP multicast nên địa chỉ nhóm và cổng nhóm chỉ là định danh phòng. "
                + "Tham gia, gửi, rời nhóm đều phải được người vận hành bấm Duyệt; thông điệp đã duyệt được server "
                + "chuyển bằng UDP unicast tới từng thành viên."), BorderLayout.CENTER);
        return intro;
    }

    private JPanel buildCard() {
        workerSpinner.setPreferredSize(new Dimension(90, 34));

        JScrollPane membersScroll = new JScrollPane(membersArea);
        membersScroll.setBorder(new LineBorder(UiKit.BORDER, 1, true));
        membersScroll.getViewport().setBackground(LIST_BG);
        membersScroll.setPreferredSize(new Dimension(200, 82));
        JPanel membersPanel = new JPanel(new BorderLayout(0, 5));
        membersPanel.setOpaque(false);
        membersPanel.add(UiKit.sectionLabel("THÀNH VIÊN TRONG NHÓM"), BorderLayout.NORTH);
        membersPanel.add(membersScroll, BorderLayout.CENTER);

        JPanel top = UiKit.vertical(
                UiKit.row("Cổng lắng nghe", serverPortField, "Số luồng xử lý", workerSpinner),
                UiKit.row("Địa chỉ nhóm (logic)", groupField, "Cổng nhóm (logic)", groupPortField),
                UiKit.buttonRow(toggleServerButton, refreshMembersButton),
                UiKit.vgap(6),
                addressLabel,
                UiKit.vgap(2),
                serverStats);

        JPanel middle = new JPanel(new GridLayout(1, 2, 12, 0));
        middle.setOpaque(false);
        middle.add(approvalPanel);
        middle.add(membersPanel);

        JPanel content = new JPanel(new BorderLayout(0, 10));
        content.setOpaque(false);
        content.add(top, BorderLayout.NORTH);
        content.add(middle, BorderLayout.CENTER);
        content.add(UiKit.logPanel("NHẬT KÝ SERVER", serverLog), BorderLayout.SOUTH);

        return UiKit.card("MÁY CHỦ · BÀI 4 · NHÓM MÔ PHỎNG MULTICAST",
                "Duyệt yêu cầu nhóm rồi chuyển thông điệp bằng UDP unicast tới các thành viên",
                serverBadge, content);
    }

    private void updateAddressLabel() {
        TailscaleNet.Info info = TailscaleNet.detect();
        addressLabel.setText(info.available()
                ? "IP Tailscale của máy: " + info.label()
                : "Chưa bật Tailscale trên máy này.");
    }

    private void refreshApprovals() {
        GroupServer current = server;
        approvalPanel.setApprovals(current == null ? List.of() : current.pendingApprovals());
    }

    private void decideApproval(String id, boolean approved) {
        GroupServer current = server;
        if (current != null) {
            current.decideApproval(id, approved);
        } else {
            refreshApprovals();
        }
    }

    // ------------------------------------------------------------------ server

    private void toggleServer() {
        if (server != null) {
            GroupServer current = server;
            server = null;
            current.close();
            approvalPanel.setApprovals(List.of());
            applyServerState(false, "Đã dừng");
            refreshMembers();
            return;
        }

        int port = UiKit.parsePort(serverPortField.getText());
        if (port < 0) {
            UiKit.appendLog(serverLog, "Lỗi: " + UiKit.portError(serverPortField.getText()));
            UiKit.setBadge(serverBadge, "Cổng không hợp lệ", UiKit.BADGE_RED_BG, UiKit.BADGE_RED_FG);
            serverPortField.requestFocusInWindow();
            return;
        }
        String group;
        try {
            group = GroupProtocol.normalizeMulticastGroup(groupField.getText());
        } catch (AppException e) {
            UiKit.appendLog(serverLog, "Lỗi: " + e.getMessage());
            UiKit.setBadge(serverBadge, "Nhóm không hợp lệ", UiKit.BADGE_RED_BG, UiKit.BADGE_RED_FG);
            groupField.requestFocusInWindow();
            return;
        }
        int groupPort = UiKit.parsePort(groupPortField.getText());
        if (groupPort < 0) {
            UiKit.appendLog(serverLog, "Lỗi: " + UiKit.portError(groupPortField.getText()));
            UiKit.setBadge(serverBadge, "Cổng nhóm không hợp lệ", UiKit.BADGE_RED_BG, UiKit.BADGE_RED_FG);
            groupPortField.requestFocusInWindow();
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
        GroupServer candidate;
        try {
            maxWorkers = workers;
            candidate = new GroupServer(bindAddress, port, workers, group, groupPort,
                    new GroupServer.Listener() {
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
                            SwingUtilities.invokeLater(GroupServerPanel.this::refreshApprovals);
                        }

                        @Override
                        public void onMembersChanged() {
                            SwingUtilities.invokeLater(GroupServerPanel.this::refreshMembers);
                        }
                    });
            candidate.start();
            server = candidate;
            groupField.setText(group);
            updateServerStats(0);
            refreshMembers();
        } catch (IOException | RuntimeException e) {
            String message = UdpText.errorMessage(e);
            String friendly = e instanceof IOException
                    ? "Không thể mở cổng " + port + " trên " + bindAddress.getHostAddress()
                            + " (" + message + "). Cổng có thể đang được dùng."
                    : "Cấu hình nhóm không hợp lệ: " + message;
            UiKit.appendLog(serverLog, "Không thể khởi động server: " + friendly);
            UiKit.setBadge(serverBadge, "Không khởi động được", UiKit.BADGE_RED_BG, UiKit.BADGE_RED_FG);
            serverPortField.setEnabled(true);
            workerSpinner.setEnabled(true);
            groupField.setEnabled(true);
            groupPortField.setEnabled(true);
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
            groupField.setEnabled(false);
            groupPortField.setEnabled(false);
        } else {
            UiKit.setBadge(serverBadge, "Chưa chạy", UiKit.BADGE_GRAY_BG, UiKit.MUTED);
            toggleServerButton.setText("Bắt đầu server");
            toggleServerButton.setBackground(UiKit.PRIMARY);
            toggleServerButton.setForeground(Color.WHITE);
            serverPortField.setEnabled(true);
            workerSpinner.setEnabled(true);
            groupField.setEnabled(true);
            groupPortField.setEnabled(true);
            updateServerStats(0);
        }
    }

    private void updateServerStats(int active) {
        serverStats.setText("Đang xử lý: " + active + " · Tối đa " + maxWorkers + " luồng");
    }

    private void refreshMembers() {
        GroupServer current = server;
        if (current == null) {
            membersArea.setText("Server chưa chạy. Nhóm sẽ mở khi bấm Bắt đầu server.");
            return;
        }
        List<GroupServer.Member> members = current.membersSnapshot();
        if (members.isEmpty()) {
            membersArea.setText("Nhóm " + current.groupLabel() + " chưa có thành viên nào.");
            return;
        }
        StringBuilder text = new StringBuilder();
        text.append("Nhóm ").append(current.groupLabel()).append(" · ").append(members.size())
                .append(" thành viên\n");
        for (GroupServer.Member member : members) {
            text.append("• ").append(member.name()).append(" · ")
                    .append(describe(member.address())).append(" · tham gia ")
                    .append(LocalTime.ofInstant(java.time.Instant.ofEpochMilli(member.joinedAt()),
                            java.time.ZoneId.systemDefault()).format(TIME_FORMAT))
                    .append("\n");
        }
        membersArea.setText(text.toString());
        membersArea.setCaretPosition(0);
    }

    private static String describe(java.net.SocketAddress address) {
        if (address instanceof java.net.InetSocketAddress inet) {
            return inet.getAddress().getHostAddress() + ":" + inet.getPort();
        }
        return String.valueOf(address);
    }

    @Override
    public void close() {
        GroupServer current = server;
        server = null;
        if (current != null) {
            current.close();
        }
    }
}
