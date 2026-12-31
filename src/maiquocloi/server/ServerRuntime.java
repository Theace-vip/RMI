package maiquocloi.server;

import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import maiquocloi.rmi.AtmService;

/** Quản lý vòng đời của RMI Registry và đối tượng ATMService. */
public final class ServerRuntime {
    private final AtmServiceImpl service;
    private Registry registry;
    private int port;

    public ServerRuntime(AtmServiceImpl service) { this.service = service; }

    public synchronized void start(int chosenPort, String host) throws RemoteException {
        if (registry != null) return;
        if (chosenPort < 1024 || chosenPort > 65534) throw new IllegalArgumentException("Cổng phải nằm trong 1024–65534.");
        if (host != null && !host.trim().isEmpty()) System.setProperty("java.rmi.server.hostname", host.trim());
        Registry created = LocateRegistry.createRegistry(chosenPort);
        boolean exported = false;
        try {
            AtmService stub = (AtmService) UnicastRemoteObject.exportObject(service, chosenPort + 1);
            exported = true;
            created.rebind(AtmService.SERVICE_NAME, stub);
            registry = created;
            port = chosenPort;
        } catch (RemoteException | RuntimeException ex) {
            if (exported) try { UnicastRemoteObject.unexportObject(service, true); } catch (Exception ignored) { }
            try { UnicastRemoteObject.unexportObject(created, true); } catch (Exception ignored) { }
            throw ex;
        }
    }

    public synchronized void stop() {
        if (registry == null) return;
        try { registry.unbind(AtmService.SERVICE_NAME); } catch (Exception ignored) { }
        try { UnicastRemoteObject.unexportObject(service, true); } catch (Exception ignored) { }
        try { UnicastRemoteObject.unexportObject(registry, true); } catch (Exception ignored) { }
        registry = null;
    }

    public synchronized boolean isRunning() { return registry != null; }
    public synchronized int getPort() { return port; }
}
