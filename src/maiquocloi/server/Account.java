package maiquocloi.server;

import java.math.BigDecimal;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import maiquocloi.model.Transaction;
import maiquocloi.model.UserInfo;

final class Account {

    final String name;
    final String cmnd;
    final byte[] salt;
    final byte[] passwordHash;
    byte[] pinSalt;
    byte[] pinHash;
    boolean approved, accountLocked, transactionsLocked;
    BigDecimal balance;
    final BigDecimal interestRate;
    final List<Transaction> transactions = new ArrayList<Transaction>();

    Account(String name, String cmnd, String password, String pin, BigDecimal balance, BigDecimal interestRate) {
        this.name = name;
        this.cmnd = cmnd;
        this.balance = balance;
        this.interestRate = interestRate;
        salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        passwordHash = hash(password, salt);
        setPin(pin);
    }

    Account(String name, String cmnd, byte[] salt, byte[] passwordHash, byte[] pinSalt, byte[] pinHash, BigDecimal balance, BigDecimal rate) {
        this.name = name;
        this.cmnd = cmnd;
        this.salt = salt;
        this.passwordHash = passwordHash;
        this.pinSalt = pinSalt;
        this.pinHash = pinHash;
        this.balance = balance;
        this.interestRate = rate;
    }

    void setPin(String pin) {
        pinSalt = new byte[16];
        new SecureRandom().nextBytes(pinSalt);
        pinHash = hash(pin, pinSalt);
    }

    boolean matchesPin(String pin) {
        return pinHash != null && pinSalt != null && MessageDigest.isEqual(pinHash, hash(pin, pinSalt));
    }

    boolean matches(String password) {
        return password != null && MessageDigest.isEqual(passwordHash, hash(password, salt));
    }

    static byte[] hash(String password, byte[] salt) {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, 120000, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Không thể mã hóa mật khẩu.", ex);
        } finally { spec.clearPassword(); }
    }
    UserInfo snapshot() {
        return new UserInfo(name, cmnd, balance, interestRate, transactions, pinHash != null,
                approved, accountLocked, transactionsLocked);
    }
}
