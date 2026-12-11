package interbank.bank;

import interbank.interfaces.BankRemote;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;

// Starts a banking institution server and registers its remote service
public class BankServer {

    private static final String SERVER_HOST = "127.0.0.1";

    // Keep a strong static reference so the Garbage Collector never collects the remote object
    private static BankRemoteImpl implementation;

    public static void main(String[] args) {

        if (args.length != 4) {
            System.err.println("Usage: BankServer <bankId> <bankName> <rmiPort> <serviceName>");
            System.exit(1);
        }

        String bankId = args[0];
        String bankName = args[1];
        int rmiPort;

        try {
            rmiPort = Integer.parseInt(args[2]);
        } catch (NumberFormatException e) {
            System.err.println("Invalid RMI port: " + args[2]);
            return;
        }

        String serviceName = args[3];

        try {
            // Configures the hostname advertised by the RMI server
            System.setProperty("java.rmi.server.hostname", SERVER_HOST);

            // Creates a dedicated RMI registry for this bank on its own port
            Registry registry = LocateRegistry.createRegistry(rmiPort);

            // Creates and exports the bank implementation
            implementation = new BankRemoteImpl(bankId, bankName);

            BankRemote bank = (BankRemote) UnicastRemoteObject.exportObject(implementation, rmiPort);

            // Registers the bank service
            registry.rebind(serviceName, bank);

            System.out.println(bankName + " server started successfully!");
            System.out.println("Bank ID: " + bankId);
            System.out.println("RMI Registry & Object port: " + rmiPort);
            System.out.println("Service name: " + serviceName);

        } catch (Exception e) {
            System.err.println("Unable to start " + bankName + " server.");
            e.printStackTrace();
            System.exit(1);
        }
    }
}