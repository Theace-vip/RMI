package maiquocloi.ui;

import javax.swing.*;
import java.awt.GridLayout;
import maiquocloi.rmi.AtmException;
import maiquocloi.server.AdminAccess;
import maiquocloi.server.AtmServiceImpl;

public final class Launcher {
    private Launcher() { }
    public static void server() {
        SwingUtilities.invokeLater(() -> {
            Ui.install();
            try {
                AtmServiceImpl service = new AtmServiceImpl();
                if (login(service.admin)) new ServerFrame(service).setVisible(true);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(null, "Không khởi tạo được MySQL. Hãy bật MySQL trong XAMPP và kiểm tra cấu hình kết nối.\n" + Ui.message(ex), "Lỗi Server", JOptionPane.ERROR_MESSAGE);
            }
        });
    }
    private static boolean login(AdminAccess admin) throws AtmException {
        boolean setup = admin.needsSetup();
        JTextField username = Ui.field("admin");
        while (true) {
            JPanel form = Ui.panel(new GridLayout(0, 1, 0, 10));
            form.setPreferredSize(new java.awt.Dimension(345, setup ? 215 : 140));
            username.setEditable(!setup);
            JPasswordField password = Ui.password();
            JPasswordField repeat = Ui.password();
            form.add(Ui.formField("Tài khoản quản trị", username));
            form.add(Ui.formField(setup ? "Đặt mật khẩu admin (8–128 ký tự)" : "Mật khẩu", password));
            if (setup) form.add(Ui.formField("Nhập lại mật khẩu", repeat));
            String title = setup ? "ATM Server • Thiết lập lần đầu" : "ATM Server • Đăng nhập quản trị";
            Object[] options = {setup ? "Tạo admin" : "Đăng nhập", "Thoát"};
            if (JOptionPane.showOptionDialog(null, form, title, JOptionPane.DEFAULT_OPTION,
                    JOptionPane.PLAIN_MESSAGE, null, options, options[0]) != 0) return false;
            try {
                String value = new String(password.getPassword());
                if (setup) {
                    if (!value.equals(new String(repeat.getPassword())))
                        throw new AtmException("Mật khẩu nhập lại không khớp.");
                    admin.setup(value);
                    setup = false;
                } else {
                    admin.login(username.getText().trim(), value);
                    return true;
                }
            } catch (AtmException ex) {
                Ui.error(null, ex.getMessage());
                setup = admin.needsSetup();
            } finally {
                password.setText("");
                repeat.setText("");
            }
        }
    }

    public static void client(String host, int port) {
        SwingUtilities.invokeLater(() -> {
            Ui.install();
            new ClientFrame(host, port).setVisible(true);
        });
    }
}
