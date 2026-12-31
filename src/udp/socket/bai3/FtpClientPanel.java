package udp.socket.bai3;

import java.awt.BorderLayout;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.concurrent.ExecutionException;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.border.EmptyBorder;
import udp.socket.common.AppException;
import udp.socket.common.TailscaleNet;
import udp.socket.common.UdpText;
import udp.socket.ui.ClientStatus;
import udp.socket.ui.UiKit;

/**
 * Giao diện MÁY KHÁCH Bài 3: FTP mô phỏng trên UDP. Xem danh sách, tải lên và tải
 * xuống đều gửi yêu cầu tới server Tailscale và chờ người vận hành server duyệt.
 */
public final class FtpClientPanel extends JPanel {

    private final JTextField hostField = UiKit.textField(TailscaleNet.defaultServerHost());
    private final JTextField clientPortField = UiKit.textField("5003");
    private final JTextField uploadPathField = UiKit.textField("");
    private final JButton chooseFileButton = UiKit.button("Chọn tệp...", UiKit.ButtonStyle.SECONDARY);
    private final JButton uploadButton = UiKit.button("Tải lên", UiKit.ButtonStyle.PRIMARY);
    private final JProgressBar uploadProgress = UiKit.progressBar("Chưa tải lên");
    private final JComboBox<RemoteFile> downloadCombo = new JComboBox<>();
    private final JButton refreshRemoteButton = UiKit.button("Làm mới", UiKit.ButtonStyle.SECONDARY);
    private final JButton downloadButton = UiKit.button("Tải xuống", UiKit.ButtonStyle.PRIMARY);
    private final JProgressBar downloadProgress = UiKit.progressBar("Chưa tải xuống");
    private final JLabel statusBadge = UiKit.badge("Sẵn sàng", UiKit.BADGE_GRAY_BG, UiKit.MUTED);
    private final JTextArea clientLog = UiKit.logArea();

    private boolean busy = false;
    private File lastChooserDirectory = new File(System.getProperty("user.home", "."));

    public FtpClientPanel() {
        super(new BorderLayout(0, 12));
        setBackground(UiKit.BG);
        setBorder(new EmptyBorder(14, 16, 14, 16));

        UiKit.styleCombo(downloadCombo);

        add(buildIntro(), BorderLayout.NORTH);
        add(buildCard(), BorderLayout.CENTER);

        chooseFileButton.addActionListener(event -> chooseFile());
        uploadButton.addActionListener(event -> uploadSelectedFile());
        refreshRemoteButton.addActionListener(event -> refreshRemoteFiles());
        downloadButton.addActionListener(event -> downloadSelectedFile());

        UiKit.appendLog(clientLog, "Sẵn sàng. Nhập IP Tailscale của server rồi bấm Làm mới để gửi yêu cầu xem danh sách tệp.");
    }

    private JPanel buildIntro() {
        JPanel intro = new JPanel(new BorderLayout(0, 4));
        intro.setOpaque(false);
        intro.add(UiKit.title("Bài 3 · Máy khách FTP mô phỏng trên UDP (qua Tailscale)"), BorderLayout.NORTH);
        intro.add(UiKit.subtitle("Mỗi thao tác (xem danh sách, tải lên, tải xuống) gửi yêu cầu tới server và chỉ thực hiện "
                + "sau khi người vận hành server bấm Duyệt. Tệp nhận về nằm trong thư mục udp_ftp_downloads."),
                BorderLayout.CENTER);
        return intro;
    }

    private JPanel buildCard() {
        JPanel uploadFileRow = new JPanel(new BorderLayout(8, 0));
        uploadFileRow.setOpaque(false);
        uploadFileRow.add(uploadPathField, BorderLayout.CENTER);
        uploadFileRow.add(chooseFileButton, BorderLayout.EAST);

        JPanel uploadActionRow = UiKit.actionWithProgress(uploadButton, uploadProgress);

        JPanel downloadFileRow = new JPanel(new BorderLayout(8, 0));
        downloadFileRow.setOpaque(false);
        downloadFileRow.add(downloadCombo, BorderLayout.CENTER);
        downloadFileRow.add(refreshRemoteButton, BorderLayout.EAST);

        JPanel downloadActionRow = UiKit.actionWithProgress(downloadButton, downloadProgress);

        JPanel top = UiKit.vertical(
                UiKit.row("Địa chỉ server (Tailscale)", hostField, "Cổng", clientPortField),
                UiKit.sectionLabel("TẢI LÊN SERVER"),
                UiKit.vgap(4),
                UiKit.row("Tệp cần gửi", uploadFileRow),
                uploadActionRow,
                UiKit.vgap(10),
                UiKit.sectionLabel("TẢI XUỐNG TỪ SERVER"),
                UiKit.vgap(4),
                UiKit.row("Tệp trên server", downloadFileRow),
                downloadActionRow);

        JPanel content = new JPanel(new BorderLayout(0, 10));
        content.setOpaque(false);
        content.add(top, BorderLayout.NORTH);
        content.add(UiKit.logPanel("NHẬT KÝ CLIENT", clientLog), BorderLayout.CENTER);

        return UiKit.card("MÁY KHÁCH · BÀI 3 · FTP UDP",
                "Gửi yêu cầu tới server, chờ duyệt rồi truyền tệp theo từng khối 8 KB",
                statusBadge, content);
    }

    // ------------------------------------------------------------------ helpers

    private record Endpoint(String host, int port) {
    }

    private Endpoint requireEndpoint() {
        String host = hostField.getText().trim();
        try {
            TailscaleNet.resolveServer(host);
        } catch (AppException e) {
            showClientError(e.getMessage());
            hostField.requestFocusInWindow();
            return null;
        }
        int port = UiKit.parsePort(clientPortField.getText());
        if (port < 0) {
            showClientError(UiKit.portError(clientPortField.getText()));
            clientPortField.requestFocusInWindow();
            return null;
        }
        return new Endpoint(host, port);
    }

    private void setBusy(boolean value) {
        busy = value;
        chooseFileButton.setEnabled(!value);
        uploadButton.setEnabled(!value);
        uploadPathField.setEnabled(!value);
        refreshRemoteButton.setEnabled(!value);
        downloadButton.setEnabled(!value);
        downloadCombo.setEnabled(!value);
    }

    private void showClientError(String error) {
        ClientStatus.failed(statusBadge);
        UiKit.appendLog(clientLog, "Lỗi: " + error);
    }

    private static int percent(long done, long total) {
        if (total <= 0) {
            return 0;
        }
        double ratio = (double) done / (double) total;
        return (int) Math.max(0, Math.min(100, Math.round(ratio * 100.0)));
    }

    private FtpClient.Listener ftpListener(JProgressBar progress) {
        return new FtpClient.Listener() {
            @Override
            public void onLog(String message) {
                SwingUtilities.invokeLater(() -> UiKit.appendLog(clientLog, message));
            }

            @Override
            public void onProgress(long done, long total) {
                int value = percent(done, total);
                SwingUtilities.invokeLater(() -> {
                    progress.setValue(value);
                    progress.setString(value + "%");
                });
            }

            @Override
            public void onPending(String action) {
                SwingUtilities.invokeLater(() -> {
                    ClientStatus.pending(statusBadge);
                    UiKit.appendLog(clientLog, "… Đang chờ server duyệt: " + action);
                });
            }
        };
    }

    // ------------------------------------------------------------------ actions

    private void chooseFile() {
        String current = uploadPathField.getText().trim();
        if (!current.isEmpty()) {
            try {
                Path parent = Paths.get(current).toAbsolutePath().getParent();
                if (parent != null && Files.isDirectory(parent)) {
                    lastChooserDirectory = parent.toFile();
                }
            } catch (InvalidPathException ignored) {
                // Giữ thư mục chọn tệp lần trước.
            }
        }
        JFileChooser chooser = new JFileChooser(lastChooserDirectory);
        chooser.setDialogTitle("Chọn tệp để tải lên server");
        chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            File selected = chooser.getSelectedFile();
            if (selected != null) {
                uploadPathField.setText(selected.getAbsolutePath());
                File parent = selected.getParentFile();
                if (parent != null) {
                    lastChooserDirectory = parent;
                }
                uploadProgress.setValue(0);
                uploadProgress.setString("Chưa tải lên");
            }
        }
    }

    private void refreshRemoteFiles() {
        if (busy) {
            return;
        }
        Endpoint endpoint = requireEndpoint();
        if (endpoint == null) {
            return;
        }

        setBusy(true);
        ClientStatus.pending(statusBadge);
        UiKit.appendLog(clientLog, "→ Gửi yêu cầu xem danh sách tệp tới "
                + endpoint.host() + ":" + endpoint.port());

        new SwingWorker<List<RemoteFile>, Void>() {
            @Override
            protected List<RemoteFile> doInBackground() throws Exception {
                try (FtpClient client = new FtpClient(endpoint.host(), endpoint.port())) {
                    return client.listFiles(ftpListener(downloadProgress));
                }
            }

            @Override
            protected void done() {
                try {
                    List<RemoteFile> files = get();
                    ClientStatus.done(statusBadge);
                    downloadCombo.removeAllItems();
                    for (RemoteFile file : files) {
                        downloadCombo.addItem(file);
                    }
                    if (files.isEmpty()) {
                        UiKit.appendLog(clientLog, "← Server không có tệp nào trong thư mục.");
                    } else {
                        downloadCombo.setSelectedIndex(0);
                        UiKit.appendLog(clientLog, "← Server đã duyệt. Nhận danh sách: " + files.size() + " tệp.");
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    ClientStatus.failed(statusBadge);
                    UiKit.appendLog(clientLog, "Tác vụ lấy danh sách đã bị ngắt.");
                } catch (ExecutionException e) {
                    String error = UdpText.errorMessage(e.getCause());
                    ClientStatus.fail(statusBadge, error);
                    UiKit.appendLog(clientLog, "Lỗi lấy danh sách: " + error);
                } finally {
                    setBusy(false);
                }
            }
        }.execute();
    }

    private void uploadSelectedFile() {
        if (busy) {
            return;
        }
        String rawPath = uploadPathField.getText().trim();
        if (rawPath.isEmpty()) {
            showClientError("Hãy chọn tệp cần tải lên.");
            return;
        }
        Path source;
        try {
            source = Paths.get(rawPath).toAbsolutePath().normalize();
        } catch (InvalidPathException e) {
            showClientError("Đường dẫn tệp không hợp lệ.");
            return;
        }
        if (!Files.isRegularFile(source)) {
            showClientError("Tệp nguồn không tồn tại hoặc không phải tệp thường.");
            return;
        }
        String fileName = source.getFileName().toString();
        String nameError = FtpProtocol.checkFileName(fileName);
        if (nameError != null) {
            showClientError(nameError);
            return;
        }
        long fileSize;
        try {
            fileSize = Files.size(source);
        } catch (IOException e) {
            showClientError("Không đọc được tệp nguồn: " + UdpText.errorMessage(e));
            return;
        }
        if (fileSize > FtpProtocol.MAX_FILE_SIZE) {
            showClientError("Tệp vượt quá giới hạn " + FtpProtocol.formatSize(FtpProtocol.MAX_FILE_SIZE) + ".");
            return;
        }
        Endpoint endpoint = requireEndpoint();
        if (endpoint == null) {
            return;
        }

        setBusy(true);
        uploadProgress.setValue(0);
        uploadProgress.setString("0%");
        ClientStatus.pending(statusBadge);
        UiKit.appendLog(clientLog, "→ Gửi yêu cầu tải lên \"" + fileName + "\" ("
                + FtpProtocol.formatSize(fileSize) + ") tới " + endpoint.host() + ":" + endpoint.port());

        FtpClient.Listener listener = ftpListener(uploadProgress);

        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                try (FtpClient client = new FtpClient(endpoint.host(), endpoint.port())) {
                    client.upload(source, listener);
                }
                return null;
            }

            @Override
            protected void done() {
                boolean succeeded = false;
                try {
                    get();
                    succeeded = true;
                    ClientStatus.done(statusBadge);
                    uploadProgress.setValue(100);
                    uploadProgress.setString("Hoàn tất");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    ClientStatus.failed(statusBadge);
                    uploadProgress.setString("Đã hủy");
                    UiKit.appendLog(clientLog, "Tác vụ tải lên đã bị ngắt.");
                } catch (ExecutionException e) {
                    String error = UdpText.errorMessage(e.getCause());
                    ClientStatus.fail(statusBadge, error);
                    uploadProgress.setValue(0);
                    uploadProgress.setString("Thất bại");
                    UiKit.appendLog(clientLog, "Lỗi tải lên: " + error);
                } finally {
                    setBusy(false);
                    if (succeeded) {
                        refreshRemoteFiles();
                    }
                }
            }
        }.execute();
    }

    private void downloadSelectedFile() {
        if (busy) {
            return;
        }
        RemoteFile selected = (RemoteFile) downloadCombo.getSelectedItem();
        if (selected == null) {
            showClientError("Chưa có tệp để tải xuống. Hãy bấm Làm mới để gửi yêu cầu lấy danh sách từ server.");
            return;
        }
        Endpoint endpoint = requireEndpoint();
        if (endpoint == null) {
            return;
        }

        Path downloadDirectory = Paths.get("udp_ftp_downloads").toAbsolutePath().normalize();
        setBusy(true);
        downloadProgress.setValue(0);
        downloadProgress.setString("0%");
        ClientStatus.pending(statusBadge);
        UiKit.appendLog(clientLog, "→ Gửi yêu cầu tải xuống \"" + selected.name() + "\" ("
                + FtpProtocol.formatSize(selected.size()) + ") từ "
                + endpoint.host() + ":" + endpoint.port());

        FtpClient.Listener listener = ftpListener(downloadProgress);

        new SwingWorker<Path, Void>() {
            @Override
            protected Path doInBackground() throws Exception {
                try (FtpClient client = new FtpClient(endpoint.host(), endpoint.port())) {
                    return client.download(selected.name(), downloadDirectory, listener);
                }
            }

            @Override
            protected void done() {
                try {
                    Path saved = get();
                    ClientStatus.done(statusBadge);
                    downloadProgress.setValue(100);
                    downloadProgress.setString("Hoàn tất");
                    UiKit.appendLog(clientLog, "← Đã lưu tệp: " + saved);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    ClientStatus.failed(statusBadge);
                    downloadProgress.setString("Đã hủy");
                    UiKit.appendLog(clientLog, "Tác vụ tải xuống đã bị ngắt.");
                } catch (ExecutionException e) {
                    String error = UdpText.errorMessage(e.getCause());
                    ClientStatus.fail(statusBadge, error);
                    downloadProgress.setValue(0);
                    downloadProgress.setString("Thất bại");
                    UiKit.appendLog(clientLog, "Lỗi tải xuống: " + error);
                } finally {
                    setBusy(false);
                }
            }
        }.execute();
    }
}
