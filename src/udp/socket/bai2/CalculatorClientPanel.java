package udp.socket.bai2;

import java.awt.BorderLayout;
import java.util.concurrent.ExecutionException;
import javax.swing.JButton;
import javax.swing.JComboBox;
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
 * Giao diện MÁY KHÁCH Bài 2: gửi phép tính hai số nguyên tới server Tailscale và
 * chờ người vận hành server duyệt.
 */
public final class CalculatorClientPanel extends JPanel {

    private final JTextField hostField = UiKit.textField(TailscaleNet.defaultServerHost());
    private final JTextField clientPortField = UiKit.textField("5002");
    private final JTextField firstField = UiKit.textField("12");
    private final JComboBox<String> operatorCombo = new JComboBox<>(new String[]{"+", "-", "*", "/"});
    private final JTextField secondField = UiKit.textField("8");
    private final JButton sendButton = UiKit.button("Gửi phép tính", UiKit.ButtonStyle.PRIMARY);
    private final JLabel statusBadge = UiKit.badge("Sẵn sàng", UiKit.BADGE_GRAY_BG, UiKit.MUTED);
    private final JTextArea resultArea = UiKit.resultArea();
    private final JTextArea clientLog = UiKit.logArea();

    public CalculatorClientPanel() {
        super(new BorderLayout(0, 12));
        setBackground(UiKit.BG);
        setBorder(new EmptyBorder(14, 16, 14, 16));

        UiKit.styleCombo(operatorCombo);
        operatorCombo.setPreferredSize(new java.awt.Dimension(80, 34));

        add(buildIntro(), BorderLayout.NORTH);
        add(buildCard(), BorderLayout.CENTER);

        sendButton.addActionListener(event -> sendRequest());
        secondField.addActionListener(event -> {
            if (sendButton.isEnabled()) {
                sendButton.doClick();
            }
        });
        UiKit.setResult(resultArea, "Kết quả phép tính sẽ hiển thị tại đây sau khi server duyệt.", false);
    }

    private JPanel buildIntro() {
        JPanel intro = new JPanel(new BorderLayout(0, 4));
        intro.setOpaque(false);
        intro.add(UiKit.title("Bài 2 · Máy khách tính toán số nguyên (qua Tailscale)"), BorderLayout.NORTH);
        intro.add(UiKit.subtitle("Nhập IP Tailscale của máy chủ, hai số nguyên và phép toán. Server chỉ tính khi "
                + "người vận hành server bấm Duyệt."), BorderLayout.CENTER);
        return intro;
    }

    private JPanel buildCard() {
        JPanel top = UiKit.vertical(
                UiKit.row("Địa chỉ server (Tailscale)", hostField, "Cổng", clientPortField),
                UiKit.row("Số thứ nhất", firstField, "Phép toán", operatorCombo,
                        "Số thứ hai", secondField),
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

        return UiKit.card("MÁY KHÁCH · BÀI 2 · MÁY TÍNH",
                "Gửi phép tính tới server, chờ duyệt rồi nhận kết quả", statusBadge, content);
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
        int first;
        try {
            first = Integer.parseInt(firstField.getText().trim());
        } catch (NumberFormatException e) {
            showError("Số thứ nhất không hợp lệ. Hãy nhập số nguyên trong khoảng "
                    + Integer.MIN_VALUE + " đến " + Integer.MAX_VALUE + ".");
            firstField.requestFocusInWindow();
            return;
        }
        int second;
        try {
            second = Integer.parseInt(secondField.getText().trim());
        } catch (NumberFormatException e) {
            showError("Số thứ hai không hợp lệ. Hãy nhập số nguyên trong khoảng "
                    + Integer.MIN_VALUE + " đến " + Integer.MAX_VALUE + ".");
            secondField.requestFocusInWindow();
            return;
        }
        Object selected = operatorCombo.getSelectedItem();
        char operator = selected == null ? '+' : ((String) selected).charAt(0);
        if (operator == '/' && second == 0) {
            showError("Không thể chia cho 0.");
            secondField.requestFocusInWindow();
            return;
        }

        String expression = first + " " + operator + " " + second;
        sendButton.setEnabled(false);
        UiKit.setResult(resultArea, "Đang gửi phép tính " + expression + " tới " + host + ":" + port + "...",
                false);
        UiKit.appendLog(clientLog, "→ Gửi yêu cầu tính: " + expression + " tới " + host + ":" + port);

        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() throws Exception {
                return CalculatorClient.calculate(host, port, first, operator, second,
                        action -> SwingUtilities.invokeLater(() -> {
                            ClientStatus.pending(statusBadge);
                            UiKit.setResult(resultArea,
                                    "Server đã nhận yêu cầu. Đang chờ người vận hành server bấm Duyệt...",
                                    false);
                            UiKit.appendLog(clientLog, "… Đang chờ server duyệt: " + action);
                        }));
            }

            @Override
            protected void done() {
                try {
                    String result = get();
                    ClientStatus.done(statusBadge);
                    UiKit.setResult(resultArea, expression + " = " + result, false);
                    UiKit.appendLog(clientLog, "← Server đã duyệt và trả kết quả: " + expression
                            + " = " + result);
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
