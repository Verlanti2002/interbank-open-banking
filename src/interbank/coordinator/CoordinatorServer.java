
package interbank.coordinator;

import interbank.interfaces.CoordinatorRemote;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;

// Starts the InterBank coordinator and registers its remote service
public class CoordinatorServer {

    // Keep a strong static reference so the Garbage Collector never collects the remote object
    private static CoordinatorRemoteImpl implementation;
    private static final int REGISTRY_PORT = 1099;
    private static final int COORDINATOR_PORT = 1100;

    private static final String SERVICE_NAME = "InterBankService";

    public static void main(String[] args) {

        try {
            // Configures the hostname advertised by the RMI server
            System.setProperty("java.rmi.server.hostname", "127.0.0.1");

            // Creates the RMI registry
            Registry registry = LocateRegistry.createRegistry(REGISTRY_PORT);

            // Creates and exports the coordinator implementation
            implementation = new CoordinatorRemoteImpl();

            CoordinatorRemote coordinator = (CoordinatorRemote) UnicastRemoteObject.exportObject(implementation, COORDINATOR_PORT);

            // Registers the coordinator service
            registry.rebind(SERVICE_NAME, coordinator);

            System.out.println("InterBank Coordinator started successfully!");
            System.out.println("Registry port: " + REGISTRY_PORT);
            System.out.println("Coordinator port: " + COORDINATOR_PORT);
            System.out.println("Service name: " + SERVICE_NAME);

        } catch (Exception e) {
            System.err.println("Unable to start InterBank Coordinator.");
            e.printStackTrace();
            System.exit(1);
        }
    }
}
