package maiquocloi;

import java.math.BigDecimal;
import java.net.ServerSocket;
import java.sql.*;
import java.util.UUID;
import java.rmi.registry.LocateRegistry;
import java.util.concurrent.*;
import maiquocloi.model.*;
import maiquocloi.rmi.*;
import maiquocloi.server.*;
import maiquocloi.server.AdminAccess.Action;

/** Chạy bằng ant test. Không dùng thư viện kiểm thử bên ngoài. */
public final class RmiIntegrationTest {
    private static int checks;
    public static void main(String[] args) throws Exception {
        String schema = "atm_test_" + UUID.randomUUID().toString().replace("-", "");
        try (Connection c = Database.connect(""); Statement sql = c.createStatement()) {
            sql.executeUpdate("CREATE DATABASE `" + schema + "` CHARACTER SET utf8mb4");
            try {
                Database db = new Database(schema);
                db.initialize();
                sql.executeUpdate("ALTER TABLE " + schema + ".accounts DROP COLUMN pin_hash, DROP COLUMN pin_salt, DROP COLUMN approved, DROP COLUMN account_locked, DROP COLUMN transactions_locked");
                runTests(db, schema);
            } finally {
                sql.executeUpdate("DROP DATABASE `" + schema + "`");
            }
        }
    }

    private static void runTests(Database data, String schema) throws Exception {
        int port = availablePort();
        AtmServiceImpl service = new AtmServiceImpl(data);
        AdminAccess admin = service.admin;
        verify(admin.needsSetup(), "Cài đặt lần đầu");
        expectError(() -> service.listUsers(), "Chưa đăng nhập quản trị");
        expectError(() -> admin.setup("123"), "Mật khẩu admin quá ngắn");
        admin.setup("test-admin-123");
        expectError(() -> admin.setup("replacement"), "Không ghi đè admin");
        expectError(() -> admin.login("user", "test-admin-123"), "Sai tên quản trị");
        expectError(() -> admin.login("admin", "incorrect"), "Sai mật khẩu quản trị");
        admin.login("admin", "test-admin-123");
        ServerRuntime server = new ServerRuntime(service);
        try {
            server.start(port, "127.0.0.1");
            AtmService a = lookup(port);
            AtmService b = lookup(port);
            UserInfo user = service.addUser("nguyenvana", "123456789", "123456", "007654", bd("1000000"), bd("4.5"));
            verify(user.getBalance().equals(bd("1000000")), "Quản trị viên tạo tài khoản");
            verify(user.getTransactions().size() == 1, "Lưu giao dịch số dư ban đầu");
            verify(a.findUser("nguyenvana", "123456").getCmnd().equals("123456789"), "Tìm bằng tên đăng nhập + mật khẩu");
            verify(b.findUser("123456789", "123456").getName().equals("nguyenvana"), "Tìm bằng CMND + mật khẩu");
            expectError(() -> a.findUser("nguyenvana", "sai"), "Từ chối sai mật khẩu");
            expectError(() -> a.register("nguyenvanb", "123456789", "123456", "001234"), "Từ chối CMND trùng");
            expectError(() -> a.register("nguyenvanb", "123", "123456", "001234"), "Từ chối CMND sai");
            verify(a.deposit("nguyenvana", "123456", bd("500000")).getBalance().equals(bd("1500000")), "Gửi tiền từ xa");
            verify(b.withdraw("123456789", "123456", bd("200000"), "007654").getBalance().equals(bd("1300000")), "Rút tiền từ xa");
            expectError(() -> a.withdraw("123456789", "123456", bd("1400000"), "007654"), "Từ chối rút vượt số dư");
            expectError(() -> a.deposit("123456789", "123456", bd("-1")), "Từ chối số tiền âm");
            expectError(() -> a.deposit("123456789", "123456", bd("0")), "Từ chối số tiền bằng 0");
            expectError(() -> a.deposit("123456789", "123456", bd("1.5")), "Từ chối số tiền thập phân");
            expectError(() -> a.withdraw("123456789", "sai", bd("1000"), "007654"), "Không giao dịch nếu sai mật khẩu");
            ExecutorService pool = Executors.newFixedThreadPool(2);
            try {
                Future<UserInfo> t1 = pool.submit(() -> a.deposit("123456789", "123456", bd("10000")));
                Future<UserInfo> t2 = pool.submit(() -> b.deposit("123456789", "123456", bd("20000")));
                t1.get(15, TimeUnit.SECONDS); t2.get(15, TimeUnit.SECONDS);
            } finally { pool.shutdownNow(); }
            user = a.findUser("123456789", "123456");
            verify(user.getBalance().equals(bd("1330000")), "Hai ATM cập nhật đồng thời không mất giao dịch");
            verify(user.getTransactions().size() == 5, "Chỉ ghi giao dịch thành công");
            verify(user.getTransactions().get(2).getType() == Transaction.Type.WITHDRAW, "Lưu kiểu giao dịch");
            verify(user.getTransactions().get(2).getDate() != null, "Lưu ngày giao dịch");
            verify(service.listUsers().size() == 1, "Server quản lý danh sách");
            expectError(() -> a.register("NGUYENVANA", "012345678", "987654", "001234"), "Tên đăng nhập trùng dù khác mật khẩu và hoa thường");
            for (String invalid : new String[] {"", "abcde", "lợi123", "đan123", "abc def", " abcdef", "abcdef ", "abc\tdef", "a\u0301bcdef"}) {
                expectError(() -> a.register(invalid, "012345678", "123456", "001234"), "Từ chối tên đăng nhập không hợp lệ");
            }
            expectError(() -> service.addUser("Mai Loi", "012345678", "123456", "007654", bd("0"), bd("0")), "Kiểm tra tên ở Server");
            expectError(() -> b.findUser("001234567890", "5678"), "Chưa đăng ký không đăng nhập được");
            expectError(() -> a.register("dovanb", "001234567890", "123", "001234"), "Từ chối mật khẩu quá ngắn");
            for (String invalid : new String[] {null, "", "12345", "1234567", "12a345", "12345 "}) {
                expectError(() -> a.register("dovanb", "001234567890", "5678", invalid), "PIN đăng ký sai định dạng");
            }
            a.register("dovanb", "001234567890", "5678", "001234");
            String pending = "001234567890";
            verify(!service.listUsers().get(0).isApproved(), "Đăng ký mới chờ duyệt");
            expectError(() -> a.findUser("dovanb", "5678"), "Chờ duyệt không đăng nhập");
            expectError(() -> a.deposit(pending, "5678", bd("100")), "Chờ duyệt không giao dịch");
            expectError(() -> admin.apply(pending, Action.UNLOCK), "Không mở khóa để bỏ qua duyệt");
            admin.logout();
            expectError(() -> admin.apply(pending, Action.APPROVE), "Cần admin để duyệt");
            expectError(() -> service.addUser("another", "111111111", "123456", "123456", bd("0"), bd("0")), "Cần admin để tạo trực tiếp");
            admin.login("admin", "test-admin-123");
            admin.apply(pending, Action.APPROVE);
            expectError(() -> admin.apply(pending, Action.APPROVE), "Không duyệt lặp");
            admin.apply(pending, Action.FREEZE);
            verify(a.findUser(pending, "5678").isTransactionsLocked(), "Khóa giao dịch vẫn xem số dư");
            expectError(() -> a.deposit(pending, "5678", bd("100")), "Khóa gửi tiền");
            admin.apply("123456789", Action.FREEZE);
            expectError(() -> a.withdraw("123456789", "123456", bd("100"), "007654"), "Khóa rút tiền");
            admin.apply("123456789", Action.UNFREEZE);
            admin.apply(pending, Action.LOCK);
            expectError(() -> b.findUser(pending, "5678"), "Khóa tài khoản");
            admin.apply(pending, Action.UNFREEZE);
            expectError(() -> b.deposit(pending, "5678", bd("100")), "Mở giao dịch không mở tài khoản");
            admin.apply(pending, Action.FREEZE);
            admin.apply(pending, Action.UNLOCK);
            verify(a.findUser(pending, "5678").isTransactionsLocked(), "Mở tài khoản giữ khóa giao dịch");
            admin.apply(pending, Action.UNFREEZE);
            UserInfo empty = b.findUser("001234567890", "5678");
            verify(empty.getBalance().signum() == 0 && empty.getInterestRate().signum() == 0, "Đăng ký với số dư và lãi suất bằng 0");
            verify(empty.getTransactions().isEmpty() && service.listUsers().size() == 2, "Tài khoản chưa giao dịch");
            verify(b.findUser("001234567890", "5678").getName().equals("dovanb"), "Giữ số 0 đầu CCCD");
            verify(b.deposit("001234567890", "5678", bd("50000")).getBalance().equals(bd("50000")), "Gửi tiền sau đăng ký");
            String id = "001234567890";
            verify(empty.hasPin(), "Đã có PIN");
            expectError(() -> a.setInitialPin(id, "5678", "123456"), "Không thể ghi đè PIN");
            a.deposit(id, "5678", bd("20000000"));
            for (String invalid : new String[] {null, "1234", "12a456", "999999"}) {
                expectError(() -> b.withdraw(id, "5678", bd("1000"), invalid), "Từ chối PIN rút không hợp lệ");
            }
            expectError(() -> b.withdraw(id, "5678", bd("10000001"), "001234"), "Giới hạn 10 triệu");
            UserInfo unchanged = b.findUser(id, "5678");
            verify(unchanged.getBalance().equals(bd("20050000")) && unchanged.getTransactions().size() == 2,
                    "Không trừ tiền hoặc ghi lịch sử khi bị từ chối");
            verify(a.withdraw(id, "5678", bd("10000000"), "001234").getBalance().equals(bd("10050000")), "Rút đúng hạn mức");
            try (Connection c = Database.connect(schema); Statement sql = c.createStatement()) {
                sql.executeUpdate("UPDATE accounts SET pin_hash=NULL, pin_salt=NULL WHERE cmnd='001234567890'");
            }
            verify(!a.findUser(id, "5678").hasPin(), "Tài khoản cũ chưa có PIN");
            expectError(() -> b.withdraw(id, "5678", bd("1"), "001234"), "Không rút khi chưa có PIN");
            expectError(() -> a.setInitialPin(id, "sai", "000012"), "Tạo PIN cần đúng mật khẩu");
            expectError(() -> a.setInitialPin(id, "5678", "12"), "Từ chối PIN ngắn");
            verify(a.setInitialPin(id, "5678", "000012").hasPin(), "Thiết lập PIN lần đầu");
            admin.apply(id, Action.LOCK);
            admin.apply(id, Action.FREEZE);
            server.stop();
            AtmServiceImpl reloaded = new AtmServiceImpl(data);
            verify(!reloaded.admin.needsSetup(), "Lưu quản trị viên");
            expectError(() -> reloaded.listUsers(), "Đăng nhập lại khi khởi động");
            reloaded.admin.login("admin", "test-admin-123");
            expectError(() -> reloaded.findUser(id, "5678"), "Giữ trạng thái khóa sau khởi động");
            reloaded.admin.apply(id, Action.UNLOCK);
            verify(reloaded.findUser(id, "5678").isTransactionsLocked(), "Giữ khóa giao dịch sau khởi động");
            reloaded.admin.apply(id, Action.UNFREEZE);
            ServerRuntime restarted = new ServerRuntime(reloaded);
            try {
                int nextPort = availablePort();
                restarted.start(nextPort, "127.0.0.1");
                verify(lookup(nextPort).withdraw(id, "5678", bd("10000000"), "000012").getBalance().equals(bd("50000")), "PIN tồn tại khi khởi động lại, giới hạn theo từng lần");
                verify(lookup(nextPort).findUser("dovanb", "5678").getBalance().equals(bd("50000")), "Đăng nhập lại sau khi khởi động Server");
                user = lookup(nextPort).findUser("123456789", "123456");
                verify(user.getBalance().equals(bd("1330000")), "Số dư tồn tại sau khi khởi động lại");
                verify(user.getTransactions().size() == 5, "Lịch sử tồn tại sau khi khởi động lại");
                verify(user.getInterestRate().compareTo(bd("4.5")) == 0, "Lưu lãi suất");
            } finally { restarted.stop(); }
            System.out.println("PASS: " + checks + " checks");
        } finally {
            server.stop();
        }
    }

    private static AtmService lookup(int port) throws Exception {
        return (AtmService) LocateRegistry.getRegistry("127.0.0.1", port).lookup(AtmService.SERVICE_NAME);
    }
    private static int availablePort() throws Exception {
        for (int i = 0; i < 30; i++) {
            try (ServerSocket a = new ServerSocket(0)) {
                int port = a.getLocalPort();
                if (port < 1024 || port > 65534) continue;
                try (ServerSocket b = new ServerSocket(port + 1)) { return port; }
                catch (java.io.IOException ignored) { }
            }
        }
        throw new IllegalStateException("Không tìm được hai cổng trống liên tiếp.");
    }
    private static BigDecimal bd(String v) { return new BigDecimal(v); }
    private static void verify(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
        checks++;
        System.out.println("[OK] " + label);
    }
    private static void expectError(Checked operation, String label) throws Exception {
        try { operation.run(); }
        catch (AtmException expected) { verify(true, label); return; }
        throw new AssertionError(label + " — không báo lỗi.");
    }
    private interface Checked { void run() throws Exception; }
}
