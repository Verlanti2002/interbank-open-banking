
package interbank.interfaces;

import interbank.model.BankAuthenticationResult;
import interbank.model.Transaction;
import interbank.model.TransactionResult;

import java.math.BigDecimal;
import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.List;
import java.util.UUID;

// Defines the remote operations exposed by a banking institution
public interface BankRemote extends Remote {

    boolean ping() throws RemoteException;

    // Returns the identifier of the banking institution
    String getBankId() throws RemoteException;

    // Returns the name of the banking institution
    String getBankName() throws RemoteException;

    // Retrieves the number of bank accounts stored in the database
    int getBankAccountCount() throws RemoteException;

    // Authenticates a customer and issues an access token
    BankAuthenticationResult authenticateCustomer(String clientCode, String password) throws RemoteException;

    // Retrieves the balance of a bank account
    BigDecimal getBalance(String accessToken, UUID accountId) throws RemoteException;

    // Deposits money into a bank account
    TransactionResult deposit(String accessToken, UUID accountId, BigDecimal amount, String description) throws RemoteException;

    // Withdraws money from a bank account
    TransactionResult withdraw(String accessToken, UUID accountId, BigDecimal amount, String description) throws RemoteException;

    // Retrieves the transaction history of a bank account
    List<Transaction> getTransactionHistory(String accessToken, UUID accountId) throws RemoteException;

    // Executes an intra-bank transfer
    TransactionResult transfer(String accessToken, UUID sourceAccountId, String destinationIban, BigDecimal amount, String description) throws RemoteException;

    Transaction getInterbankTransferStatus(String coordinatorKey, UUID referenceId, String transactionType) throws RemoteException;

    // Debits an account for an interbank transfer
    TransactionResult debitInterbankTransfer(String accessToken, UUID sourceAccountId, String destinationIban, BigDecimal amount, UUID referenceId, String description) throws RemoteException;

    // Receives an incoming interbank transfer
    TransactionResult receiveInterbankTransfer(String coordinatorKey, String destinationIban, String sourceIban, BigDecimal amount, UUID referenceId, String description) throws RemoteException;

    // Reverses a previously executed interbank debit
    TransactionResult reverseInterbankTransfer(String coordinatorKey, UUID referenceId, String description) throws RemoteException;

}
