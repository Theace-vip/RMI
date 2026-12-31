package maiquocloi.server;

import java.sql.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import maiquocloi.model.Transaction;
import maiquocloi.model.UserInfo;
import maiquocloi.model.Username;
import maiquocloi.rmi.AtmException;
import maiquocloi.rmi.AtmService;

/** Server chịu trách nhiệm xác thực, lưu trữ và xử lý các giao dịch. */
public final class AtmServiceImpl implements AtmService {
    private final Database db;
    public final AdminAccess admin;
    private static final BigDecimal MAX = new BigDecimal("999999999999999");

    public AtmServiceImpl() throws SQLException {
        this(new Database("atm_maiquocloi"));
    }

    public AtmServiceImpl(Database db) throws SQLException {
        this.db = db;
        db.initialize();
        admin = new AdminAccess(db);
    }

    @Override
    public void register(String name, String cmnd, String password, String pin) throws AtmException {
        createAccount(name, cmnd, password, pin, BigDecimal.ZERO, BigDecimal.ZERO, false);
    }

    // Chỉ giao diện quản trị trên Server được đặt số dư ban đầu và lãi suất.
    public synchronized UserInfo addUser(String name, String cmnd, String password, String pin, BigDecimal initialBalance, BigDecimal interestRate)
            throws AtmException {
        admin.requireLogin();
        return createAccount(name, cmnd, password, pin, initialBalance, interestRate, true);
    }

    private synchronized UserInfo createAccount(String name, String cmnd, String password, String pin,
            BigDecimal initialBalance, BigDecimal interestRate, boolean approved) throws AtmException {
        if (!Username.isValid(name)) throw new AtmException(Username.RULE);
        cmnd = cmnd == null ? "" : cmnd.trim();
        if (!cmnd.matches("[0-9]{9}|[0-9]{12}")) throw new AtmException("CMND/CCCD phải có 9 hoặc 12 chữ số.");
        if (password == null || password.length() < 4 || password.length() > 128 || password.trim().isEmpty())
            throw new AtmException("Mật khẩu phải có từ 4 đến 128 ký tự.");
        requirePin(pin);
        BigDecimal money = validateMoney(initialBalance, true);
        if (interestRate == null || interestRate.signum() < 0 || interestRate.compareTo(new BigDecimal("100")) > 0)
            throw new AtmException("Lãi suất phải từ 0 đến 100 (%/năm).");
        try { interestRate = interestRate.setScale(2, RoundingMode.UNNECESSARY); }
        catch (ArithmeticException ex) { throw new AtmException("Lãi suất tối đa 2 chữ số thập phân."); }
        Account account = new Account(name, cmnd, password, pin, money, interestRate);
        account.approved = approved;
        return db.transaction(c -> {
            try (PreparedStatement p = c.prepareStatement("SELECT name FROM accounts WHERE name=? FOR UPDATE")) {
                p.setString(1, account.name);
                try (ResultSet rows = p.executeQuery()) {
                    while (rows.next()) {
                        if (rows.getString("name").equalsIgnoreCase(account.name))
                            throw new AtmException("Tên đăng nhập đã được sử dụng. Hãy chọn tên khác.");
                    }
                }
            }
            try (PreparedStatement p = c.prepareStatement(
                    "INSERT INTO accounts(cmnd,name,salt,password_hash,balance,interest_rate,pin_salt,pin_hash,approved) VALUES(?,?,?,?,?,?,?,?,?)")) {
                p.setString(1, account.cmnd);
                p.setString(2, account.name);
                p.setBytes(3, account.salt);
                p.setBytes(4, account.passwordHash);
                p.setBigDecimal(5, money);
                p.setBigDecimal(6, account.interestRate);
                p.setBytes(7, account.pinSalt);
                p.setBytes(8, account.pinHash);
                p.setBoolean(9, approved);
                p.executeUpdate();
            }
            if (money.signum() > 0) record(c, account, money, Transaction.Type.DEPOSIT);
            return snapshot(c, account);
        });
    }

    private static void requirePin(String pin) throws AtmException {
        if (pin == null || !PIN_PATTERN.matcher(pin).matches()) throw new AtmException(PIN_RULE);
    }

    @Override
    public UserInfo setInitialPin(String cmnd, String password, String pin) throws AtmException {
        requirePin(pin);
        return db.transaction(c -> {
            Account account = authenticate(c, cmnd, password, true);
            if (account.pinHash != null) throw new AtmException("Tài khoản đã có PIN. Hãy làm mới thông tin.");
            account.setPin(pin);
            try (PreparedStatement p = c.prepareStatement(
                    "UPDATE accounts SET pin_salt=?,pin_hash=? WHERE cmnd=? AND pin_hash IS NULL")) {
                p.setBytes(1, account.pinSalt);
                p.setBytes(2, account.pinHash);
                p.setString(3, account.cmnd);
                if (p.executeUpdate() != 1) throw new AtmException("Không thể tạo mã PIN.");
            }
            return snapshot(c, account);
        });
    }

    @Override
    public synchronized UserInfo findUser(String nameOrCmnd, String password) throws AtmException {
        return db.transaction(c -> snapshot(c, authenticate(c, nameOrCmnd, password, false)));
    }

    @Override
    public synchronized UserInfo deposit(String nameOrCmnd, String password, BigDecimal amount) throws AtmException {
        return transact(nameOrCmnd, password, amount, Transaction.Type.DEPOSIT, null);
    }

    @Override
    public synchronized UserInfo withdraw(String nameOrCmnd, String password, BigDecimal amount, String pin) throws AtmException {
        return transact(nameOrCmnd, password, amount, Transaction.Type.WITHDRAW, pin);
    }

    /** Chỉ dành cho giao diện quản trị tại Server, không được xuất qua RMI. */
    public List<UserInfo> listUsers() throws AtmException {
        admin.requireLogin();
        return db.transaction(c -> {
            List<UserInfo> result = new ArrayList<>();
            String sql = "SELECT a.*, t.id, t.created_at, t.amount, t.type, t.balance_after "
                    + "FROM accounts a LEFT JOIN transactions t ON a.cmnd=t.cmnd ORDER BY a.approved,a.cmnd,t.id";
            try (Statement s = c.createStatement(); ResultSet rows = s.executeQuery(sql)) {
                Account current = null;
                while (rows.next()) {
                    if (current == null || !current.cmnd.equals(rows.getString("cmnd"))) {
                        if (current != null) result.add(current.snapshot());
                        current = readAccount(rows);
                    }
                    if (rows.getObject("id") != null) current.transactions.add(readTransaction(rows));
                }
                if (current != null) result.add(current.snapshot());
            }
            return result;
        });
    }

    private static Account readAccount(ResultSet row) throws SQLException {
        Account account = new Account(row.getString("name"), row.getString("cmnd"), row.getBytes("salt"),
                row.getBytes("password_hash"), row.getBytes("pin_salt"), row.getBytes("pin_hash"),
                row.getBigDecimal("balance"), row.getBigDecimal("interest_rate"));
        account.approved = row.getBoolean("approved");
        account.accountLocked = row.getBoolean("account_locked");
        account.transactionsLocked = row.getBoolean("transactions_locked");
        return account;
    }

    private static Transaction readTransaction(ResultSet row) throws SQLException {
        return new Transaction(row.getTimestamp("created_at").toLocalDateTime(), row.getBigDecimal("amount"),
                Transaction.Type.valueOf(row.getString("type")), row.getBigDecimal("balance_after"));
    }

    private static UserInfo snapshot(Connection c, Account account) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("SELECT * FROM transactions WHERE cmnd=? ORDER BY id")) {
            p.setString(1, account.cmnd);
            try (ResultSet rows = p.executeQuery()) {
                while (rows.next()) account.transactions.add(readTransaction(rows));
            }
        }
        return account.snapshot();
    }

    private Account authenticate(Connection c, String identifier, String password, boolean lock)
            throws SQLException, AtmException {
        if (identifier != null && password != null && password.length() <= 128) {
            String key = identifier.trim();
            String sql = "SELECT * FROM accounts WHERE cmnd=? OR name=? ORDER BY (cmnd=?) DESC"
                    + (lock ? " FOR UPDATE" : "");
            try (PreparedStatement p = c.prepareStatement(sql)) {
                for (int i = 1; i <= 3; i++) p.setString(i, key);
                try (ResultSet rows = p.executeQuery()) {
                    while (rows.next()) {
                        Account a = readAccount(rows);
                        if ((a.cmnd.equals(key) || a.name.equalsIgnoreCase(key)) && a.matches(password)) {
                            if (!a.approved) throw new AtmException("Tài khoản đang chờ quản trị viên duyệt.");
                            if (a.accountLocked) throw new AtmException(AtmException.ACCOUNT_LOCKED);
                            return a;
                        }
                    }
                }
            }
        }
        throw new AtmException("Tên đăng nhập/CMND hoặc mật khẩu không chính xác.");
    }

    private UserInfo transact(String identifier, String password, BigDecimal value, Transaction.Type type, String pin) throws AtmException {
        BigDecimal amount = validateMoney(value, false);
        if (type == Transaction.Type.WITHDRAW) {
            if (amount.compareTo(WITHDRAW_LIMIT) > 0) throw new AtmException(LIMIT_MESSAGE);
            requirePin(pin);
        }
        return db.transaction(c -> {
            Account account = authenticate(c, identifier, password, true);
            if (account.transactionsLocked) throw new AtmException("Tài khoản đang bị khóa giao dịch.");
            if (type == Transaction.Type.WITHDRAW) {
                if (account.pinHash == null) throw new AtmException("Hãy tạo mã PIN trước khi rút tiền.");
                if (!account.matchesPin(pin)) throw new AtmException("Mã PIN không chính xác.");
            }
            BigDecimal next = type == Transaction.Type.DEPOSIT
                    ? account.balance.add(amount) : account.balance.subtract(amount);
            if (next.signum() < 0) throw new AtmException("Số dư không đủ để rút tiền.");
            if (next.compareTo(MAX) > 0) throw new AtmException("Số dư vượt giới hạn hệ thống.");
            try (PreparedStatement p = c.prepareStatement("UPDATE accounts SET balance=? WHERE cmnd=?")) {
                p.setBigDecimal(1, next);
                p.setString(2, account.cmnd);
                p.executeUpdate();
            }
            account.balance = next;
            record(c, account, amount, type);
            return snapshot(c, account);
        });
    }

    private static void record(Connection c, Account account, BigDecimal amount, Transaction.Type type) throws SQLException {
        try (PreparedStatement p = c.prepareStatement(
                "INSERT INTO transactions(cmnd,amount,type,balance_after) VALUES(?,?,?,?)")) {
            p.setString(1, account.cmnd);
            p.setBigDecimal(2, amount);
            p.setString(3, type.name());
            p.setBigDecimal(4, account.balance);
            p.executeUpdate();
        }
    }

    private static BigDecimal validateMoney(BigDecimal value, boolean allowZero) throws AtmException {
        if (value == null || value.signum() < 0 || (!allowZero && value.signum() == 0) || value.compareTo(MAX) > 0)
            throw new AtmException(allowZero ? "Số tiền không hợp lệ." : "Số tiền giao dịch phải lớn hơn 0 và nằm trong giới hạn.");
        try { return value.setScale(0, RoundingMode.UNNECESSARY); }
        catch (ArithmeticException ex) { throw new AtmException("Số tiền VND phải là số nguyên."); }
    }

}
