package shared;

import java.rmi.Remote;
import java.rmi.RemoteException;

/**
 * Giao dien tu xa cho thu vien phan so.
 */
public interface FractionInterface extends Remote {

    /** Cong hai phan so va tra ve ket qua. */
    Fraction add(Fraction a, Fraction b) throws RemoteException;
}
