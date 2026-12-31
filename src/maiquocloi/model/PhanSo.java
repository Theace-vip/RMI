package maiquocloi.model;

import java.io.Serializable;
import java.math.BigInteger;

public final class PhanSo implements Serializable {
    private static final long serialVersionUID = 2L;
    private final String tu;
    private final String mau;

    // Giữ nguyên dữ liệu Client nhập để Server kiểm tra và ghi lịch sử.
    public PhanSo(String tu, String mau) {
        this.tu = tu;
        this.mau = mau;
    }

    public PhanSo(BigInteger tu, BigInteger mau) {
        if (mau.signum() == 0) throw new IllegalArgumentException("Mẫu số phải khác 0.");
        BigInteger ucln = tu.gcd(mau);
        if (mau.signum() < 0) ucln = ucln.negate();
        this.tu = tu.divide(ucln).toString();
        this.mau = mau.divide(ucln).toString();
    }

    public BigInteger getTu() { return new BigInteger(tu.trim()); }
    public BigInteger getMau() { return new BigInteger(mau.trim()); }
    public String getTuNhap() { return tu; }
    public String getMauNhap() { return mau; }

    @Override
    public String toString() {
        return "1".equals(mau) ? tu : tu + "/" + mau;
    }
}
