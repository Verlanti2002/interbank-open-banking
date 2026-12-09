
package interbank.bank;

import interbank.interfaces.BankRemote;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;

// Starts a banking institution server and registers its remote service
public class BankServer {

    private static final String REGISTRY_HOST = "127.0.0.1";
    private static final int REGISTRY_PORT = 1099;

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
            System.setProperty("java.rmi.server.hostname", REGISTRY_HOST);

            // Connects to the existing RMI registry
            Registry registry = LocateRegistry.getRegistry(
                    REGISTRY_HOST,
                    REGISTRY_PORT
            );

            // Creates and exports the bank implementation
            BankRemoteImpl implementation =
                    new BankRemoteImpl(bankId, bankName);

            BankRemote bank = (BankRemote) UnicastRemoteObject.exportObject(implementation, rmiPort);

            // Registers the bank service
            registry.rebind(serviceName, bank);

            System.out.println(bankName + " server started successfully!");
            System.out.println("Bank ID: " + bankId);
            System.out.println("Registry port: " + REGISTRY_PORT);
            System.out.println("Bank RMI port: " + rmiPort);
            System.out.println("Service name: " + serviceName);

        } catch (Exception e) {
            System.err.println("Unable to start " + bankName + " server.");
            e.printStackTrace();
            System.exit(1);
        }
    }
}
