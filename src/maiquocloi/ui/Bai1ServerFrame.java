package maiquocloi.ui;

import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.rmi.RemoteException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import maiquocloi.Bai1Server;
import maiquocloi.model.PhanSo;
import maiquocloi.rmi.ThuVien;

public final class Bai1ServerFrame extends JFrame {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd/MM HH:mm:ss");
    private final Bai1Server server = new Bai1Server(this::ghi);
    private final JTextField port = Ui.field(String.valueOf(ThuVien.PORT));
    private final JButton start = Ui.button("Khởi động", Ui.TEAL);
    private final JButton stop = Ui.button("Dừng Server", Ui.RED);
    private final JButton client = Ui.secondary("Mở Client");
    private final JLabel status = Ui.label("", 14, true, Ui.TEAL);
    private final JLabel count = Ui.label("0 yêu cầu", 14, true, Ui.TEAL);
    private final DefaultTableModel model = Ui.model("Thời gian", "IP Client", "Mã Client",
            "Tử 1", "Mẫu 1", "Tử 2", "Mẫu 2", "Kết quả / Lỗi");
    private final JTable table = Ui.table(model);
    private final JTextField detail = Ui.field("");
    private int activePort;

    private Bai1ServerFrame() {
        super("Bài 1 • Server cộng phân số");
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) { server.stop(); }
        });
        JPanel root = Ui.panel(new BorderLayout(0, 15));
        root.setBackground(Ui.BG);
        root.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        setContentPane(root);
        JPanel top = Ui.card(new BorderLayout(0, 12), 16);
        top.add(Ui.label("Server cộng phân số", 23, true, Ui.NAVY), BorderLayout.NORTH);
        JPanel controls = Ui.panel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        controls.add(Ui.label("Cổng RMI", 14, true, Ui.INK));
        controls.add(port);
        controls.add(start);
        controls.add(stop);
        controls.add(client);
        top.add(controls);
        top.add(status, BorderLayout.SOUTH);
        root.add(top, BorderLayout.NORTH);

        JPanel history = Ui.card(new BorderLayout(0, 12), 16);
        JPanel title = Ui.panel(new BorderLayout());
        title.add(Ui.title("Lịch sử yêu cầu"));
        title.add(count, BorderLayout.EAST);
        history.add(title, BorderLayout.NORTH);
        int[] widths = {140, 140, 100, 65, 65, 65, 65, 260};
        for (int i = 0; i < widths.length; i++) table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        table.putClientProperty("html.disable", Boolean.TRUE);
        ((JLabel) table.getDefaultRenderer(Object.class)).putClientProperty("html.disable", Boolean.TRUE);
        history.add(Ui.scroll(table));
        detail.setEditable(false);
        history.add(Ui.formField("Chi tiết yêu cầu đang chọn", detail), BorderLayout.SOUTH);
        root.add(history);
        table.getSelectionModel().addListSelectionListener(e -> showDetail());
        start.addActionListener(e -> startServer());
        stop.addActionListener(e -> {
            server.stop();
            update(false, "Đã dừng Server");
        });
        client.addActionListener(e -> new Bai1Client(activePort).setVisible(true));
        setMinimumSize(new Dimension(800, 480));
        setSize(1040, 610);
        setLocationRelativeTo(null);
        startServer();
    }

    private void startServer() {
        try {
            activePort = Integer.parseInt(port.getText().trim());
            if (activePort < 1 || activePort > 65535) throw new NumberFormatException();
            server.start(activePort);
            update(true, "Đang chạy  •  " + ThuVien.NAME + "  •  Cổng " + activePort);
        } catch (NumberFormatException ex) {
            update(false, "Nhập cổng từ 1 đến 65535.");
        } catch (RemoteException ex) {
            update(false, "Không thể mở cổng " + activePort + ". Hãy thử cổng khác hoặc dừng Server cũ.");
        }
    }

    private void update(boolean running, String message) {
        status.setText(message);
        status.setForeground(running ? Ui.TEAL : Ui.RED);
        port.setEditable(!running);
        start.setEnabled(!running);
        stop.setEnabled(running);
        client.setEnabled(running);
    }

    private void ghi(LocalDateTime time, String ip, String id, PhanSo a, PhanSo b, String result) {
        SwingUtilities.invokeLater(() -> {
            boolean follow = table.getSelectedRow() <= 0;
            model.insertRow(0, new Object[]{TIME.format(time), ip, id, a.getTuNhap(), a.getMauNhap(),
                    b.getTuNhap(), b.getMauNhap(), result});
            count.setText(model.getRowCount() + " yêu cầu");
            if (follow) table.setRowSelectionInterval(0, 0);
            showDetail();
        });
    }

    private void showDetail() {
        int row = table.getSelectedRow();
        if (row < 0) return;
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < model.getColumnCount(); i++) {
            if (i > 0) text.append("   |   ");
            text.append(model.getColumnName(i)).append(" = ").append(model.getValueAt(row, i));
        }
        detail.setText(text.toString());
        detail.setCaretPosition(0);
    }

    public static void open() {
        SwingUtilities.invokeLater(() -> {
            Ui.install();
            new Bai1ServerFrame().setVisible(true);
        });
    }
}
