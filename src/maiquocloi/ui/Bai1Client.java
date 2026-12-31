package maiquocloi.ui;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.math.BigInteger;
import java.rmi.registry.LocateRegistry;
import java.util.concurrent.ExecutionException;
import javax.swing.*;
import maiquocloi.model.PhanSo;
import maiquocloi.rmi.ThuVien;

public final class Bai1Client extends JFrame {
    private final JTextField host = Ui.field("localhost");
    private final JTextField tu1 = Ui.field("1"), mau1 = Ui.field("2");
    private final JTextField tu2 = Ui.field("1"), mau2 = Ui.field("3");
    private final JButton cong = Ui.button("Cộng hai phân số", Ui.TEAL);
    private final JTextField ketQua = Ui.field("");

    private Bai1Client() {
        super("Bài 1 • Cộng phân số qua RMI");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        JPanel form = Ui.card(new GridLayout(0, 1, 0, 12), 20);
        form.add(Ui.formField("Địa chỉ Server (cổng " + ThuVien.PORT + ")", host));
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
        return new PhanSo(new BigInteger(tu.getText().trim()), new BigInteger(mau.getText().trim()));
    }

    private void tinhTong() {
        ketQua.setText("");
        String diaChi = host.getText().trim();
        final PhanSo a, b;
        try {
            if (diaChi.isEmpty()) throw new IllegalArgumentException("Hãy nhập địa chỉ Server.");
            a = doc(tu1, mau1);
            b = doc(tu2, mau2);
        } catch (NumberFormatException ex) {
            Ui.error(this, "Hãy nhập số nguyên cho cả tử số và mẫu số.");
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
                ThuVien thuVien = (ThuVien) LocateRegistry.getRegistry(diaChi, ThuVien.PORT)
                        .lookup(ThuVien.NAME);
                return thuVien.cong(a, b);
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
                    Ui.error(Bai1Client.this, "Không gọi được thư viện. Kiểm tra địa chỉ và chạy Bai1Server.");
                }
            }
        }.execute();
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            Ui.install();
            new Bai1Client().setVisible(true);
        });
    }
}
