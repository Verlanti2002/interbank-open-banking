
package interbank.client;

import interbank.interfaces.CoordinatorRemote;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.util.List;

// Tests the remote communication with the InterBank coordinator
public class CoordinatorTestClient {

    public static void main(String[] args) {

        try {
            // Connects to the RMI registry
            Registry registry = LocateRegistry.getRegistry("127.0.0.1", 1099);

            // Retrieves the coordinator remote service
            CoordinatorRemote coordinator = (CoordinatorRemote) registry.lookup("InterBankService");

            // Tests the remote connection
            System.out.println(coordinator.ping());

            // Retrieves the available banking institutions
            List<String> banks = coordinator.getAvailableBanks();

            System.out.println("Available banks:");

            for (String bank : banks) {
                System.out.println("- " + bank);
            }

        } catch (Exception e) {
            System.err.println("Coordinator connection failed.");
            e.printStackTrace();
        }
    }
}
