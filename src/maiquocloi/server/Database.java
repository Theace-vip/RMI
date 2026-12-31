package maiquocloi.server;

import java.io.InputStream;
import java.sql.*;
import java.util.Scanner;
import maiquocloi.rmi.AtmException;

public final class Database {
    private final String name;

    public Database(String name) {
        if (!name.matches("[a-zA-Z0-9_]{1,64}")) throw new IllegalArgumentException("Tên CSDL không hợp lệ.");
        this.name = name;
    }

    private static String config(String key, String fallback) {
        String value = System.getenv(key);
        return value == null ? fallback : value;
    }

    public static Connection connect(String database) throws SQLException {
        String url = "jdbc:mysql://" + config("ATM_DB_HOST", "127.0.0.1") + ":"
                + config("ATM_DB_PORT", "3307") + "/" + database
                + "?characterEncoding=UTF-8&connectTimeout=3000&socketTimeout=10000";
        return DriverManager.getConnection(url, config("ATM_DB_USER", "root"), config("ATM_DB_PASSWORD", ""));
    }

    public void initialize() throws SQLException {
        try (Connection c = connect(""); Statement s = c.createStatement()) {
            s.executeUpdate("CREATE DATABASE IF NOT EXISTS `" + name + "` CHARACTER SET utf8mb4");
        }
        try (Connection c = connect(name); Statement s = c.createStatement()) {
            InputStream sql = Database.class.getResourceAsStream("schema.sql");
            if (sql == null) throw new SQLException("Thiếu schema.sql. Hãy Clean and Build lại project.");
            try (Scanner scanner = new Scanner(sql, "UTF-8").useDelimiter(";")) {
                while (scanner.hasNext()) {
                    String statement = scanner.next().trim();
                    if (!statement.isEmpty()) s.executeUpdate(statement);
                }
            }
            java.util.Set<String> existing = new java.util.HashSet<>();
            try (ResultSet rows = s.executeQuery("SELECT * FROM accounts WHERE 1=0")) {
                ResultSetMetaData columns = rows.getMetaData();
                for (int i = 1; i <= columns.getColumnCount(); i++) {
                    existing.add(columns.getColumnName(i));
                }
            }
            // Các tài khoản cũ đã hoạt động trước khi bổ sung bước duyệt.
            String[] additions = {"pin_salt BINARY(16) NULL", "pin_hash BINARY(32) NULL",
                    "approved BOOLEAN NOT NULL DEFAULT 1", "account_locked BOOLEAN NOT NULL DEFAULT 0",
                    "transactions_locked BOOLEAN NOT NULL DEFAULT 0"};
            for (String definition : additions) {
                if (!existing.contains(definition.split(" ")[0]))
                    s.executeUpdate("ALTER TABLE accounts ADD COLUMN " + definition);
            }
        }
    }

    interface Work<T> {
        T run(Connection c) throws SQLException, AtmException;
    }

    <T> T transaction(Work<T> work) throws AtmException {
        try (Connection c = connect(name)) {
            c.setAutoCommit(false);
            try {
                T result = work.run(c);
                c.commit();
                return result;
            } catch (SQLException | AtmException | RuntimeException ex) {
                try { c.rollback(); } catch (SQLException failure) { ex.addSuppressed(failure); }
                throw ex;
            }
        } catch (SQLException ex) {
            if (ex.getErrorCode() == 1062) throw new AtmException("CMND/CCCD này đã tồn tại.");
            ex.printStackTrace();
            throw new AtmException("Lỗi MySQL. Kiểm tra XAMPP và tải lại số dư trước khi thử lại.");
        }
    }
}
