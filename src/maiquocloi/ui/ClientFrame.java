package maiquocloi.ui;

import java.awt.*;
import java.math.BigDecimal;
import java.rmi.registry.LocateRegistry;
import java.util.Arrays;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import maiquocloi.model.UserInfo;
import maiquocloi.model.Username;
import maiquocloi.rmi.AtmException;
import maiquocloi.rmi.AtmService;

public final class ClientFrame extends JFrame {
    private final JTextField host = Ui.field("127.0.0.1");
    private final JTextField port = Ui.field("1099");
    private final JTextField username = Ui.field("");
    private final JTextField cmnd = Ui.field("");
    private boolean hasPin;
    private boolean transactionsLocked;
    private final JPasswordField signupPin = Ui.password();
    private final JPasswordField repeatPin = Ui.password();
    private final JPanel pinFields = Ui.panel(new GridLayout(1, 2, 10, 0));
    private final JPasswordField confirmation = Ui.password();
    private final JButton register = Ui.button("Đăng ký", Ui.TEAL);
    private final JButton switchMode = Ui.secondary("Đã có tài khoản? Đăng nhập");
    private final JLabel heading = Ui.title("Đăng ký tài khoản");
    private final CardLayout authLayout = new CardLayout();
    private final JPanel authFields = Ui.panel(authLayout);
    private boolean registering;
    private final JTextField identifier = Ui.field("");
    private final JPasswordField secret = Ui.password();
    private final JTextField amount = Ui.field("");
    private final JLabel connection = Ui.label("CHƯA ĐĂNG NHẬP", 12, true, new Color(190, 208, 224));
    private final JLabel status = Ui.hint("Nhập thông tin để kết nối đến Server.");
    private final JLabel greeting = Ui.title("");
    private final JLabel accountNumber = Ui.hint("");
    private final JLabel balance = Ui.label("0 ₫", 34, true, Color.WHITE);
    private final JLabel rate = Ui.label("0%", 15, true, new Color(190, 239, 230));
    private final DefaultTableModel history = Ui.model("Ngày giao dịch", "Loại giao dịch", "Số tiền", "Số dư sau GD");
    private final JButton login = Ui.button("Đăng nhập", Ui.TEAL);
    private final JButton deposit = Ui.button("Gửi tiền", Ui.TEAL);
    private final JButton withdraw = Ui.button("Rút tiền", Ui.RED);
    private final JButton refresh = Ui.secondary("Làm mới");
    private final JButton logout = Ui.secondary("Đăng xuất");
    private final CardLayout layout = new CardLayout();
    private final JPanel views = Ui.panel(layout);
    private AtmService remote;
    private String sessionId;
    private char[] sessionPassword;
    private boolean busy;

    public ClientFrame(String server, int registryPort) {
        super("MaiQuocLoi — ATM Client");
        host.setText(server);
        port.setText(Integer.toString(registryPort));
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        setSize(860, 680);
        setMinimumSize(new Dimension(700, 670));
        setLocationRelativeTo(null);
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Ui.BG);
        JPanel connectionHolder = Ui.panel(new GridBagLayout());
        connectionHolder.add(connection);
        root.add(Ui.header("ATM Client", "Giao dịch tài khoản từ xa", connectionHolder), BorderLayout.NORTH);
        JPanel body = Ui.panel(new BorderLayout(0, 10));
        body.setBorder(new EmptyBorder(16, 21, 12, 21));
        views.add(loginView(), "login");
        views.add(dashboard(), "dashboard");
        body.add(views, BorderLayout.CENTER);
        body.add(status, BorderLayout.SOUTH);
        root.add(body, BorderLayout.CENTER);
        setContentPane(root);
        showAuth(true);
        switchMode.addActionListener(e -> showAuth(!registering));
        register.addActionListener(e -> authenticate());
        login.addActionListener(e -> authenticate());
        deposit.addActionListener(e -> transact(true));
        withdraw.addActionListener(e -> transact(false));
        refresh.addActionListener(e -> reload());
        logout.addActionListener(e -> endSession());
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosed(java.awt.event.WindowEvent e) {
                if (sessionPassword != null) Arrays.fill(sessionPassword, '\0');
                secret.setText("");
                confirmation.setText("");
                signupPin.setText("");
                repeatPin.setText("");
            }
        });
    }

    private JPanel loginView() {
        JPanel holder = Ui.panel(new GridBagLayout());
        JPanel card = Ui.card(new BorderLayout(0, 12), 18);
        card.setPreferredSize(new Dimension(500, 474));
        JPanel top = Ui.panel(new BorderLayout(0, 10));
        top.add(heading, BorderLayout.NORTH);
        JPanel endpoint = Ui.panel(new BorderLayout(10, 0));
        endpoint.add(Ui.formField("Địa chỉ IP / máy chủ", host), BorderLayout.CENTER);
        JPanel portField = Ui.formField("Cổng RMI", port);
        portField.setPreferredSize(new Dimension(120, 58));
        endpoint.add(portField, BorderLayout.EAST);
        top.add(endpoint, BorderLayout.CENTER);
        card.add(top, BorderLayout.NORTH);

        JPanel signup = Ui.panel(new GridLayout(1, 2, 10, 0));
        signup.add(Ui.formField("Tên đăng nhập", username));
        signup.add(Ui.formField("CMND / CCCD (9 hoặc 12 số)", cmnd));
        authFields.add(signup, "signup");
        authFields.add(Ui.formField("Tên đăng nhập hoặc CMND/CCCD", identifier), "signin");
        JPanel fields = Ui.panel(new GridLayout(2, 1, 0, 10));
        fields.add(authFields);
        JPanel passwords = Ui.panel(new BorderLayout(10, 0));
        passwords.add(Ui.formField("Mật khẩu", secret), BorderLayout.CENTER);
        JPanel repeatField = Ui.formField("Nhập lại mật khẩu", confirmation);
        repeatField.setPreferredSize(new Dimension(225, 58));
        passwords.add(repeatField, BorderLayout.EAST);
        fields.add(passwords);
        pinFields.add(Ui.formField("Mã PIN (6 chữ số)", signupPin));
        pinFields.add(Ui.formField("Nhập lại mã PIN", repeatPin));
        JPanel credentials = Ui.panel(new BorderLayout(0, 10));
        credentials.add(fields, BorderLayout.CENTER);
        credentials.add(pinFields, BorderLayout.SOUTH);
        card.add(credentials, BorderLayout.CENTER);

        JPanel bottom = Ui.panel(new GridLayout(2, 1, 0, 8));
        JPanel primary = Ui.panel(new BorderLayout());
        primary.add(register, BorderLayout.CENTER);
        primary.add(login, BorderLayout.NORTH);
        bottom.add(primary);
        bottom.add(switchMode);
        card.add(bottom, BorderLayout.SOUTH);
        holder.add(card);
        return holder;
    }

    private void showAuth(boolean signup) {
        registering = signup;
        authLayout.show(authFields, signup ? "signup" : "signin");
        heading.setText(signup ? "Đăng ký tài khoản" : "Đăng nhập tài khoản");
        secret.setText("");
        confirmation.setText("");
        signupPin.setText("");
        repeatPin.setText("");
        pinFields.setVisible(signup);
        confirmation.getParent().setVisible(signup);
        register.setVisible(signup);
        login.setVisible(!signup);
        switchMode.setText(signup ? "Đã có tài khoản? Đăng nhập" : "Chưa có tài khoản? Đăng ký");
        layout.show(views, "login");
        getRootPane().setDefaultButton(signup ? register : login);
        status.setText(signup ? Username.RULE + " Mật khẩu từ 4 đến 128 ký tự."
                : "Nhập tên đăng nhập hoặc CMND/CCCD và mật khẩu.");
        (signup ? username : identifier).requestFocusInWindow();
    }

    private JPanel dashboard() {
        JPanel page = Ui.panel(new BorderLayout(0, 13));
        JPanel top = Ui.card(new BorderLayout(12, 0), 14);
        JPanel information = Ui.column();
        information.add(greeting);
        information.add(Box.createVerticalStrut(3));
        information.add(accountNumber);
        top.add(information, BorderLayout.CENTER);
        JPanel actions = Ui.panel(new FlowLayout(FlowLayout.RIGHT, 7, 0));
        actions.add(refresh);
        actions.add(logout);
        top.add(actions, BorderLayout.EAST);
        page.add(top, BorderLayout.NORTH);

        JPanel center = Ui.panel(new BorderLayout(0, 12));
        JPanel operationArea = Ui.panel(new GridLayout(1, 2, 12, 0));
        JPanel balanceCard = new JPanel(new BorderLayout(0, 9));
        balanceCard.setBackground(new Color(0, 105, 98));
        balanceCard.setBorder(new EmptyBorder(20, 20, 20, 20));
        balanceCard.add(Ui.label("SỐ DƯ KHẢ DỤNG", 12, true, new Color(190, 239, 230)), BorderLayout.NORTH);
        balanceCard.add(balance, BorderLayout.CENTER);
        JPanel rateLine = Ui.panel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        rateLine.add(Ui.label("Lãi suất/năm:", 13, false, new Color(190, 239, 230)));
        rateLine.add(rate);
        balanceCard.add(rateLine, BorderLayout.SOUTH);
        operationArea.add(balanceCard);

        JPanel form = Ui.card(new BorderLayout(0, 9), 15);
        form.add(Ui.label("Giao dịch", 17, true, Ui.INK), BorderLayout.NORTH);
        JPanel inputs = Ui.panel(new BorderLayout(0, 6));
        inputs.add(Ui.formField("Số tiền (VND)", amount), BorderLayout.NORTH);
        JPanel quick = Ui.panel(new GridLayout(1, 3, 5, 0));
        String[] values = {"100000", "500000", "1000000"};
        String[] labels = {"100.000", "500.000", "1.000.000"};
        for (int i = 0; i < values.length; i++) {
            final String value = values[i];
            JButton quickButton = Ui.secondary(labels[i]);
            quickButton.setFont(Ui.FONT.deriveFont(Font.PLAIN, 12f));
            quickButton.setBorder(new EmptyBorder(6, 4, 6, 4));
            quickButton.addActionListener(e -> amount.setText(value));
            quick.add(quickButton);
        }
        inputs.add(quick, BorderLayout.SOUTH);
        form.add(inputs, BorderLayout.CENTER);
        JPanel transactionButtons = Ui.panel(new GridLayout(1, 2, 7, 0));
        transactionButtons.add(deposit);
        transactionButtons.add(withdraw);
        form.add(transactionButtons, BorderLayout.SOUTH);
        operationArea.add(form);
        center.add(operationArea, BorderLayout.NORTH);

        JPanel historyCard = Ui.card(new BorderLayout(0, 10), 14);
        historyCard.add(Ui.title("Lịch sử giao dịch"), BorderLayout.NORTH);
        JTable table = Ui.table(history);
        table.getColumnModel().getColumn(0).setPreferredWidth(150);
        table.getColumnModel().getColumn(1).setPreferredWidth(95);
        historyCard.add(Ui.scroll(table), BorderLayout.CENTER);
        center.add(historyCard, BorderLayout.CENTER);
        page.add(center, BorderLayout.CENTER);
        return page;
    }

    private void authenticate() {
        if (busy) return;
        String address = host.getText().trim();
        String key = registering ? cmnd.getText().trim() : identifier.getText().trim();
        String name = username.getText();
        char[] entered = secret.getPassword();
        final int registryPort;
        try {
            registryPort = Integer.parseInt(port.getText().trim());
            if (registryPort < 1 || registryPort > 65535) throw new NumberFormatException();
        } catch (NumberFormatException ex) {
            Arrays.fill(entered, '\0');
            Ui.error(this, "Cổng RMI không hợp lệ.");
            return;
        }
        if (address.isEmpty() || key.isEmpty() || entered.length == 0) {
            Arrays.fill(entered, '\0');
            Ui.error(this, "Vui lòng nhập địa chỉ Server, tên đăng nhập/CMND và mật khẩu.");
            return;
        }
        if (registering) {
            char[] repeated = confirmation.getPassword();
            boolean matches = Arrays.equals(entered, repeated);
            Arrays.fill(repeated, '\0');
            boolean validName = Username.isValid(name);
            if (!validName || !matches) {
                Arrays.fill(entered, '\0');
                Ui.error(this, !validName ? Username.RULE : "Mật khẩu nhập lại không khớp.");
                return;
            }
            String pin = readPin(signupPin);
            if (!AtmService.PIN_PATTERN.matcher(pin).matches() || !pin.equals(readPin(repeatPin))) {
                Arrays.fill(entered, '\0');
                Ui.error(this, AtmService.PIN_PATTERN.matcher(pin).matches() ? "Mã PIN nhập lại không khớp." : AtmService.PIN_RULE);
                return;
            }
            runTask("Đang đăng ký tài khoản...", () -> {
                try {
                    AtmService stub = (AtmService) LocateRegistry.getRegistry(address, registryPort).lookup(AtmService.SERVICE_NAME);
                    stub.register(name, key, new String(entered), pin);
                    return key;
                } finally {
                    Arrays.fill(entered, '\0');
                }
            }, id -> {
                username.setText("");
                cmnd.setText("");
                identifier.setText(id);
                showAuth(false);
                secret.requestFocusInWindow();
                status.setText("Đã gửi đăng ký. Vui lòng chờ quản trị viên duyệt trước khi đăng nhập.");
                JOptionPane.showMessageDialog(this, status.getText(), "Chờ duyệt", JOptionPane.INFORMATION_MESSAGE);
            }, () -> {});
            return;
        }
        runTask("Đang kết nối và xác thực...", () -> {
            AtmService stub = (AtmService) LocateRegistry.getRegistry(address, registryPort).lookup(AtmService.SERVICE_NAME);
            UserInfo user = stub.findUser(key, new String(entered));
            return new LoginResult(stub, user);
        }, result -> {
            remote = result.stub;
            sessionId = result.user.getCmnd();
            sessionPassword = entered;
            display(result.user);
            secret.setText("");
            connection.setText("●  ĐÃ KẾT NỐI");
            connection.setForeground(new Color(118, 220, 180));
            layout.show(views, "dashboard");
            getRootPane().setDefaultButton(null);
            status.setText("Đăng nhập thành công.");
        }, () -> Arrays.fill(entered, '\0'));
    }

    private static String readPin(JPasswordField field) {
        char[] digits = field.getPassword();
        try { return new String(digits); }
        finally { Arrays.fill(digits, '\0'); }
    }

    private String promptPin(String title, boolean creating) {
        JPasswordField first = Ui.password();
        JPasswordField second = Ui.password();
        JPanel panel = Ui.panel(new GridLayout(0, 1, 0, 8));
        panel.add(Ui.formField(creating ? "Tạo mã PIN rút tiền (6 chữ số)" : "Nhập mã PIN (6 chữ số)", first));
        if (creating) panel.add(Ui.formField("Nhập lại mã PIN", second));
        try {
            int answer = JOptionPane.showConfirmDialog(this, panel, title,
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (answer != JOptionPane.OK_OPTION) return null;
            String pin = readPin(first);
            if (!AtmService.PIN_PATTERN.matcher(pin).matches()) Ui.error(this, AtmService.PIN_RULE);
            else if (creating && !pin.equals(readPin(second))) Ui.error(this, "Mã PIN nhập lại không khớp.");
            else return pin;
            return null;
        } finally {
            first.setText("");
            second.setText("");
        }
    }

    private void createInitialPin() {
        String pin = promptPin("Tạo mã PIN cho tài khoản cũ", true);
        if (pin == null) return;
        AtmService stub = remote;
        String key = sessionId;
        String password = new String(sessionPassword);
        runTask("Đang tạo PIN...", () -> stub.setInitialPin(key, password, pin), user -> {
            display(user);
            status.setText("Đã tạo PIN. Chọn Rút tiền và nhập PIN để xác nhận giao dịch.");
        }, () -> {});
    }

    private void transact(boolean isDeposit) {
        if (busy || remote == null) return;
        if (!isDeposit && !hasPin) {
            createInitialPin();
            return;
        }
        final BigDecimal value;
        try {
            value = Ui.number(amount.getText(), "Số tiền");
            if (value.signum() <= 0 || value.stripTrailingZeros().scale() > 0)
                throw new IllegalArgumentException("Số tiền VND phải là số nguyên lớn hơn 0.");
        } catch (IllegalArgumentException ex) { Ui.error(this, Ui.message(ex)); return; }
        final String pin;
        if (isDeposit) {
            int answer = JOptionPane.showConfirmDialog(this, "Xác nhận gửi " + Ui.money(value) + "?",
                    "Xác nhận giao dịch", JOptionPane.YES_NO_OPTION);
            if (answer != JOptionPane.YES_OPTION) return;
            pin = null;
        } else {
            if (value.compareTo(AtmService.WITHDRAW_LIMIT) > 0) {
                Ui.error(this, AtmService.LIMIT_MESSAGE);
                return;
            }
            pin = promptPin("Xác nhận rút " + Ui.money(value), false);
            if (pin == null) return;
        }
        final AtmService stub = remote;
        final String key = sessionId;
        final String pwd = new String(sessionPassword);
        runTask("Đang xử lý giao dịch...", () -> isDeposit ? stub.deposit(key, pwd, value) : stub.withdraw(key, pwd, value, pin), user -> {
            display(user);
            amount.setText("");
            status.setText("Giao dịch thành công.");
            JOptionPane.showMessageDialog(this, (isDeposit ? "Gửi" : "Rút") + " " + Ui.money(value) + " thành công.\nSố dư: " + Ui.money(user.getBalance()), "Giao dịch thành công", JOptionPane.INFORMATION_MESSAGE);
        }, () -> {});
    }

    private void reload() {
        if (busy || remote == null) return;
        final AtmService stub = remote;
        final String key = sessionId;
        final String pwd = new String(sessionPassword);
        runTask("Đang cập nhật tài khoản...", () -> stub.findUser(key, pwd), user -> {
            display(user);
            connection.setText("●  ĐÃ KẾT NỐI");
            connection.setForeground(new Color(118, 220, 180));
            status.setText("Đã cập nhật số dư và lịch sử.");
        }, () -> {});
    }

    private void display(UserInfo user) {
        transactionsLocked = user.isTransactionsLocked();
        deposit.setEnabled(!transactionsLocked);
        withdraw.setEnabled(!transactionsLocked);
        hasPin = user.hasPin();
        withdraw.setText(hasPin ? "Rút tiền" : "Tạo PIN");
        withdraw.setToolTipText(hasPin ? AtmService.LIMIT_MESSAGE : "Tạo mã PIN trước khi rút tiền.");
        greeting.setText("Xin chào, " + user.getName() + (transactionsLocked ? " • Đã khóa giao dịch" : ""));
        accountNumber.setText("CMND / CCCD: " + user.getCmnd());
        balance.setText(Ui.money(user.getBalance()));
        rate.setText(Ui.rate(user.getInterestRate()));
        Ui.transactions(history, user.getTransactions());
    }

    private void endSession() {
        if (busy) return;
        remote = null;
        sessionId = null;
        if (sessionPassword != null) Arrays.fill(sessionPassword, '\0');
        sessionPassword = null;
        amount.setText("");
        history.setRowCount(0);
        balance.setText("0 ₫");
        greeting.setText("");
        accountNumber.setText("");
        rate.setText("");
        connection.setText("CHƯA ĐĂNG NHẬP");
        connection.setForeground(new Color(190, 208, 224));
        showAuth(false);
        status.setText("Đã đăng xuất.");
    }

    private void setBusy(boolean value) {
        busy = value;
        register.setEnabled(!value);
        switchMode.setEnabled(!value);
        username.setEnabled(!value);
        cmnd.setEnabled(!value);
        confirmation.setEnabled(!value);
        signupPin.setEnabled(!value);
        repeatPin.setEnabled(!value);
        login.setEnabled(!value);
        deposit.setEnabled(!value && !transactionsLocked);
        withdraw.setEnabled(!value && !transactionsLocked);
        refresh.setEnabled(!value);
        logout.setEnabled(!value);
        host.setEnabled(!value);
        port.setEnabled(!value);
        identifier.setEnabled(!value);
        secret.setEnabled(!value);
        setCursor(value ? Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR) : Cursor.getDefaultCursor());
    }

    // Thao tác mạng được thực hiện ở luồng riêng để không làm treo giao diện.
    private <T> void runTask(String working, Callable<T> operation, Consumer<T> success, Runnable onFailure) {
        setBusy(true);
        status.setText(working);
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return operation.call(); }
            @Override protected void done() {
                setBusy(false);
                if (!isDisplayable()) { onFailure.run(); return; }
                try {
                    success.accept(get());
                } catch (InterruptedException ex) {
                    onFailure.run();
                    Thread.currentThread().interrupt();
                    status.setText("Đã gián đoạn thao tác.");
                } catch (ExecutionException ex) {
                    onFailure.run();
                    Throwable cause = ex.getCause();
                    if (cause instanceof AtmException) {
                        if (AtmException.ACCOUNT_LOCKED.equals(cause.getMessage())) endSession();
                        status.setText("Thao tác không thành công.");
                        Ui.error(ClientFrame.this, Ui.message(cause));
                    } else {
                        status.setText("Lỗi kết nối Server. Kiểm tra lại trước khi giao dịch.");
                        connection.setText("●  LỖI KẾT NỐI");
                        connection.setForeground(new Color(255, 169, 171));
                        Ui.error(ClientFrame.this, "Không thể kết nối đến ATM Server.\nKiểm tra IP, cổng và Server đang chạy.\nNếu vừa giao dịch, vui lòng kiểm tra lịch sử trước khi thử lại.");
                    }
                }
            }
        }.execute();
    }

    private static final class LoginResult {
        final AtmService stub;
        final UserInfo user;
        LoginResult(AtmService stub, UserInfo user) { this.stub = stub; this.user = user; }
    }
}
