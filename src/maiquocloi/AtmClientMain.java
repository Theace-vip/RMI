package maiquocloi;

import maiquocloi.ui.Launcher;

/** Run File (Shift+F6) để chạy ATM Client độc lập. */
public final class AtmClientMain {
    public static void main(String[] args) {
        String host = args.length > 0 ? args[0] : "127.0.0.1";
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 1099;
        Launcher.client(host, port);
    }
}
