package maiquocloi.model;

import java.io.Serializable;
import java.math.BigInteger;

public final class PhanSo implements Serializable {
    private static final long serialVersionUID = 1L;
    private final BigInteger tu;
    private final BigInteger mau;

    public PhanSo(BigInteger tu, BigInteger mau) {
        if (mau.signum() == 0) throw new IllegalArgumentException("Mẫu số phải khác 0.");
        BigInteger ucln = tu.gcd(mau);
        if (mau.signum() < 0) ucln = ucln.negate();
        this.tu = tu.divide(ucln);
        this.mau = mau.divide(ucln);
    }

    public BigInteger getTu() { return tu; }
    public BigInteger getMau() { return mau; }

    @Override
    public String toString() {
        return mau.equals(BigInteger.ONE) ? tu.toString() : tu + "/" + mau;
    }
}
