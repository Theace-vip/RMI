package maiquocloi.rmi;

import java.math.BigDecimal;
import java.rmi.Remote;
import java.rmi.RemoteException;
import maiquocloi.model.UserInfo;

/** Đối tượng quản lý người dùng được triệu gọi từ xa (Java RMI). */
public interface AtmService extends Remote {
    String SERVICE_NAME = "ATMService";

    BigDecimal WITHDRAW_LIMIT = new BigDecimal("10000000");
    String PIN_RULE = "Mã PIN phải gồm đúng 6 chữ số.";
    String LIMIT_MESSAGE = "Mỗi lần chỉ được rút tối đa 10.000.000 ₫.";

    java.util.regex.Pattern PIN_PATTERN = java.util.regex.Pattern.compile("[0-9]{6}");

    void register(String name, String cmnd, String password, String pin)
            throws RemoteException, AtmException;

    UserInfo setInitialPin(String cmnd, String password, String pin)
            throws RemoteException, AtmException;

    UserInfo findUser(String nameOrCmnd, String password)
            throws RemoteException, AtmException;

    UserInfo deposit(String nameOrCmnd, String password, BigDecimal amount)
            throws RemoteException, AtmException;

    UserInfo withdraw(String nameOrCmnd, String password, BigDecimal amount, String pin)
            throws RemoteException, AtmException;
}
