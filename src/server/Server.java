package server;

import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import shared.FractionInterface;

/**
 * Server: tao registry, tao doi tuong thu vien phan so va dang ky voi registry.
 */
public class Server {

    public static void main(String[] args) {
        int port = 1099;
        String name = "FractionService";
        try {
            if (args.length >= 1) {
                port = Integer.parseInt(args[0]);
            }
            if (args.length >= 2) {
                name = args[1];
            }

            // Neu rmiregistry da chay o port nay thi dung lai, nguoc lai tao moi.
            Registry registry;
            try {
                registry = LocateRegistry.createRegistry(port);
            } catch (RemoteException e) {
                registry = LocateRegistry.getRegistry(port);
            }

            FractionInterface service = new FractionImpl();
            registry.rebind(name, service);

            System.out.println("Server dang chay o port " + port);
            System.out.println("Da dang ky doi tuong thu vien: " + name);
            System.out.println("Cho client goi tu xa...");
        } catch (Exception e) {
            System.err.println("Loi server: " + e);
            e.printStackTrace();
        }
    }
}
