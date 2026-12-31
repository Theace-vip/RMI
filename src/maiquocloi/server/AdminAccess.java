package maiquocloi.server;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.*;
import maiquocloi.rmi.AtmException;

/** Chỉ dùng cục bộ trên Server, không xuất qua RMI. */
public final class AdminAccess {
    private final Database db;
    private volatile boolean authenticated;

    AdminAccess(Database db) { this.db = db; }

    public boolean needsSetup() throws AtmException {
        return db.transaction(c -> {
            try (Statement s = c.createStatement();
                 ResultSet row = s.executeQuery("SELECT 1 FROM administrators WHERE username='admin'")) {
                return !row.next();
            }
        });
    }

    public void setup(String password) throws AtmException {
        if (password == null || password.trim().length() < 8 || password.length() > 128)
            throw new AtmException("Mật khẩu admin cần từ 8 đến 128 ký tự.");
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        db.transaction(c -> {
            try (PreparedStatement p = c.prepareStatement(
                    "INSERT INTO administrators(username,salt,password_hash) VALUES('admin',?,?)")) {
                p.setBytes(1, salt);
                p.setBytes(2, Account.hash(password, salt));
                p.executeUpdate();
            } catch (SQLException e) {
                if (e.getErrorCode() == 1062) throw new AtmException("Đã có tài khoản admin.");
                throw e;
            }
            return null;
        });
    }

    public void login(String username, String password) throws AtmException {
        authenticated = false;
        authenticated = db.transaction(c -> {
            try (Statement s = c.createStatement();
                 ResultSet row = s.executeQuery("SELECT salt,password_hash FROM administrators WHERE username='admin'")) {
                if (!"admin".equals(username) || password == null || !row.next() ||
                        !MessageDigest.isEqual(row.getBytes("password_hash"), Account.hash(password, row.getBytes("salt"))))
                    throw new AtmException("Sai tài khoản hoặc mật khẩu quản trị.");
                return true;
            }
        });
    }

    public void logout() { authenticated = false; }

    void requireLogin() throws AtmException {
        if (!authenticated) throw new AtmException("Vui lòng đăng nhập quản trị.");
    }

    public enum Action {
        APPROVE("Duyệt", "approved=1 WHERE approved=0"),
        LOCK("Khóa tài khoản", "account_locked=1 WHERE approved=1 AND account_locked=0"),
        UNLOCK("Mở tài khoản", "account_locked=0 WHERE approved=1 AND account_locked=1"),
        FREEZE("Khóa giao dịch", "transactions_locked=1 WHERE approved=1 AND transactions_locked=0"),
        UNFREEZE("Mở giao dịch", "transactions_locked=0 WHERE approved=1 AND transactions_locked=1");

        public final String label;
        private final String update;
        Action(String label, String update) { this.label = label; this.update = update; }
    }

    public void apply(String cmnd, Action action) throws AtmException {
        requireLogin();
        db.transaction(c -> {
            try (PreparedStatement p = c.prepareStatement("UPDATE accounts SET " + action.update + " AND cmnd=?")) {
                p.setString(1, cmnd);
                if (p.executeUpdate() != 1) throw new AtmException("Trạng thái tài khoản đã thay đổi. Hãy kiểm tra lại.");
            }
            return null;
        });
    }
}