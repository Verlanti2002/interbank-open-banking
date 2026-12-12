package interbank.bank;

import interbank.interfaces.BankRemote;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;

/**
 * Entry point for a standalone banking institution RMI server.
 * <p>
 * Creates a dedicated RMI registry on the bank's configured port (e.g., 1101, 1102, 1103),
 * exports the {@link BankRemoteImpl} service, and binds it so the central coordinator
 * can reach this bank independently of other nodes.
 */
public class BankServer {

    private static final String SERVER_HOST = "127.0.0.1";

    /**
     * Strong static reference to the remote implementation to prevent
     * Java's Garbage Collector from reclaiming the exported RMI object.
     */
    private static BankRemoteImpl implementation;

    /**
     * Starts the bank RMI server using command-line configuration arguments.
     *
     * @param args expected arguments: {@code <bankId> <bankName> <rmiPort> <serviceName>}
     */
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
            // Ensure RMI stubs advertise the local loopback IP address
            System.setProperty("java.rmi.server.hostname", SERVER_HOST);

            // Start a dedicated RMI registry on this bank's port so coordinator crashes do not affect it
            Registry registry = LocateRegistry.createRegistry(rmiPort);

            // Instantiate and export the remote bank object on the same TCP port
            implementation = new BankRemoteImpl(bankId, bankName);
            BankRemote bank = (BankRemote) UnicastRemoteObject.exportObject(implementation, rmiPort);

            // Bind the remote stub in the local registry
            registry.rebind(serviceName, bank);

            System.out.println(bankName + " server started successfully!");
            System.out.println("Bank ID: " + bankId);
            System.out.println("RMI Registry: " + rmiPort);
            System.out.println("Service name: " + serviceName);

        } catch (Exception e) {
            System.err.println("Unable to start " + bankName + " server.");
            e.printStackTrace();
            System.exit(1);
        }
    }
}