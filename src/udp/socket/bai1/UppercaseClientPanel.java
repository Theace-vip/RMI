package udp.socket.bai1;

import java.awt.BorderLayout;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutionException;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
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
 * Giao diện MÁY KHÁCH Bài 1: gửi chuỗi cần in hoa tới server Tailscale và chờ duyệt.
 */
public final class UppercaseClientPanel extends JPanel {

    private final JTextField hostField = UiKit.textField(TailscaleNet.defaultServerHost());
    private final JTextField clientPortField = UiKit.textField("5001");
    private final JTextField inputField = UiKit.textField("");
    private final JButton sendButton = UiKit.button("Gửi tới server", UiKit.ButtonStyle.PRIMARY);
    private final JLabel statusBadge = UiKit.badge("Sẵn sàng", UiKit.BADGE_GRAY_BG, UiKit.MUTED);
    private final JTextArea resultArea = UiKit.resultArea();
    private final JTextArea clientLog = UiKit.logArea();

    public UppercaseClientPanel() {
        super(new BorderLayout(0, 12));
        setBackground(UiKit.BG);
        setBorder(new EmptyBorder(14, 16, 14, 16));

        add(buildIntro(), BorderLayout.NORTH);
        add(buildCard(), BorderLayout.CENTER);

        sendButton.addActionListener(event -> sendRequest());
        inputField.addActionListener(event -> {
            if (sendButton.isEnabled()) {
                sendButton.doClick();
            }
        });
        UiKit.setResult(resultArea, "Kết quả in hoa sẽ hiển thị tại đây sau khi server duyệt.", false);
    }

    private JPanel buildIntro() {
        JPanel intro = new JPanel(new BorderLayout(0, 4));
        intro.setOpaque(false);
        intro.add(UiKit.title("Bài 1 · Máy khách gửi chuỗi in hoa (qua Tailscale)"), BorderLayout.NORTH);
        intro.add(UiKit.subtitle("Nhập IP Tailscale của máy chủ. Yêu cầu được gửi tới server và chỉ xử lý sau khi "
                + "người vận hành server bấm Duyệt."), BorderLayout.CENTER);
        return intro;
    }

    private JPanel buildCard() {
        JPanel top = UiKit.vertical(
                UiKit.row("Địa chỉ server (Tailscale)", hostField, "Cổng", clientPortField),
                UiKit.row("Chuỗi cần in hoa", inputField),
                UiKit.buttonRow(sendButton));

        JPanel resultPanel = new JPanel(new BorderLayout(0, 6));
        resultPanel.setOpaque(false);
        resultPanel.add(UiKit.sectionLabel("KẾT QUẢ TRẢ VỀ"), BorderLayout.NORTH);
        JScrollPane resultScroll = UiKit.resultScroll(resultArea);
        resultPanel.add(resultScroll, BorderLayout.CENTER);

        JPanel content = new JPanel(new BorderLayout(0, 12));
        content.setOpaque(false);
        content.add(top, BorderLayout.NORTH);
        content.add(resultPanel, BorderLayout.CENTER);
        content.add(UiKit.logPanel("NHẬT KÝ CLIENT", clientLog), BorderLayout.SOUTH);

        return UiKit.card("MÁY KHÁCH · BÀI 1 · IN HOA CHUỖI",
                "Gửi yêu cầu tới server, chờ người vận hành server duyệt rồi nhận kết quả",
                statusBadge, content);
    }

    private void sendRequest() {
        if (!sendButton.isEnabled()) {
            return;
        }
        String host = hostField.getText().trim();
        try {
            TailscaleNet.resolveServer(host);
        } catch (AppException e) {
            showError(e.getMessage());
            hostField.requestFocusInWindow();
            return;
        }
        int port = UiKit.parsePort(clientPortField.getText());
        if (port < 0) {
            showError(UiKit.portError(clientPortField.getText()));
            clientPortField.requestFocusInWindow();
            return;
        }
        String text = inputField.getText();
        if (text.isEmpty()) {
            showError("Chuỗi không được để trống.");
            inputField.requestFocusInWindow();
            return;
        }
        if (text.getBytes(StandardCharsets.UTF_8).length > UppercaseProtocol.MAX_TEXT_BYTES) {
            showError("Chuỗi quá dài: tối đa " + UppercaseProtocol.MAX_TEXT_BYTES + " byte UTF-8.");
            return;
        }

        sendButton.setEnabled(false);
        UiKit.setResult(resultArea, "Đang gửi yêu cầu tới " + host + ":" + port + "...", false);
        UiKit.appendLog(clientLog, "→ Gửi yêu cầu in hoa \"" + UdpText.preview(text, 70) + "\" tới "
                + host + ":" + port);

        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() throws Exception {
                return UppercaseClient.uppercase(host, port, text, action -> SwingUtilities.invokeLater(() -> {
                    ClientStatus.pending(statusBadge);
                    UiKit.setResult(resultArea,
                            "Server đã nhận yêu cầu. Đang chờ người vận hành server bấm Duyệt...", false);
                    UiKit.appendLog(clientLog, "… Đang chờ server duyệt: " + action);
                }));
            }

            @Override
            protected void done() {
                try {
                    String upper = get();
                    ClientStatus.done(statusBadge);
                    UiKit.setResult(resultArea, upper, false);
                    UiKit.appendLog(clientLog, "← Server đã duyệt và trả kết quả: \""
                            + UdpText.preview(upper, 80) + "\"");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    ClientStatus.failed(statusBadge);
                    UiKit.setResult(resultArea, "LỖI\nTác vụ đã bị ngắt.", true);
                } catch (ExecutionException e) {
                    String error = UdpText.errorMessage(e.getCause());
                    ClientStatus.fail(statusBadge, error);
                    UiKit.setResult(resultArea, "LỖI\n" + error, true);
                    UiKit.appendLog(clientLog, "Lỗi: " + error);
                } finally {
                    sendButton.setEnabled(true);
                }
            }
        }.execute();
    }

    private void showError(String error) {
        ClientStatus.failed(statusBadge);
        UiKit.setResult(resultArea, "LỖI\n" + error, true);
        UiKit.appendLog(clientLog, "Lỗi: " + error);
    }
}
