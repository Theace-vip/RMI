package udp.socket.bai4;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutionException;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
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
 * Giao diện MÁY KHÁCH Bài 4: gửi yêu cầu tham gia, gửi thông điệp, rời nhóm tới
 * server Tailscale và chờ người vận hành server duyệt. Thông điệp nhóm do server
 * đẩy về được hiển thị trong khung "Thông điệp nhận được".
 */
public final class GroupClientPanel extends JPanel {

    private final JTextField hostField = UiKit.textField(TailscaleNet.defaultServerHost());
    private final JTextField clientPortField = UiKit.textField("5004");
    private final JTextField groupField = UiKit.textField("230.0.0.1");
    private final JTextField groupPortField = UiKit.textField("4446");
    private final JButton toggleJoinButton = UiKit.button("Tham gia nhóm", UiKit.ButtonStyle.PRIMARY);
    private final JLabel statusBadge = UiKit.badge("Chưa tham gia", UiKit.BADGE_GRAY_BG, UiKit.MUTED);
    private final JTextArea eventLog = UiKit.logArea();

    private final JTextArea messageLog = UiKit.logArea();
    private final JTextField messageField = UiKit.textField("");
    private final JButton sendButton = UiKit.button("Gửi thông điệp", UiKit.ButtonStyle.PRIMARY);

    private GroupClient client;
    private boolean messageLogStarted = false;

    public GroupClientPanel() {
        super(new BorderLayout(0, 12));
        setBackground(UiKit.BG);
        setBorder(new EmptyBorder(14, 16, 14, 16));

        messageLog.setForeground(new Color(0x94A3B8));
        messageLog.setText("Chưa có thông điệp. Hãy tham gia nhóm, chờ server duyệt rồi gửi thử từ cửa sổ này "
                + "hoặc một máy khách khác trong cùng tailnet.");
        messageField.setEnabled(false);
        sendButton.setEnabled(false);

        add(buildIntro(), BorderLayout.NORTH);
        add(buildBody(), BorderLayout.CENTER);

        toggleJoinButton.addActionListener(event -> {
            if (client != null) {
                leaveGroup();
            } else {
                joinGroup();
            }
        });
        sendButton.addActionListener(event -> sendMessage());
        messageField.addActionListener(event -> {
            if (sendButton.isEnabled()) {
                sendButton.doClick();
            }
        });
    }

    private JPanel buildIntro() {
        JPanel intro = new JPanel(new BorderLayout(0, 4));
        intro.setOpaque(false);
        intro.add(UiKit.title("Bài 4 · Máy khách nhóm multicast mô phỏng qua server"), BorderLayout.NORTH);
        intro.add(UiKit.subtitle("Tailscale không truyền IP multicast: địa chỉ nhóm và cổng nhóm là định danh phòng logic. "
                + "Mọi yêu cầu tham gia, gửi, rời nhóm đều gửi tới server Tailscale và chờ người vận hành bấm Duyệt."),
                BorderLayout.CENTER);
        return intro;
    }

    private JPanel buildBody() {
        JPanel cards = new JPanel(new GridLayout(1, 2, 14, 0));
        cards.setOpaque(false);
        cards.add(buildConfigCard());
        cards.add(buildMessageCard());
        return cards;
    }

    private JPanel buildConfigCard() {
        JPanel top = UiKit.vertical(
                UiKit.row("Địa chỉ server (Tailscale)", hostField, "Cổng server", clientPortField),
                UiKit.row("Địa chỉ nhóm (logic)", groupField, "Cổng nhóm (logic)", groupPortField),
                UiKit.vgap(4),
                UiKit.buttonRow(toggleJoinButton),
                UiKit.vgap(10),
                UiKit.sectionLabel("RÀNG BUỘC & GHI CHÚ"),
                UiKit.vgap(5),
                UiKit.hint("Địa chỉ nhóm IPv4 multicast từ 224.0.0.0 đến 239.255.255.255 và phải trùng cấu hình của server. "
                        + "Server không gửi gói tin multicast thật: sau khi duyệt, server chuyển thông điệp bằng UDP unicast "
                        + "tới từng thành viên đã tham gia. Thành viên chỉ rời nhóm khi yêu cầu rời được duyệt hoặc khi server dừng."));

        JPanel content = new JPanel(new BorderLayout(0, 10));
        content.setOpaque(false);
        content.add(top, BorderLayout.NORTH);
        content.add(UiKit.logPanel("NHẬT KÝ HOẠT ĐỘNG", eventLog), BorderLayout.CENTER);

        return UiKit.card("MÁY KHÁCH · BÀI 4 · NHÓM MÔ PHỎNG MULTICAST",
                "Tham gia, gửi, rời nhóm đều chờ server duyệt", statusBadge, content);
    }

    private JPanel buildMessageCard() {
        JPanel composer = new JPanel(new BorderLayout(8, 0));
        composer.setOpaque(false);
        composer.add(messageField, BorderLayout.CENTER);
        composer.add(sendButton, BorderLayout.EAST);

        JPanel bottom = new JPanel(new BorderLayout(0, 6));
        bottom.setOpaque(false);
        bottom.add(UiKit.sectionLabel("NỘI DUNG THÔNG ĐIỆP"), BorderLayout.NORTH);
        bottom.add(composer, BorderLayout.CENTER);

        JPanel content = new JPanel(new BorderLayout(0, 10));
        content.setOpaque(false);
        content.add(UiKit.logPanel("THÔNG ĐIỆP NHẬN ĐƯỢC", messageLog), BorderLayout.CENTER);
        content.add(bottom, BorderLayout.SOUTH);

        return UiKit.card("THÔNG ĐIỆP NHÓM",
                "Chỉ thông điệp đã được server duyệt mới tới các thành viên (kể cả người gửi)",
                null, content);
    }

    // ------------------------------------------------------------------ state

    private void setConfigEnabled(boolean enabled) {
        hostField.setEnabled(enabled);
        clientPortField.setEnabled(enabled);
        groupField.setEnabled(enabled);
        groupPortField.setEnabled(enabled);
    }

    private void applyJoinedState(boolean joined, String badgeText) {
        if (joined) {
            UiKit.setBadge(statusBadge, badgeText, UiKit.BADGE_GREEN_BG, UiKit.BADGE_GREEN_FG);
            toggleJoinButton.setText("Rời nhóm");
            toggleJoinButton.setBackground(UiKit.DANGER_BG);
            toggleJoinButton.setForeground(UiKit.DANGER_FG);
            toggleJoinButton.setEnabled(true);
            setConfigEnabled(false);
            messageField.setEnabled(true);
            sendButton.setEnabled(true);
        } else {
            UiKit.setBadge(statusBadge, badgeText, UiKit.BADGE_GRAY_BG, UiKit.MUTED);
            toggleJoinButton.setText("Tham gia nhóm");
            toggleJoinButton.setBackground(UiKit.PRIMARY);
            toggleJoinButton.setForeground(Color.WHITE);
            toggleJoinButton.setEnabled(true);
            setConfigEnabled(true);
            messageField.setEnabled(false);
            sendButton.setEnabled(false);
        }
    }

    // ------------------------------------------------------------------ join / leave

    private void joinGroup() {
        String host = hostField.getText().trim();
        try {
            TailscaleNet.resolveServer(host);
        } catch (AppException e) {
            showEventError(e.getMessage());
            hostField.requestFocusInWindow();
            return;
        }
        int serverPort = UiKit.parsePort(clientPortField.getText());
        if (serverPort < 0) {
            showEventError(UiKit.portError(clientPortField.getText()));
            clientPortField.requestFocusInWindow();
            return;
        }
        String group;
        try {
            group = GroupProtocol.normalizeMulticastGroup(groupField.getText());
        } catch (AppException e) {
            showEventError(e.getMessage());
            groupField.requestFocusInWindow();
            return;
        }
        int groupPort = UiKit.parsePort(groupPortField.getText());
        if (groupPort < 0) {
            showEventError(UiKit.portError(groupPortField.getText()));
            groupPortField.requestFocusInWindow();
            return;
        }

        toggleJoinButton.setEnabled(false);
        setConfigEnabled(false);
        ClientStatus.pending(statusBadge);
        UiKit.appendLog(eventLog, "→ Gửi yêu cầu tham gia nhóm " + group + ":" + groupPort + " tới "
                + host + ":" + serverPort);

        String finalGroup = group;
        new SwingWorker<GroupClient, Void>() {
            @Override
            protected GroupClient doInBackground() throws Exception {
                GroupClient candidate = new GroupClient(host, serverPort, new GroupClient.Listener() {
                    @Override
                    public void onMessage(GroupProtocol.Push push) {
                        SwingUtilities.invokeLater(() -> appendIncoming(push));
                    }

                    @Override
                    public void onLog(String message) {
                        SwingUtilities.invokeLater(() -> UiKit.appendLog(eventLog, message));
                    }
                });
                try {
                    candidate.joinGroup(finalGroup, groupPort, action -> SwingUtilities.invokeLater(() -> {
                        ClientStatus.pending(statusBadge);
                        UiKit.appendLog(eventLog, "… Đang chờ server duyệt: " + action);
                    }));
                    return candidate;
                } catch (AppException | RuntimeException e) {
                    candidate.close();
                    throw e;
                }
            }

            @Override
            protected void done() {
                try {
                    GroupClient joined = get();
                    client = joined;
                    applyJoinedState(true, "Đang trong nhóm");
                    UiKit.appendLog(eventLog, "← Server đã duyệt. Bạn đã tham gia nhóm "
                            + joined.joinedGroupLabel() + ". Có thể gửi thông điệp.");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    applyJoinedState(false, "Chưa tham gia");
                    UiKit.appendLog(eventLog, "Thao tác tham gia nhóm đã bị ngắt.");
                } catch (ExecutionException e) {
                    String error = UdpText.errorMessage(e.getCause());
                    applyJoinedState(false, "Chưa tham gia");
                    ClientStatus.fail(statusBadge, error);
                    UiKit.appendLog(eventLog, "Lỗi tham gia nhóm: " + error);
                }
            }
        }.execute();
    }

    private void leaveGroup() {
        GroupClient current = client;
        if (current == null) {
            return;
        }
        toggleJoinButton.setEnabled(false);
        sendButton.setEnabled(false);
        messageField.setEnabled(false);
        ClientStatus.pending(statusBadge);
        UiKit.appendLog(eventLog, "→ Gửi yêu cầu rời nhóm " + current.joinedGroupLabel());

        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() throws Exception {
                return current.leaveGroup(action -> SwingUtilities.invokeLater(() -> {
                    ClientStatus.pending(statusBadge);
                    UiKit.appendLog(eventLog, "… Đang chờ server duyệt: " + action);
                }));
            }

            @Override
            protected void done() {
                try {
                    String message = get();
                    client = null;
                    current.close();
                    applyJoinedState(false, "Chưa tham gia");
                    UiKit.appendLog(eventLog, "← Server đã duyệt. " + message);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    restoreJoinedControls(current);
                    UiKit.appendLog(eventLog, "Thao tác rời nhóm đã bị ngắt.");
                } catch (ExecutionException e) {
                    String error = UdpText.errorMessage(e.getCause());
                    restoreJoinedControls(current);
                    ClientStatus.fail(statusBadge, error);
                    UiKit.appendLog(eventLog, "Lỗi rời nhóm: " + error);
                }
            }
        }.execute();
    }

    private void restoreJoinedControls(GroupClient current) {
        if (client != current || !current.isJoined()) {
            applyJoinedState(false, "Chưa tham gia");
            return;
        }
        UiKit.setBadge(statusBadge, "Đang trong nhóm", UiKit.BADGE_GREEN_BG, UiKit.BADGE_GREEN_FG);
        toggleJoinButton.setEnabled(true);
        sendButton.setEnabled(true);
        messageField.setEnabled(true);
    }

    // ------------------------------------------------------------------ send / receive

    private void appendIncoming(GroupProtocol.Push push) {
        if (!messageLogStarted) {
            messageLogStarted = true;
            messageLog.setText("");
            messageLog.setForeground(UiKit.LOG_FG);
        }
        UiKit.appendLog(messageLog, "Từ " + push.senderName() + " (" + push.senderAddress() + ":"
                + push.senderPort() + ") → " + push.text());
    }

    private void sendMessage() {
        GroupClient current = client;
        if (current == null || !current.isJoined()) {
            showEventError("Bạn chưa tham gia nhóm. Hãy gửi yêu cầu tham gia và chờ server duyệt.");
            return;
        }
        String text = messageField.getText();
        if (text.isEmpty()) {
            showEventError("Thông điệp không được để trống.");
            messageField.requestFocusInWindow();
            return;
        }
        if (text.getBytes(StandardCharsets.UTF_8).length > GroupProtocol.MAX_MESSAGE_BYTES) {
            showEventError("Thông điệp quá dài, tối đa " + GroupProtocol.MAX_MESSAGE_BYTES
                    + " byte UTF-8.");
            return;
        }

        String preview = UdpText.preview(text, 80);
        sendButton.setEnabled(false);
        ClientStatus.pending(statusBadge);
        UiKit.appendLog(eventLog, "→ Gửi yêu cầu gửi thông điệp tới nhóm " + current.joinedGroupLabel()
                + ": \"" + preview + "\"");

        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() throws Exception {
                return current.sendMessage(text, action -> SwingUtilities.invokeLater(() -> {
                    ClientStatus.pending(statusBadge);
                    UiKit.appendLog(eventLog, "… Đang chờ server duyệt: " + action);
                }));
            }

            @Override
            protected void done() {
                try {
                    String message = get();
                    ClientStatus.done(statusBadge);
                    messageField.setText("");
                    UiKit.appendLog(eventLog, "← Server đã duyệt gửi: \"" + preview + "\" · " + message);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    UiKit.appendLog(eventLog, "Thao tác gửi đã bị ngắt.");
                } catch (ExecutionException e) {
                    String error = UdpText.errorMessage(e.getCause());
                    if (client == current && current.isJoined()) {
                        ClientStatus.fail(statusBadge, error);
                    }
                    UiKit.appendLog(eventLog, "Lỗi gửi thông điệp: " + error);
                } finally {
                    if (client == current && current.isJoined()) {
                        sendButton.setEnabled(true);
                        messageField.requestFocusInWindow();
                    }
                }
            }
        }.execute();
    }

    private void showEventError(String error) {
        UiKit.appendLog(eventLog, "Lỗi: " + error);
    }

    public void close() {
        GroupClient current = client;
        client = null;
        if (current != null) {
            current.close();
        }
    }
}
