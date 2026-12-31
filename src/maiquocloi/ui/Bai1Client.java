package maiquocloi.ui;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.util.UUID;
import java.rmi.registry.LocateRegistry;
import java.util.concurrent.ExecutionException;
import javax.swing.*;
import maiquocloi.model.PhanSo;
import maiquocloi.rmi.ThuVien;

public final class Bai1Client extends JFrame {
    private final JTextField host;
    private final JTextField port;
    private final String id = UUID.randomUUID().toString().substring(0, 8);
    private final JTextField tu1 = Ui.field("1"), mau1 = Ui.field("2");
    private final JTextField tu2 = Ui.field("1"), mau2 = Ui.field("3");
    private final JButton cong = Ui.button("Cộng hai phân số", Ui.TEAL);
    private final JTextField ketQua = Ui.field("");

    Bai1Client(String serverHost, int serverPort) {
        setTitle("Bài 1 • Client " + id);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        host = Ui.field(serverHost);
        port = Ui.field(String.valueOf(serverPort));
        JPanel form = Ui.card(new GridLayout(0, 1, 0, 12), 20);
        JPanel connection = Ui.panel(new GridLayout(1, 2, 20, 0));
        connection.add(Ui.formField("IP hoặc tên miền Server", host));
        connection.add(Ui.formField("Cổng RMI", port));
        form.add(connection);
        JPanel inputs = Ui.panel(new GridLayout(1, 2, 20, 0));
        inputs.add(phanSo("Phân số thứ nhất", tu1, mau1));
        inputs.add(phanSo("Phân số thứ hai", tu2, mau2));
        form.add(inputs);
        form.add(cong);
        ketQua.setEditable(false);
        form.add(Ui.formField("Kết quả từ Server", ketQua));
        add(form, BorderLayout.CENTER);
        cong.addActionListener(e -> tinhTong());
        getRootPane().setDefaultButton(cong);
        pack();
        setSize(Math.max(500, getWidth()), getHeight());
        setLocationRelativeTo(null);
    }

    private JPanel phanSo(String title, JTextField tu, JTextField mau) {
        JPanel row = Ui.panel(new GridLayout(1, 2, 8, 0));
        row.add(Ui.formField("Tử số", tu));
        row.add(Ui.formField("Mẫu số", mau));
        JPanel group = Ui.panel(new BorderLayout(0, 5));
        group.add(Ui.label(title, 15, true, Ui.INK), BorderLayout.NORTH);
        group.add(row);
        return group;
    }

    private PhanSo doc(JTextField tu, JTextField mau) {
        return new PhanSo(tu.getText(), mau.getText());
    }

    private void tinhTong() {
        ketQua.setText("");
        String diaChi = host.getText().trim();
        final PhanSo a, b;
        final int congRmi;
        try {
            congRmi = Integer.parseInt(port.getText().trim());
            if (congRmi < 1 || congRmi > 65535) throw new NumberFormatException();
            if (diaChi.isEmpty()) throw new IllegalArgumentException("Hãy nhập địa chỉ Server.");
            a = doc(tu1, mau1);
            b = doc(tu2, mau2);
        } catch (NumberFormatException ex) {
            Ui.error(this, "Cổng phải từ 1 đến 65535.");
            return;
        } catch (IllegalArgumentException ex) {
            Ui.error(this, ex.getMessage());
            return;
        }

        cong.setEnabled(false);
        ketQua.setText("Đang tính…");
        new SwingWorker<PhanSo, Void>() {
            @Override
            protected PhanSo doInBackground() throws Exception {
                ThuVien thuVien = (ThuVien) LocateRegistry.getRegistry(diaChi, congRmi)
                        .lookup(ThuVien.NAME);
                return thuVien.cong(id, a, b);
            }

            @Override
            protected void done() {
                cong.setEnabled(true);
                ketQua.setText("");
                try {
                    ketQua.setText(a + " + (" + b + ") = " + get());
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    Ui.error(Bai1Client.this, ex.getCause() instanceof IllegalArgumentException
                            ? ex.getCause().getMessage()
                            : "Không gọi được thư viện. Kiểm tra địa chỉ, cổng và phiên bản Server.");
                }
            }
        }.execute();
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            Ui.install();
            new Bai1Client("localhost", ThuVien.PORT).setVisible(true);
        });
    }
}
