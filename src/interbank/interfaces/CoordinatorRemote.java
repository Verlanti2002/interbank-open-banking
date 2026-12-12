package interbank.interfaces;

import interbank.model.BankInfo;
import interbank.model.BankIntegrationResult;
import interbank.model.LinkedAccountInfo;
import interbank.model.Transaction;
import interbank.model.TransactionResult;

import java.math.BigDecimal;
import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.List;
import java.util.UUID;

/**
 * Remote RMI interface exposed by the central InterBank Coordinator.
 * <p>
 * Serves as the single entry point for the InterBank client application, handling
 * user accounts, external bank linking, balance/transaction queries, and
 * cross-bank transfer orchestration.
 */
public interface CoordinatorRemote extends Remote {

    /**
     * Checks whether the external bank server associated with a user's linked
     * account is currently reachable.
     *
     * @param userId          the InterBank user ID
     * @param linkedAccountId the linked account ID
     * @return {@code true} if the bank server is online
     * @throws RemoteException if the account is not found or the bank server is offline
     */
    boolean isBankOnline(UUID userId, UUID linkedAccountId) throws RemoteException;

    /**
     * Creates a new user account on the InterBank platform.
     *
     * @param username    the user's username
     * @param password the chosen plain-text password
     * @throws RemoteException if the email is invalid/already registered or the password is too short
     */
    void registerUser(String username, String password) throws RemoteException;

    /**
     * Authenticates an InterBank user and returns their unique user ID.
     *
     * @param username    the user's registered username
     * @param password the user's password
     * @return the authenticated user's {@link UUID}
     * @throws RemoteException if credentials are invalid
     */
    UUID loginUser(String username, String password) throws RemoteException;

    /**
     * Lists all enabled banking institutions that the user has not yet connected.
     *
     * @param userId the InterBank user ID
     * @return a list of available {@link BankInfo} objects
     * @throws RemoteException if the user ID is invalid or a database error occurs
     */
    List<BankInfo> getAvailableBanks(UUID userId) throws RemoteException;

    /**
     * Links an external bank to the user's InterBank profile by authenticating with
     * the target bank, encrypting the issued access token, and importing their accounts.
     *
     * @param userId       the InterBank user ID
     * @param bankId       the identifier of the bank to connect
     * @param clientCode   the user's customer code at that bank
     * @param bankPassword the user's password at that bank
     * @return a {@link BankIntegrationResult} containing the linked bank accounts
     * @throws RemoteException if authentication fails or the bank is already connected
     */
    BankIntegrationResult integrateBank(UUID userId, String bankId, String clientCode, String bankPassword) throws RemoteException;

    /**
     * Retrieves all external bank accounts currently linked to the user.
     *
     * @param userId the InterBank user ID
     * @return a list of {@link LinkedAccountInfo} objects
     * @throws RemoteException if the user ID is invalid or a database error occurs
     */
    List<LinkedAccountInfo> getLinkedAccounts(UUID userId) throws RemoteException;

    /**
     * Retrieves the live balance of a linked bank account from its bank server.
     *
     * @param userId          the InterBank user ID
     * @param linkedAccountId the linked account ID
     * @return the current account balance
     * @throws RemoteException if the connection has expired or the bank server is unreachable
     */
    BigDecimal getBalance(UUID userId, UUID linkedAccountId) throws RemoteException;

    /**
     * Deposits money into a linked bank account.
     *
     * @param userId          the InterBank user ID
     * @param linkedAccountId the linked account ID
     * @param amount          the positive amount to deposit
     * @param description     optional operation description
     * @return a {@link TransactionResult} with the updated balance and transaction details
     * @throws RemoteException if the operation fails or the bank is unreachable
     */
    TransactionResult deposit(UUID userId, UUID linkedAccountId, BigDecimal amount, String description) throws RemoteException;

    /**
     * Withdraws money from a linked bank account.
     *
     * @param userId          the InterBank user ID
     * @param linkedAccountId the linked account ID
     * @param amount          the positive amount to withdraw
     * @param description     optional operation description
     * @return a {@link TransactionResult} with the updated balance and transaction details
     * @throws RemoteException if funds are insufficient or the bank is unreachable
     */
    TransactionResult withdraw(UUID userId, UUID linkedAccountId, BigDecimal amount, String description) throws RemoteException;

    /**
     * Retrieves the transaction history of a linked bank account.
     *
     * @param userId          the InterBank user ID
     * @param linkedAccountId the linked account ID
     * @return a list of {@link Transaction} records
     * @throws RemoteException if the connection is invalid or the bank is unreachable
     */
    List<Transaction> getTransactionHistory(UUID userId, UUID linkedAccountId) throws RemoteException;

    /**
     * Executes a money transfer from a linked account to a destination IBAN.
     * <p>
     * Intra-bank transfers are delegated directly to the single bank, while
     * interbank transfers are coordinated using an orchestrated Saga pattern with
     * persistent state tracking and automatic failure recovery.
     *
     * @param userId          the InterBank user ID
     * @param linkedAccountId the sender's linked account ID
     * @param destinationIban the recipient's IBAN
     * @param amount          the positive amount to transfer
     * @param description     optional payment reference
     * @return a {@link TransactionResult} describing the outcome
     * @throws RemoteException if validation fails or the transfer cannot be started
     */
    TransactionResult transfer(UUID userId, UUID linkedAccountId, String destinationIban, BigDecimal amount, String description) throws RemoteException;
}