package server;

import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import shared.Fraction;
import shared.FractionInterface;

/**
 * Cai dat doi tuong thu vien phan so tren server.
 */
public class FractionImpl extends UnicastRemoteObject implements FractionInterface {

    private static final long serialVersionUID = 1L;

    public FractionImpl() throws RemoteException {
        super();
    }

    @Override
    public Fraction add(Fraction a, Fraction b) throws RemoteException {
        return a.add(b);
    }
}
