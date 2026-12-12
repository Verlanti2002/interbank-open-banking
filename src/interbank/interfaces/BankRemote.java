package interbank.interfaces;

import interbank.model.BankAuthenticationResult;
import interbank.model.Transaction;
import interbank.model.TransactionResult;

import java.math.BigDecimal;
import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.List;
import java.util.UUID;

/**
 * Remote RMI interface exposed by each banking institution (e.g., UniCredit, ISP, BPM).
 * <p>
 * Defines customer authentication, single-account operations authorized via access tokens,
 * and privileged interbank Saga operations authorized via the coordinator's shared secret key.
 */
public interface BankRemote extends Remote {

    /**
     * Checks whether the bank server is online and reachable.
     *
     * @return {@code true} if the server is active
     * @throws RemoteException if a communication error occurs
     */
    boolean ping() throws RemoteException;

    /**
     * Returns the unique code identifying this bank (e.g., {@code "UNICREDIT"}).
     *
     * @return the bank identifier
     * @throws RemoteException if a communication error occurs
     */
    String getBankId() throws RemoteException;

    /**
     * Returns the human-readable display name of this bank (e.g., {@code "UniCredit"}).
     *
     * @return the bank name
     * @throws RemoteException if a communication error occurs
     */
    String getBankName() throws RemoteException;

    /**
     * Returns the total number of bank accounts stored in this bank's database.
     *
     * @return the total number of accounts
     * @throws RemoteException if a database or communication error occurs
     */
    int getBankAccountCount() throws RemoteException;

    /**
     * Verifies a bank customer's credentials and generates a temporary access token
     * along with the list of their active bank accounts.
     *
     * @param clientCode the customer's bank login code
     * @param password   the customer's bank password
     * @return a {@link BankAuthenticationResult} containing the access token and accounts
     * @throws RemoteException if credentials are invalid or no active accounts exist
     */
    BankAuthenticationResult authenticateCustomer(String clientCode, String password) throws RemoteException;

    /**
     * Retrieves the current balance of a customer's account.
     *
     * @param accessToken the valid bank access token
     * @param accountId   the target bank account ID
     * @return the current account balance
     * @throws RemoteException if the token is invalid or access is denied
     */
    BigDecimal getBalance(String accessToken, UUID accountId) throws RemoteException;

    /**
     * Deposits money into a customer's account.
     *
     * @param accessToken the valid bank access token
     * @param accountId   the target bank account ID
     * @param amount      the positive amount to deposit
     * @param description optional operation note
     * @return a {@link TransactionResult} with the new balance and transaction receipt
     * @throws RemoteException if validation fails or a database error occurs
     */
    TransactionResult deposit(String accessToken, UUID accountId, BigDecimal amount, String description) throws RemoteException;

    /**
     * Withdraws money from a customer's account.
     *
     * @param accessToken the valid bank access token
     * @param accountId   the target bank account ID
     * @param amount      the positive amount to withdraw
     * @param description optional operation note
     * @return a {@link TransactionResult} with the new balance and transaction receipt
     * @throws RemoteException if funds are insufficient or validation fails
     */
    TransactionResult withdraw(String accessToken, UUID accountId, BigDecimal amount, String description) throws RemoteException;

    /**
     * Retrieves all transactions recorded on a customer's account, newest first.
     *
     * @param accessToken the valid bank access token
     * @param accountId   the target bank account ID
     * @return a list of {@link Transaction} objects
     * @throws RemoteException if authentication or database access fails
     */
    List<Transaction> getTransactionHistory(String accessToken, UUID accountId) throws RemoteException;

    /**
     * Executes an atomic transfer between two accounts belonging to this same bank.
     *
     * @param accessToken     the sender's valid bank access token
     * @param sourceAccountId the sender's account ID
     * @param destinationIban the recipient's IBAN within this bank
     * @param amount          the positive amount to transfer
     * @param description     optional payment reference
     * @return a {@link TransactionResult} describing the outcome
     * @throws RemoteException if validation fails or either account is invalid
     */
    TransactionResult transfer(String accessToken, UUID sourceAccountId, String destinationIban, BigDecimal amount, String description) throws RemoteException;

    /**
     * Looks up a specific interbank transaction step ({@code TRANSFER_OUT}, {@code TRANSFER_IN},
     * or {@code TRANSFER_REVERSAL}) by its Saga {@code referenceId}.
     * Used by the coordinator during crash recovery.
     *
     * @param coordinatorKey  the shared secret key authenticating the coordinator
     * @param referenceId     the unique interbank transfer reference ID
     * @param transactionType the transaction type to inspect
     * @return the matching {@link Transaction}, or {@code null} if not found
     * @throws RemoteException if unauthorized or parameters are invalid
     */
    Transaction getInterbankTransferStatus(String coordinatorKey, UUID referenceId, String transactionType) throws RemoteException;

    /**
     * Debits the sender's account as the first step of an interbank transfer.
     * This operation is idempotent with respect to {@code referenceId}.
     *
     * @param accessToken     the sender's valid bank access token
     * @param sourceAccountId the sender's account ID
     * @param destinationIban the recipient's external IBAN
     * @param amount          the positive amount to debit
     * @param referenceId     the unique interbank transfer reference ID
     * @param description     optional payment reference
     * @return a {@link TransactionResult} confirming the debit or reporting insufficient funds
     * @throws RemoteException if validation fails or a reference conflict occurs
     */
    TransactionResult debitInterbankTransfer(String accessToken, UUID sourceAccountId, String destinationIban, BigDecimal amount, UUID referenceId, String description) throws RemoteException;

    /**
     * Credits a local account for an incoming interbank transfer from another bank.
     * This operation is idempotent with respect to {@code referenceId}.
     *
     * @param coordinatorKey  the shared secret key authenticating the coordinator
     * @param destinationIban the recipient's local IBAN
     * @param sourceIban      the sender's external IBAN
     * @param amount          the positive amount to credit
     * @param referenceId     the unique interbank transfer reference ID
     * @param description     optional payment reference
     * @return a {@link TransactionResult} indicating whether the credit succeeded
     * @throws RemoteException if unauthorized or a database error occurs
     */
    TransactionResult receiveInterbankTransfer(String coordinatorKey, String destinationIban, String sourceIban, BigDecimal amount, UUID referenceId, String description) throws RemoteException;

    /**
     * Refunds a previously debited interbank transfer when the destination bank
     * fails or rejects the incoming payment.
     * This operation is idempotent with respect to {@code referenceId}.
     *
     * @param coordinatorKey the shared secret key authenticating the coordinator
     * @param referenceId    the unique interbank transfer reference ID to reverse
     * @param description    optional explanation for the reversal
     * @return a {@link TransactionResult} confirming the refund
     * @throws RemoteException if the original debit does not exist or a database error occurs
     */
    TransactionResult reverseInterbankTransfer(String coordinatorKey, UUID referenceId, String description) throws RemoteException;

}