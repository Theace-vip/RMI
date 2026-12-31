package maiquocloi.rmi;

import java.rmi.Remote;
import java.rmi.RemoteException;
import maiquocloi.model.PhanSo;

public interface ThuVien extends Remote {
    int PORT = 11991;
    String NAME = "ThuVienPhanSo";

    PhanSo cong(PhanSo a, PhanSo b) throws RemoteException;
    PhanSo cong(String clientId, PhanSo a, PhanSo b) throws RemoteException;
}
