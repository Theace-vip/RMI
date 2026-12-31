package maiquocloi.ui;

import java.awt.*;
import java.awt.event.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.List;
import java.util.regex.Pattern;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.*;
import javax.swing.table.*;
import maiquocloi.model.UserInfo;
import maiquocloi.model.Username;
import maiquocloi.rmi.AtmException;
import maiquocloi.server.*;
import maiquocloi.server.AdminAccess.Action;

public final class ServerFrame extends JFrame {
    private final AtmServiceImpl service;
    private final ServerRuntime runtime;
    private final JTextField port = Ui.field("1099");
    private final JTextField host = Ui.field(System.getProperty("java.rmi.server.hostname", ""));
    private final JButton start = Ui.button("Khởi động", Ui.TEAL);
    private final JButton stop = Ui.secondary("Dừng");
    private final JButton openClient = Ui.button("Mở ATM Client", Ui.TEAL);
    private final JLabel connection = Ui.label("●  Chưa khởi động", 13, true, Ui.MUTED);
    private final JTextField name = Ui.field("");
    private final JTextField cmnd = Ui.field("");
    private final JPasswordField pin = Ui.password();
    private final JPasswordField password = Ui.password();
    private final JTextField amount = Ui.field("0");
    private final JTextField interest = Ui.field("0");
    private final JTextField filter = Ui.field("");
    private final JLabel count = Ui.label("0", 25, true, Ui.INK);
    private final JLabel total = Ui.label("0 ₫", 25, true, Ui.TEAL);
    private final JLabel txCount = Ui.label("0", 25, true, Ui.INK);
    private final JButton approve = Ui.button("Duyệt", Ui.TEAL);
    private final JButton accountLock = Ui.secondary("Khóa tài khoản");
    private final JButton transactionLock = Ui.secondary("Khóa giao dịch");
    private final JLabel pending = Ui.hint("Chờ duyệt (0)");
    private final JLabel accountDetail = Ui.hint("Chọn một tài khoản để xem chi tiết giao dịch.");
    private final JLabel status = Ui.hint("Sẵn sàng.");
    private final DefaultTableModel usersModel = Ui.model("Tên đăng nhập", "CMND/CCCD", "Số dư", "Lãi suất", "Tài khoản", "Giao dịch");
    private final JTable users = Ui.table(usersModel);
    private final TableRowSorter<DefaultTableModel> sorter = new TableRowSorter<DefaultTableModel>(usersModel);
    private final DefaultTableModel historyModel = Ui.model("Ngày giao dịch", "Loại giao dịch", "Số tiền", "Số dư sau GD");
    private List<UserInfo> snapshots = Collections.emptyList();
    private String lastFingerprint = null;
    private String selectedId = null;
    private boolean updating = false;
    private final javax.swing.Timer refreshTimer;

    ServerFrame(AtmServiceImpl service) {
        super("MaiQuocLoi — ATM Server");
        this.service = service;
        this.runtime = new ServerRuntime(service);
        setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(920, 650));
        Dimension screen = Toolkit.getDefaultToolkit().getScreenSize();
        setSize(Math.min(1120, screen.width - 40), Math.min(780, screen.height - 85));
        setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Ui.BG);
        root.add(Ui.header("Quản lý tài khoản", "Java RMI • MySQL / XAMPP", openClient), BorderLayout.NORTH);
        JPanel content = Ui.panel(new BorderLayout(0, 14));
        content.setBorder(new EmptyBorder(16, 22, 13, 22));
        JPanel top = Ui.panel(new BorderLayout(0, 12));
        top.add(serverControls(), BorderLayout.NORTH);
        JPanel stats = Ui.panel(new GridLayout(1, 3, 12, 0));
        stats.add(Ui.stat("TÀI KHOẢN", count));
        stats.add(Ui.stat("TỔNG SỐ DƯ", total));
        stats.add(Ui.stat("GIAO DỊCH", txCount));
        top.add(stats, BorderLayout.CENTER);
        content.add(top, BorderLayout.NORTH);

        JPanel middle = Ui.panel(new BorderLayout(14, 0));
        JPanel addCard = registration();
        addCard.setPreferredSize(new Dimension(292, 450));
        middle.add(addCard, BorderLayout.WEST);
        middle.add(directory(), BorderLayout.CENTER);
        content.add(middle, BorderLayout.CENTER);
        content.add(status, BorderLayout.SOUTH);
        root.add(content, BorderLayout.CENTER);
        setContentPane(root);

        users.setRowSorter(sorter);
        users.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        users.getColumnModel().getColumn(0).setPreferredWidth(130);
        users.getColumnModel().getColumn(1).setPreferredWidth(125);
        users.getColumnModel().getColumn(2).setPreferredWidth(130);
        users.getColumnModel().getColumn(3).setPreferredWidth(80);
        users.getColumnModel().getColumn(4).setPreferredWidth(105);
        users.getColumnModel().getColumn(5).setPreferredWidth(94);
        users.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && !updating) updateDetails();
        });
        filter.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { applyFilter(); }
            public void removeUpdate(DocumentEvent e) { applyFilter(); }
            public void changedUpdate(DocumentEvent e) { applyFilter(); }
        });

        start.addActionListener(e -> startServer());
        stop.addActionListener(e -> {
            runtime.stop(); updateConnection(); status.setText("Đã dừng Server. Dữ liệu vẫn được lưu.");
        });
        openClient.addActionListener(e -> {
            String address = host.getText().trim();
            new ClientFrame(address.isEmpty() ? "127.0.0.1" : address, runtime.getPort()).setVisible(true);
        });
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) {
                refreshTimer.stop();
                runtime.stop();
                service.admin.logout();
                dispose();
            }
        });
        refreshTimer = new javax.swing.Timer(1500, e -> refresh());
        refreshTimer.start();
        refresh();
        updateConnection();
        SwingUtilities.invokeLater(this::startServer);
    }

    private JPanel serverControls() {
        JPanel bar = Ui.card(new BorderLayout(14, 0), 12);
        JPanel fields = Ui.panel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        port.setPreferredSize(new Dimension(73, 34));
        host.setPreferredSize(new Dimension(144, 34));
        fields.add(connection);
        fields.add(Ui.hint("Cổng RMI"));
        fields.add(port);
        fields.add(Ui.hint("IP Server (tùy chọn)"));
        fields.add(host);
        bar.add(fields, BorderLayout.CENTER);
        JPanel buttons = Ui.panel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        buttons.add(start); buttons.add(stop);
        bar.add(buttons, BorderLayout.EAST);
        return bar;
    }

    private JPanel registration() {
        JPanel card = Ui.card(new BorderLayout(0, 12), 16);
        JPanel form = Ui.column();
        JLabel heading = Ui.title("Thêm tài khoản");
        heading.setAlignmentX(Component.LEFT_ALIGNMENT);
        form.add(heading);
        form.add(Box.createVerticalStrut(12));
        name.setToolTipText(Username.RULE);
        addField(form, "Tên đăng nhập (6–100 ký tự)", name);
        addField(form, "CMND / CCCD", cmnd);
        addField(form, "Mật khẩu", password);
        addField(form, "Mã PIN (6 chữ số)", pin);
        addField(form, "Số dư ban đầu (VND)", amount);
        addField(form, "Lãi suất (%/năm)", interest);
        JButton add = Ui.button("Thêm người sử dụng", Ui.TEAL);
        add.setAlignmentX(Component.LEFT_ALIGNMENT);
        add.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        add.addActionListener(e -> createUser(false));
        form.add(Box.createVerticalStrut(2));
        form.add(add);
        JButton demo = Ui.secondary("Tạo tài khoản mẫu");
        demo.setAlignmentX(Component.LEFT_ALIGNMENT);
        demo.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        demo.addActionListener(e -> createUser(true));
        form.add(Box.createVerticalStrut(8));
        form.add(demo);
        JScrollPane formScroll = new JScrollPane(form);
        formScroll.setBorder(null);
        formScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        formScroll.getViewport().setBackground(Ui.WHITE);
        formScroll.getVerticalScrollBar().setUnitIncrement(14);
        card.add(formScroll, BorderLayout.CENTER);
        return card;
    }

    private static void addField(JPanel panel, String label, JComponent field) {
        panel.add(Ui.formField(label, field));
        panel.add(Box.createVerticalStrut(8));
    }

    private JPanel directory() {
        JPanel directory = Ui.card(new BorderLayout(0, 10), 15);
        JPanel search = Ui.panel(new BorderLayout(12, 0));
        search.add(Ui.title("Danh sách tài khoản"), BorderLayout.WEST);
        JPanel searchBar = Ui.panel(new BorderLayout(8, 0));
        searchBar.add(Ui.hint("Tên đăng nhập / CMND"), BorderLayout.WEST);
        searchBar.add(filter, BorderLayout.CENTER);
        search.add(searchBar, BorderLayout.CENTER);
        directory.add(search, BorderLayout.NORTH);

        JPanel tableContainer = Ui.panel(new GridLayout(2, 1, 0, 6));
        JPanel accounts = Ui.panel(new BorderLayout(0, 6));
        accounts.add(Ui.scroll(users), BorderLayout.CENTER);
        JPanel actions = Ui.panel(new FlowLayout(FlowLayout.LEFT, 5, 0));
        actions.add(pending);
        actions.add(approve);
        actions.add(accountLock);
        actions.add(transactionLock);
        accounts.add(actions, BorderLayout.SOUTH);
        tableContainer.add(accounts);
        approve.addActionListener(e -> changeAccess(Action.APPROVE));
        accountLock.addActionListener(e -> changeAccess(accountAction));
        transactionLock.addActionListener(e -> changeAccess(transactionAction));
        updateActions(null);
        JPanel tx = Ui.panel(new BorderLayout(0, 6));
        JPanel info = Ui.column();
        info.add(Ui.label("Lịch sử giao dịch", 16, true, Ui.INK));
        info.add(Box.createVerticalStrut(3));
        info.add(accountDetail);
        tx.add(info, BorderLayout.NORTH);
        JTable history = Ui.table(historyModel);
        history.getColumnModel().getColumn(0).setPreferredWidth(153);
        history.getColumnModel().getColumn(1).setPreferredWidth(100);
        tx.add(Ui.scroll(history), BorderLayout.CENTER);
        tableContainer.add(tx);
        directory.add(tableContainer, BorderLayout.CENTER);
        return directory;
    }

    private Action accountAction, transactionAction;

    private void updateActions(UserInfo user) {
        boolean active = user != null && user.isApproved();
        approve.setEnabled(user != null && !active);
        accountAction = active && user.isAccountLocked() ? Action.UNLOCK : Action.LOCK;
        transactionAction = active && user.isTransactionsLocked() ? Action.UNFREEZE : Action.FREEZE;
        accountLock.setText(accountAction.label);
        transactionLock.setText(transactionAction.label);
        accountLock.setEnabled(active);
        transactionLock.setEnabled(active);
    }

    private void changeAccess(Action action) {
        String id = selectedId;
        if (id == null || action == null) return;
        if (JOptionPane.showConfirmDialog(this, action.label + " cho tài khoản " + id + "?",
                "Xác nhận", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        try {
            service.admin.apply(id, action);
            status.setText(action.label + " thành công cho " + id + ".");
        } catch (AtmException ex) {
            Ui.error(this, ex.getMessage());
        }
        refresh();
    }

    private void startServer() {
        try {
            runtime.start(Integer.parseInt(port.getText().trim()), host.getText());
            status.setText("Server đang lắng nghe cổng " + runtime.getPort() + " (giao dịch: cổng " + (runtime.getPort() + 1) + ").");
        } catch (Exception ex) {
            Ui.error(this, "Không thể khởi động RMI: " + Ui.message(ex));
            status.setText("Server chưa chạy. Kiểm tra cổng hoặc địa chỉ IP.");
        }
        updateConnection();
    }

    private void updateConnection() {
        boolean online = runtime.isRunning();
        connection.setText(online ? "●  Đang chạy" : "●  Đã dừng");
        connection.setForeground(online ? Ui.TEAL : Ui.RED);
        port.setEnabled(!online);
        host.setEnabled(!online);
        start.setEnabled(!online);
        stop.setEnabled(online);
        openClient.setEnabled(online);
    }

    private void createUser(boolean demo) {
        try {
            UserInfo created = demo
                ? service.addUser("nguyenvana", "123456789", "123456", "654321", new BigDecimal("2500000"), new BigDecimal("4.5"))
                : service.addUser(name.getText(), cmnd.getText(), new String(password.getPassword()), new String(pin.getPassword()), Ui.number(amount.getText(), "Số dư ban đầu"), Ui.number(interest.getText(), "Lãi suất"));
            if (!demo) { name.setText(""); cmnd.setText(""); password.setText(""); pin.setText(""); amount.setText("0"); interest.setText("0"); }
            filter.setText("");
            selectedId = created.getCmnd();
            refresh();
            status.setText("Đã thêm " + created.getName() + " thành công.");
            if (demo) JOptionPane.showMessageDialog(this, "Tài khoản mẫu đã tạo.\nTên đăng nhập: nguyenvana\nCMND: 123456789\nMật khẩu: 123456\nPIN mẫu: 654321", "Tài khoản mẫu", JOptionPane.INFORMATION_MESSAGE);
        } catch (AtmException | IllegalArgumentException ex) { Ui.error(this, Ui.message(ex)); }
    }

    private void applyFilter() {
        String value = filter.getText().trim();
        sorter.setRowFilter(value.isEmpty() ? null : RowFilter.regexFilter("(?iu)" + Pattern.quote(value), 0, 1));
        updateDetails();
    }

    private boolean refreshing;
    private boolean databaseOffline;

    private void refresh() {
        if (refreshing) return;
        refreshing = true;
        new SwingWorker<List<UserInfo>, Void>() {
            @Override protected List<UserInfo> doInBackground() throws AtmException {
                return service.listUsers();
            }
            @Override protected void done() {
                refreshing = false;
                try {
                    displayUsers(get());
                    if (databaseOffline) status.setText("Đã kết nối lại MySQL.");
                    databaseOffline = false;
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (java.util.concurrent.ExecutionException ex) {
                    databaseOffline = true;
                    status.setText("Không thể tải dữ liệu MySQL. Kiểm tra XAMPP.");
                }
            }
        }.execute();
    }

    private void displayUsers(List<UserInfo> next) {
        StringBuilder fingerprint = new StringBuilder();
        BigDecimal sum = BigDecimal.ZERO;
        int transactions = 0;
        int waiting = 0;
        for (UserInfo user : next) {
            if (!user.isApproved()) waiting++;
            fingerprint.append(user.isApproved()).append(user.isAccountLocked()).append(user.isTransactionsLocked());
            fingerprint.append(user.getName()).append(':').append(user.getInterestRate()).append(':').append(user.getCmnd()).append(':').append(user.getBalance()).append(':').append(user.getTransactions().size()).append(';');
            sum = sum.add(user.getBalance());
            transactions += user.getTransactions().size();
        }
        if (fingerprint.toString().equals(lastFingerprint)) return;
        lastFingerprint = fingerprint.toString();
        snapshots = next;
        pending.setText("Chờ duyệt (" + waiting + ")");
        count.setText(Integer.toString(next.size()));
        total.setText(Ui.money(sum));
        txCount.setText(Integer.toString(transactions));
        updating = true;
        usersModel.setRowCount(0);
        for (UserInfo user : next) usersModel.addRow(new Object[] {user.getName(), user.getCmnd(), Ui.money(user.getBalance()), Ui.rate(user.getInterestRate()),
                !user.isApproved() ? "Chờ duyệt" : user.isAccountLocked() ? "Đã khóa" : "Hoạt động",
                !user.isApproved() ? "—" : user.isTransactionsLocked() ? "Đã khóa" : "Mở"});
        if (selectedId != null) {
            for (int i = 0; i < next.size(); i++) {
                if (selectedId.equals(next.get(i).getCmnd())) {
                    int row = users.convertRowIndexToView(i);
                    if (row >= 0) users.setRowSelectionInterval(row, row);
                    break;
                }
            }
        }
        if (users.getSelectedRow() < 0 && users.getRowCount() > 0) users.setRowSelectionInterval(0, 0);
        updating = false;
        updateDetails();
    }

    private void updateDetails() {
        int row = users.getSelectedRow();
        if (row < 0) {
            selectedId = null;
            updateActions(null);
            accountDetail.setText("Chọn một tài khoản để xem chi tiết giao dịch.");
            historyModel.setRowCount(0);
            return;
        }
        int index = users.convertRowIndexToModel(row);
        if (index >= snapshots.size()) return;
        UserInfo user = snapshots.get(index);
        selectedId = user.getCmnd();
        updateActions(user);
        accountDetail.setText(user.getName() + "    •    " + user.getCmnd() + "    •    " + Ui.money(user.getBalance()));
        Ui.transactions(historyModel, user.getTransactions());
    }
}
