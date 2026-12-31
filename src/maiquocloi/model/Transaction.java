package maiquocloi.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Một giao dịch thành công trên tài khoản. */
public final class Transaction implements Serializable {
    private static final long serialVersionUID = 1L;
    public enum Type { DEPOSIT, WITHDRAW }

    private final LocalDateTime date;
    private final BigDecimal amount;
    private final Type type;
    private final BigDecimal balanceAfter;

    public Transaction(LocalDateTime date, BigDecimal amount, Type type, BigDecimal balanceAfter) {
        this.date = date;
        this.amount = amount;
        this.type = type;
        this.balanceAfter = balanceAfter;
    }
    public LocalDateTime getDate() { return date; }
    public BigDecimal getAmount() { return amount; }
    public Type getType() { return type; }
    public BigDecimal getBalanceAfter() { return balanceAfter; }
}
