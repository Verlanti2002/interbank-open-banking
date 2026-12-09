
package interbank.interfaces;

import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.List;
import java.util.UUID;

// Defines the remote operations exposed by the InterBank coordinator
public interface CoordinatorRemote extends Remote {

    String ping() throws RemoteException;

    void registerUser(String username, String password) throws RemoteException;

    UUID loginUser(String username, String password) throws RemoteException;

    List<String> getAvailableBanks() throws RemoteException;

    int getBankAccountCount(String bankId) throws RemoteException;
}
