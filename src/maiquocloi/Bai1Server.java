package maiquocloi;

import java.rmi.RemoteException;
import java.rmi.NoSuchObjectException;
import java.rmi.Remote;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import maiquocloi.rmi.ThuVien;
import maiquocloi.ui.Bai1ServerFrame;
import maiquocloi.server.ThuVienImpl;

public final class Bai1Server {
    private final ThuVienImpl service;
    private Registry registry;

    public Bai1Server(ThuVienImpl.NhatKy nhatKy) {
        service = new ThuVienImpl(nhatKy);
    }

    public void start(int port) throws RemoteException {
        if (registry != null) return;
        try {
            registry = LocateRegistry.createRegistry(port);
            registry.rebind(ThuVien.NAME, UnicastRemoteObject.exportObject(service, 0));
        } catch (RemoteException ex) {
            stop();
            throw ex;
        }
    }

    public void stop() {
        if (registry != null) unexport(registry);
        unexport(service);
        registry = null;
    }

    private void unexport(Remote object) {
        try {
            UnicastRemoteObject.unexportObject(object, true);
        } catch (NoSuchObjectException ignored) {
            // Có thể chưa export nếu khởi động thất bại.
        }
    }

    public static void main(String[] args) {
        Bai1ServerFrame.open();
    }
}
