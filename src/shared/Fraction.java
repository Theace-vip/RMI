package shared;

import java.io.Serializable;
import java.math.BigInteger;

/**
 * Phan so: tu so (numerator) va mau so (denominator).
 * Serializable de truyen qua RMI.
 */
public class Fraction implements Serializable {

    private static final long serialVersionUID = 1L;

    private int numerator;
    private int denominator;

    public Fraction(int numerator, int denominator) {
        if (denominator == 0) {
            throw new IllegalArgumentException("Mau so khong duoc bang 0");
        }
        // Luon luu mau so duong va rut gon.
        if (denominator < 0) {
            numerator = -numerator;
            denominator = -denominator;
        }
        int g = gcd(Math.abs(numerator), denominator);
        this.numerator = numerator / g;
        this.denominator = denominator / g;
    }

    public int getNumerator() {
        return numerator;
    }

    public int getDenominator() {
        return denominator;
    }

    /** Cong hai phan so: a/b + c/d = (a*d + c*b) / (b*d). */
    public Fraction add(Fraction other) {
        int num = this.numerator * other.denominator
                + other.numerator * this.denominator;
        int den = this.denominator * other.denominator;
        return new Fraction(num, den);
    }

    private static int gcd(int a, int b) {
        if (a == 0) {
            return b == 0 ? 1 : b;
        }
        return b == 0 ? a : gcd(b, a % b);
    }

    @Override
    public String toString() {
        return numerator + "/" + denominator;
    }
}
