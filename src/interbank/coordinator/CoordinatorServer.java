package interbank.coordinator;

import interbank.interfaces.CoordinatorRemote;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;

/**
 * Entry point for the central InterBank Coordinator RMI server.
 * <p>
 * Creates the main RMI registry on port {@code 1099}, exports the
 * {@link CoordinatorRemoteImpl} object on the same port, and binds it
 * under {@code InterBankService} so clients can connect.
 */
public class CoordinatorServer {

    /**
     * Strong static reference to the coordinator implementation to prevent
     * Java's Garbage Collector from reclaiming the exported RMI object.
     */
    private static CoordinatorRemoteImpl implementation;

    private static final String SERVER_HOST = "127.0.0.1";
    private static final int REGISTRY_PORT = 1099;
    private static final String SERVICE_NAME = "InterBankService";

    /**
     * Starts the InterBank Coordinator RMI registry and remote service.
     *
     * @param args command-line arguments (not used)
     */
    public static void main(String[] args) {

        try {
            // Ensure RMI stubs advertise the local loopback IP address
            System.setProperty("java.rmi.server.hostname", SERVER_HOST);

            // Create the central RMI registry on port 1099
            Registry registry = LocateRegistry.createRegistry(REGISTRY_PORT);

            // Instantiate and export the coordinator remote object on REGISTRY_PORT
            implementation = new CoordinatorRemoteImpl();
            CoordinatorRemote coordinator = (CoordinatorRemote) UnicastRemoteObject.exportObject(implementation, REGISTRY_PORT);

            // Bind the coordinator stub in the registry for client lookups
            registry.rebind(SERVICE_NAME, coordinator);

            System.out.println("InterBank Coordinator started successfully!");
            System.out.println("Registry port: " + REGISTRY_PORT);
            System.out.println("Service name: " + SERVICE_NAME);

        } catch (Exception e) {
            System.err.println("Unable to start InterBank Coordinator.");
            e.printStackTrace();
            System.exit(1);
        }
    }
}