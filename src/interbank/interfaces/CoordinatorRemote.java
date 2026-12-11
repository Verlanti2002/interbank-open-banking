
package interbank.interfaces;

import interbank.model.BankIntegrationResult;
import interbank.model.LinkedAccountInfo;
import interbank.model.Transaction;
import interbank.model.TransactionResult;
import interbank.model.BankInfo;

import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.List;
import java.util.UUID;
import java.math.BigDecimal;

// Defines the remote operations exposed by the InterBank coordinator
public interface CoordinatorRemote extends Remote {

    boolean isBankOnline(UUID userId, UUID linkedAccountId) throws RemoteException;

    // Registers a new InterBank user
    void registerUser(String email, String password) throws RemoteException;

    // Authenticates an InterBank user
    UUID loginUser(String email, String password) throws RemoteException;

    // Retrieves the available banking institutions
    List<BankInfo> getAvailableBanks(UUID userId) throws RemoteException;

    // Connects an InterBank user to a banking institution
    BankIntegrationResult integrateBank(UUID userId, String bankId, String clientCode, String bankPassword) throws RemoteException;

    // Retrieves the bank accounts linked to an InterBank user
    List<LinkedAccountInfo> getLinkedAccounts(UUID userId) throws RemoteException;

    // Retrieves the balance of a linked bank account
    BigDecimal getBalance(UUID userId, UUID linkedAccountId) throws RemoteException;

    // Deposits money into a linked bank account
    TransactionResult deposit(UUID userId, UUID linkedAccountId, BigDecimal amount, String description) throws RemoteException;

    // Withdraws money from a linked bank account
    TransactionResult withdraw(UUID userId, UUID linkedAccountId, BigDecimal amount, String description) throws RemoteException;

    // Retrieves the transaction history of a linked bank account
    List<Transaction> getTransactionHistory(UUID userId, UUID linkedAccountId) throws RemoteException;

    // Interbank transfers are coordinated using an orchestrated Saga pattern with persistent recovery
    TransactionResult transfer(UUID userId, UUID linkedAccountId, String destinationIban, BigDecimal amount, String description) throws RemoteException;
}
