package maiquocloi.server;

import java.math.BigInteger;
import maiquocloi.model.PhanSo;
import maiquocloi.rmi.ThuVien;

public final class ThuVienImpl implements ThuVien {
    @Override
    public PhanSo cong(PhanSo a, PhanSo b) {
        BigInteger tu = a.getTu().multiply(b.getMau()).add(b.getTu().multiply(a.getMau()));
        BigInteger mau = a.getMau().multiply(b.getMau());
        PhanSo tong = new PhanSo(tu, mau);
        System.out.println(a + " + (" + b + ") = " + tong);
        return tong;
    }
}
