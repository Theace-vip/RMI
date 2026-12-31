package maiquocloi;

import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import maiquocloi.rmi.ThuVien;
import maiquocloi.server.ThuVienImpl;

public final class Bai1Server {
    private static final ThuVienImpl THU_VIEN = new ThuVienImpl();
    private static Registry registry;

    public static void main(String[] args) throws RemoteException {
        registry = LocateRegistry.createRegistry(ThuVien.PORT);
        registry.rebind(ThuVien.NAME, UnicastRemoteObject.exportObject(THU_VIEN, 0));
        System.out.println("Server cộng phân số đang chạy trên cổng " + ThuVien.PORT);
    }
}
