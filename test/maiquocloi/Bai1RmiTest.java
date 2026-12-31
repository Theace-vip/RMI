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
        ThuVien tv = (ThuVien) LocateRegistry.getRegistry("localhost", ThuVien.PORT).lookup(ThuVien.NAME);
        check(tv.cong(ps(1, 2), ps(1, 3)), "5/6");
        check(tv.cong(ps(1, -2), ps(2, 4)), "0");
        check(tv.cong(ps(-3, 4), ps(1, 4)), "-1/2");
        check(tv.cong(ps(Long.MAX_VALUE, 2), ps(Long.MAX_VALUE, 2)), "9223372036854775807");
        try {
            ps(1, 0);
            throw new AssertionError("Mẫu bằng 0 vẫn được chấp nhận");
        } catch (IllegalArgumentException expected) {
            System.out.println("OK - 5 tests");
        }
    }
}
