package client;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.util.Scanner;
import shared.Fraction;
import shared.FractionInterface;

/**
 * Client: tao 2 doi tuong phan so va goi tu xa thu vien o server de cong.
 */
public class Client {

    public static void main(String[] args) {
        String host = args.length >= 1 ? args[0] : "localhost";
        int port = args.length >= 2 ? Integer.parseInt(args[1]) : 1099;
        String name = args.length >= 3 ? args[2] : "FractionService";

        try {
            Registry registry = LocateRegistry.getRegistry(host, port);
            FractionInterface service = (FractionInterface) registry.lookup(name);

            System.out.println("Ket noi server " + host + ":" + port + " thanh cong.");
            System.out.println("Nhap phan so a/b, vi du: 1/2");

            Scanner sc = new Scanner(System.in);
            Fraction f1 = readFraction(sc, "Phan so 1");
            Fraction f2 = readFraction(sc, "Phan so 2");

            Fraction result = service.add(f1, f2);
            System.out.println("Ket qua: " + f1 + " + " + f2 + " = " + result);
            sc.close();
        } catch (Exception e) {
            System.err.println("Loi client: " + e);
            e.printStackTrace();
        }
    }

    private static Fraction readFraction(Scanner sc, String label) {
        while (true) {
            System.out.print(label + " (tu/mau): ");
            String line = sc.nextLine().trim();
            String[] parts = line.split("/");
            try {
                if (parts.length != 2) {
                    throw new IllegalArgumentException("Dang phai la a/b");
                }
                int num = Integer.parseInt(parts[0].trim());
                int den = Integer.parseInt(parts[1].trim());
                return new Fraction(num, den);
            } catch (Exception e) {
                System.out.println("Nhap sai (" + e.getMessage() + "). Nhap lai.");
            }
        }
    }
}
