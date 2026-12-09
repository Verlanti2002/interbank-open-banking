
package interbank.interfaces;

import java.rmi.Remote;
import java.rmi.RemoteException;

// Defines the remote operations exposed by a banking institution
public interface BankRemote extends Remote {

    // Checks whether the bank server is reachable
    String ping() throws RemoteException;

    // Returns the identifier of the banking institution
    String getBankId() throws RemoteException;

    // Returns the name of the banking institution
    String getBankName() throws RemoteException;

    // Temporary diagnostic operation
    int getBankAccountCount() throws RemoteException;
}
