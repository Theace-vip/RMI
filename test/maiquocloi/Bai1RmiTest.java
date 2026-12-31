package maiquocloi;

import java.math.BigInteger;
import java.rmi.registry.LocateRegistry;
import maiquocloi.model.PhanSo;
import maiquocloi.rmi.ThuVien;

/** Chạy sau khi mở Bai1Server. */
public class Bai1RmiTest {
    private static PhanSo ps(long tu, long mau) {
        return new PhanSo(BigInteger.valueOf(tu), BigInteger.valueOf(mau));
    }

    private static void check(PhanSo actual, String expected) {
        if (!expected.equals(actual.toString())) throw new AssertionError(actual + " != " + expected);
    }

    public static void main(String[] args) throws Exception {
        int port = args.length == 0 ? ThuVien.PORT : Integer.parseInt(args[0]);
        ThuVien tv = (ThuVien) LocateRegistry.getRegistry("localhost", port).lookup(ThuVien.NAME);
        check(tv.cong(ps(1, 2), ps(1, 3)), "5/6");
        check(tv.cong(ps(1, -2), ps(2, 4)), "0");
        check(tv.cong(ps(-3, 4), ps(1, 4)), "-1/2");
        check(tv.cong(ps(Long.MAX_VALUE, 2), ps(Long.MAX_VALUE, 2)), "9223372036854775807");
        check(tv.cong("client-A", new PhanSo("02", "4"), new PhanSo("1", "3")), "5/6");
        for (String mau : new String[]{"0", "abc", ""}) {
            try {
                tv.cong("client-B", new PhanSo("1", mau), ps(1, 2));
                throw new AssertionError("Mẫu không hợp lệ vẫn được chấp nhận");
            } catch (IllegalArgumentException expected) {
                if (expected.getMessage() == null) throw expected;
            }
        }
        System.out.println("OK - 8 tests");
    }
}
