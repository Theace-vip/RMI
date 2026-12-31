package udp.socket.bai3;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.io.IOException;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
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
 * Giao diện MÁY CHỦ Bài 3: FTP mô phỏng trên UDP, mọi thao tác của client (xem
 * danh sách, tải lên, tải xuống) đều phải được người vận hành duyệt.
 */
public final class FtpServerPanel extends JPanel implements AutoCloseable {

    private static final Color FILES_BG = new Color(0xF8FAFC);

    private final JTextField serverPortField = UiKit.textField("5003");
    private final JSpinner workerSpinner = UiKit.workerSpinner(4);
    private final JTextField serverDirField = UiKit.textField("udp_ftp_files");
    private final JButton toggleServerButton = UiKit.button("Bắt đầu server", UiKit.ButtonStyle.PRIMARY);
    private final JButton refreshServerFilesButton = UiKit.button("Làm mới", UiKit.ButtonStyle.SECONDARY);
    private final JLabel serverBadge = UiKit.badge("Chưa chạy", UiKit.BADGE_GRAY_BG, UiKit.MUTED);
    private final JLabel addressLabel = UiKit.subtitle("");
    private final JLabel serverStats = UiKit.subtitle("Đang xử lý: 0 · Tối đa 4 luồng");
    private final JTextArea serverFilesArea = createFilesArea();
    private final ApprovalListPanel approvalPanel = new ApprovalListPanel(this::decideApproval);
    private final JTextArea serverLog = UiKit.logArea();

    private FtpServer server;
    private int maxWorkers = 4;

    public FtpServerPanel() {
        super(new BorderLayout(0, 12));
        setBackground(UiKit.BG);
        setBorder(new EmptyBorder(14, 16, 14, 16));

        add(buildIntro(), BorderLayout.NORTH);
        add(buildCard(), BorderLayout.CENTER);

        toggleServerButton.addActionListener(event -> toggleServer());
        refreshServerFilesButton.addActionListener(event -> refreshServerFiles());
        updateAddressLabel();
        refreshServerFiles();
    }

    private static JTextArea createFilesArea() {
        JTextArea area = new JTextArea(4, 18);
        area.setEditable(false);
        area.setFont(UiKit.FONT_LOG);
        area.setForeground(UiKit.TEXT);
        area.setBackground(FILES_BG);
        area.setBorder(new EmptyBorder(8, 9, 8, 9));
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        return area;
    }

    private JPanel buildIntro() {
        JPanel intro = new JPanel(new BorderLayout(0, 4));
        intro.setOpaque(false);
        intro.add(UiKit.title("Bài 3 · Máy chủ FTP mô phỏng trên UDP (có duyệt)"), BorderLayout.NORTH);
        intro.add(UiKit.subtitle("Client xem danh sách, tải lên hoặc tải xuống đều phải được người vận hành bấm Duyệt. "
                + "Sau khi duyệt, các khối dữ liệu đi theo mã phiên (tải lên) hoặc mã token (tải xuống) "
                + "mà server đã cấp. Server chỉ nghe trên IP Tailscale."), BorderLayout.CENTER);
        return intro;
    }

    private JPanel buildCard() {
        workerSpinner.setPreferredSize(new Dimension(90, 34));

        JScrollPane filesScroll = new JScrollPane(serverFilesArea);
        filesScroll.setBorder(new LineBorder(UiKit.BORDER, 1, true));
        filesScroll.getViewport().setBackground(FILES_BG);
        filesScroll.setPreferredSize(new Dimension(200, 82));
        JPanel filesPanel = new JPanel(new BorderLayout(0, 5));
        filesPanel.setOpaque(false);
        filesPanel.add(UiKit.sectionLabel("TỆP TRONG THƯ MỤC SERVER"), BorderLayout.NORTH);
        filesPanel.add(filesScroll, BorderLayout.CENTER);

        JPanel top = UiKit.vertical(
                UiKit.row("Cổng lắng nghe", serverPortField, "Số luồng xử lý", workerSpinner),
                UiKit.row("Thư mục lưu tệp", serverDirField),
                UiKit.buttonRow(toggleServerButton, refreshServerFilesButton),
                UiKit.vgap(6),
                addressLabel,
                UiKit.vgap(2),
                serverStats);

        JPanel middle = new JPanel(new GridLayout(1, 2, 12, 0));
        middle.setOpaque(false);
        middle.add(approvalPanel);
        middle.add(filesPanel);

        JPanel content = new JPanel(new BorderLayout(0, 10));
        content.setOpaque(false);
        content.add(top, BorderLayout.NORTH);
        content.add(middle, BorderLayout.CENTER);
        content.add(UiKit.logPanel("NHẬT KÝ SERVER", serverLog), BorderLayout.SOUTH);

        return UiKit.card("MÁY CHỦ · BÀI 3 · FTP UDP",
                "Lưu tệp trong thư mục cục bộ, duyệt từng thao tác của client", serverBadge, content);
    }

    private void updateAddressLabel() {
        TailscaleNet.Info info = TailscaleNet.detect();
        addressLabel.setText(info.available()
                ? "IP Tailscale của máy: " + info.label()
                : "Chưa bật Tailscale trên máy này.");
    }

    private void refreshApprovals() {
        FtpServer current = server;
        approvalPanel.setApprovals(current == null ? List.of() : current.pendingApprovals());
    }

    private void decideApproval(String id, boolean approved) {
        FtpServer current = server;
        if (current != null) {
            current.decideApproval(id, approved);
        } else {
            refreshApprovals();
        }
    }

    // ------------------------------------------------------------------ server

    private void toggleServer() {
        if (server != null) {
            FtpServer current = server;
            server = null;
            current.close();
            approvalPanel.setApprovals(List.of());
            applyServerState(false, "Đã dừng");
            refreshServerFiles();
            return;
        }

        int port = UiKit.parsePort(serverPortField.getText());
        if (port < 0) {
            UiKit.appendLog(serverLog, "Lỗi: " + UiKit.portError(serverPortField.getText()));
            UiKit.setBadge(serverBadge, "Cổng không hợp lệ", UiKit.BADGE_RED_BG, UiKit.BADGE_RED_FG);
            serverPortField.requestFocusInWindow();
            return;
        }
        String dirText = serverDirField.getText().trim();
        if (dirText.isEmpty()) {
            UiKit.appendLog(serverLog, "Lỗi: Thư mục lưu tệp không được để trống.");
            UiKit.setBadge(serverBadge, "Thiếu thư mục", UiKit.BADGE_RED_BG, UiKit.BADGE_RED_FG);
            serverDirField.requestFocusInWindow();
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
        FtpServer candidate = null;
        try {
            Path root = Paths.get(dirText).toAbsolutePath().normalize();
            maxWorkers = workers;
            candidate = new FtpServer(bindAddress, root, port, workers, new FtpServer.Listener() {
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
                    SwingUtilities.invokeLater(FtpServerPanel.this::refreshApprovals);
                }

                @Override
                public void onFilesChanged() {
                    SwingUtilities.invokeLater(FtpServerPanel.this::refreshServerFiles);
                }
            });
            candidate.start();
            server = candidate;
            serverDirField.setText(root.toString());
            updateServerStats(0);
            refreshServerFiles();
        } catch (IOException | RuntimeException e) {
            if (candidate != null) {
                candidate.close();
            }
            String friendly = e instanceof IOException
                    ? "Không thể khởi động server FTP: " + UdpText.errorMessage(e)
                    : "Đường dẫn hoặc cấu hình không hợp lệ: " + UdpText.errorMessage(e);
            UiKit.appendLog(serverLog, friendly);
            UiKit.setBadge(serverBadge, "Không khởi động được", UiKit.BADGE_RED_BG, UiKit.BADGE_RED_FG);
            serverDirField.setEnabled(true);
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
            serverDirField.setEnabled(false);
        } else {
            UiKit.setBadge(serverBadge, "Chưa chạy", UiKit.BADGE_GRAY_BG, UiKit.MUTED);
            toggleServerButton.setText("Bắt đầu server");
            toggleServerButton.setBackground(UiKit.PRIMARY);
            toggleServerButton.setForeground(Color.WHITE);
            serverPortField.setEnabled(true);
            workerSpinner.setEnabled(true);
            serverDirField.setEnabled(true);
            updateServerStats(0);
        }
    }

    private void updateServerStats(int active) {
        serverStats.setText("Đang xử lý: " + active + " · Tối đa " + maxWorkers + " luồng");
    }

    private void refreshServerFiles() {
        Path directory;
        if (server != null) {
            directory = server.getRoot();
        } else {
            String raw = serverDirField.getText().trim();
            if (raw.isEmpty()) {
                serverFilesArea.setText("Chưa cấu hình thư mục lưu tệp.");
                return;
            }
            try {
                directory = Paths.get(raw).toAbsolutePath().normalize();
            } catch (InvalidPathException e) {
                serverFilesArea.setText("Đường dẫn thư mục không hợp lệ.");
                return;
            }
        }

        if (!Files.isDirectory(directory)) {
            serverFilesArea.setText("Thư mục chưa tồn tại.\nServer sẽ tạo thư mục này khi khởi động.");
            return;
        }
        try (Stream<Path> stream = Files.list(directory)) {
            List<Path> files = stream
                    .filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                    .filter(path -> FtpProtocol.checkFileName(path.getFileName().toString()) == null)
                    .sorted(Comparator.comparing(path -> path.getFileName().toString(),
                            String.CASE_INSENSITIVE_ORDER))
                    .limit(FtpProtocol.MAX_LIST_FILES + 1L)
                    .toList();
            boolean truncated = files.size() > FtpProtocol.MAX_LIST_FILES;
            List<Path> limited = truncated ? files.subList(0, FtpProtocol.MAX_LIST_FILES) : files;
            if (limited.isEmpty()) {
                serverFilesArea.setText("Thư mục trống.");
                return;
            }
            StringBuilder text = new StringBuilder();
            for (Path path : limited) {
                long size;
                try {
                    size = Files.size(path);
                } catch (IOException e) {
                    size = -1L;
                }
                text.append(path.getFileName())
                        .append("  ·  ")
                        .append(FtpProtocol.formatSize(size))
                        .append("\n");
            }
            if (truncated) {
                text.append("... (danh sách đã giới hạn)\n");
            }
            serverFilesArea.setText(text.toString());
            serverFilesArea.setCaretPosition(0);
        } catch (IOException e) {
            serverFilesArea.setText("Không đọc được thư mục: " + UdpText.errorMessage(e));
        }
    }

    @Override
    public void close() {
        FtpServer current = server;
        server = null;
        if (current != null) {
            current.close();
        }
    }
}
