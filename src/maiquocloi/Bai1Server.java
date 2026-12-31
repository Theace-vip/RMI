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

    public void start(String host, int port) throws RemoteException {
        if (registry != null) return;
        if (host.isEmpty() || host.equals("0.0.0.0") || host.contains("/") ||
                host.contains("@") || host.contains("?") || host.contains("#") ||
                !host.equalsIgnoreCase(java.net.URI.create("rmi://" + host).getHost())) {
            throw new IllegalArgumentException("Địa chỉ Server không hợp lệ.");
        }
        System.setProperty("java.rmi.server.hostname", host);
        try {
            registry = LocateRegistry.createRegistry(port);
            // Dùng chung một cổng TCP để Client không phải kết nối thêm cổng ngẫu nhiên.
            registry.rebind(ThuVien.NAME, UnicastRemoteObject.exportObject(service, port));
        } catch (RemoteException | RuntimeException ex) {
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
