package maiquocloi.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Bản sao thông tin tài khoản được trả về cho ATM qua RMI. Không chứa mật khẩu. */
public final class UserInfo implements Serializable {
    private static final long serialVersionUID = 1L;
    private final boolean approved, accountLocked, transactionsLocked;
    private final boolean hasPin;
    private final String name;
    private final String cmnd;
    private final BigDecimal balance;
    private final BigDecimal interestRate;
    private final List<Transaction> transactions;

    public UserInfo(String name, String cmnd, BigDecimal balance, BigDecimal interestRate, List<Transaction> transactions, boolean hasPin,
                    boolean approved, boolean accountLocked, boolean transactionsLocked) {
        this.approved = approved;
        this.accountLocked = accountLocked;
        this.transactionsLocked = transactionsLocked;
        this.hasPin = hasPin;
        this.name = name;
        this.cmnd = cmnd;
        this.balance = balance;
        this.interestRate = interestRate;
        this.transactions = Collections.unmodifiableList(new ArrayList<Transaction>(transactions));
    }
    public boolean isApproved() { return approved; }
    public boolean isAccountLocked() { return accountLocked; }
    public boolean isTransactionsLocked() { return transactionsLocked; }
    public boolean hasPin() { return hasPin; }
    public String getName() { return name; }
    public String getCmnd() { return cmnd; }
    public BigDecimal getBalance() { return balance; }
    public BigDecimal getInterestRate() { return interestRate; }
    public List<Transaction> getTransactions() { return transactions; }
}
