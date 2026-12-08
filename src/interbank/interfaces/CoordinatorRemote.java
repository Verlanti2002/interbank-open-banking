
package interbank.interfaces;

import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.List;

// Defines the remote operations exposed by the InterBank coordinator
public interface CoordinatorRemote extends Remote {

    // Checks whether the coordinator is reachable
    String ping() throws RemoteException;

    // Returns the list of available banking institutions
    List<String> getAvailableBanks() throws RemoteException;
}
