package interbank.bank;

import interbank.config.DatabaseConfig;
import interbank.interfaces.BankRemote;
import interbank.model.BankAccountInfo;
import interbank.model.BankAuthenticationResult;
import interbank.model.Transaction;
import interbank.model.TransactionResult;
import interbank.security.PasswordHasher;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.rmi.RemoteException;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

/**
 * Implements the remote banking operations exposed by a single banking institution
 * (such as UniCredit, Intesa Sanpaolo, or Banco BPM).
 * <p>
 * Handles customer authentication, account queries, intra-bank transfers, and
 * idempotent interbank operations coordinated by InterBank.
 */
public class BankRemoteImpl implements BankRemote {

    private static final long TOKEN_VALIDITY_HOURS = 24;
    private static final SecureRandom secureRandom = new SecureRandom();

    private final String bankId;
    private final String bankName;

    /**
     * Creates a new remote bank service instance.
     *
     * @param bankId   the unique identifier of the bank (e.g., "UNICREDIT")
     * @param bankName the human-readable display name of the bank
     */
    public BankRemoteImpl(String bankId, String bankName) {
        this.bankId = bankId;
        this.bankName = bankName;
    }

    /**
     * Validates a customer access token by hashing it with SHA-256 and checking
     * that it exists, has not expired, and has not been revoked.
     *
     * @param connection  an active database connection
     * @param accessToken the plain-text access token provided by the coordinator
     * @return the {@link UUID} of the customer owning the token
     * @throws SQLException    if a database query fails
     * @throws RemoteException if the token is missing, invalid, or expired
     */
    private UUID validateAccessToken(Connection connection, String accessToken) throws SQLException, RemoteException {

        if (accessToken == null || accessToken.isBlank()) {
            throw new RemoteException("Invalid access token.");
        }

        String sql = """
                SELECT customer_id
                FROM bank_access_tokens
                WHERE token_hash = ?
                  AND expires_at > CURRENT_TIMESTAMP
                  AND revoked_at IS NULL
                """;

        try {
            // Hash the incoming token because only SHA-256 hashes are stored in the database
            byte[] tokenHashBytes = MessageDigest
                    .getInstance("SHA-256")
                    .digest(accessToken.getBytes(StandardCharsets.UTF_8));

            String tokenHash = HexFormat.of().formatHex(tokenHashBytes);

            try (PreparedStatement statement = connection.prepareStatement(sql)) {

                statement.setString(1, tokenHash);

                try (ResultSet resultSet = statement.executeQuery()) {

                    if (!resultSet.next()) {
                        throw new RemoteException("Invalid or expired access token.");
                    }

                    return resultSet.getObject("customer_id", UUID.class);
                }
            }

        } catch (GeneralSecurityException e) {
            throw new RemoteException("Unable to validate access token.", e);
        }
    }

    /**
     * Checks that a monetary amount is positive, has at most two decimal places,
     * and fits within the database {@code NUMERIC(19,2)} precision.
     *
     * @param amount the monetary amount to validate
     * @throws RemoteException if the amount is null or invalid
     */
    private void validateAmount(BigDecimal amount) throws RemoteException {

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new RemoteException("Amount must be greater than zero.");
        }

        if (amount.stripTrailingZeros().scale() > 2) {
            throw new RemoteException("Amount cannot have more than two decimal places.");
        }

        if (amount.precision() - amount.scale() > 17) {
            throw new RemoteException("Amount exceeds the maximum supported value.");
        }
    }

    /**
     * Validates both the target account ID and the transaction amount.
     *
     * @param accountId the bank account identifier
     * @param amount    the monetary amount
     * @throws RemoteException if either input is invalid
     */
    private void validateTransactionInput(UUID accountId, BigDecimal amount) throws RemoteException {

        if (accountId == null) {
            throw new RemoteException("Invalid account ID.");
        }

        validateAmount(amount);
    }

    /**
     * Verifies that a privileged interbank call actually comes from the central
     * InterBank coordinator by comparing the shared secret key in constant time.
     *
     * @param coordinatorKey the shared key sent by the coordinator
     * @throws RemoteException if the key is missing or does not match
     */
    private void validateCoordinatorKey(String coordinatorKey) throws RemoteException {

        String expectedKey = System.getenv("INTERBANK_COORDINATOR_KEY");

        if (expectedKey == null || expectedKey.isBlank()) {
            throw new RemoteException("Coordinator key is not configured on this bank server.");
        }

        // Constant-time comparison prevents timing side-channel attacks
        if (coordinatorKey == null
                || !MessageDigest.isEqual(
                expectedKey.getBytes(StandardCharsets.UTF_8),
                coordinatorKey.getBytes(StandardCharsets.UTF_8))) {

            throw new RemoteException("Unauthorized coordinator request.");
        }
    }

    /**
     * Looks up an existing transaction by its interbank {@code referenceId} and {@code type}.
     * Used to guarantee idempotency when retries occur.
     *
     * @param connection  an active database connection
     * @param referenceId the unique interbank transfer reference
     * @param type        the transaction type (e.g., {@code TRANSFER_OUT}, {@code TRANSFER_IN})
     * @return the matching {@link Transaction}, or {@code null} if not found
     * @throws SQLException if a database error occurs
     */
    private Transaction findTransactionByReference(Connection connection, UUID referenceId, String type) throws SQLException {

        String sql = """
                SELECT transaction_id, account_id, type, amount, currency,
                       status, counterparty_iban, reference_id,
                       description, created_at
                FROM transactions
                WHERE reference_id = ?
                  AND type = ?
                """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setObject(1, referenceId);
            statement.setString(2, type);

            try (ResultSet resultSet = statement.executeQuery()) {

                if (!resultSet.next()) {
                    return null;
                }

                return new Transaction(
                        resultSet.getObject("transaction_id", UUID.class),
                        resultSet.getObject("account_id", UUID.class),
                        resultSet.getString("type"),
                        resultSet.getBigDecimal("amount"),
                        resultSet.getString("currency"),
                        resultSet.getString("status"),
                        resultSet.getString("counterparty_iban"),
                        resultSet.getObject("reference_id", UUID.class),
                        resultSet.getString("description"),
                        resultSet.getTimestamp("created_at")
                );
            }
        }
    }

    /**
     * Simple health-check endpoint used by the coordinator to verify that this bank server is reachable.
     *
     * @return always {@code true} when the server is online
     */
    @Override
    public boolean ping() throws RemoteException {
        return true;
    }

    /**
     * Returns the unique identifier of this banking institution.
     *
     * @return the bank ID
     */
    @Override
    public String getBankId() throws RemoteException {
        return bankId;
    }

    /**
     * Returns the display name of this banking institution.
     *
     * @return the bank name
     */
    @Override
    public String getBankName() throws RemoteException {
        return bankName;
    }

    /**
     * Counts the total number of bank accounts stored in this bank's database.
     *
     * @return the total account count
     * @throws RemoteException if the database query fails
     */
    @Override
    public int getBankAccountCount() throws RemoteException {

        String sql = "SELECT COUNT(*) FROM bank_accounts";

        try (Connection connection = DatabaseConfig.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {

            resultSet.next();

            return resultSet.getInt(1);

        } catch (SQLException | IllegalStateException e) {
            throw new RemoteException("Unable to retrieve bank account count.", e);
        }
    }

    /**
     * Authenticates a bank customer with their client code and password, generates
     * a temporary 24-hour access token, stores its SHA-256 hash, and returns the
     * plain token along with the customer's active bank accounts.
     *
     * @param clientCode the customer's 8-character bank login code
     * @param password   the customer's bank password
     * @return a {@link BankAuthenticationResult} containing the access token and accounts
     * @throws RemoteException if credentials are invalid or no active accounts exist
     */
    @Override
    public BankAuthenticationResult authenticateCustomer(String clientCode, String password) throws RemoteException {

        if (clientCode == null || clientCode.isBlank() || password == null || password.isEmpty()) {
            throw new RemoteException("Invalid client code or password.");
        }

        String credentialsSql = """
                SELECT customer_id, password_hash, password_salt, iterations
                FROM credentials
                WHERE client_code = ?
                """;

        String accountsSql = """
                SELECT a.account_id,
                CONCAT(c.first_name, ' ', c.last_name) AS owner, a.iban, a.currency, a.opened_at
                FROM bank_accounts a
                JOIN customers c ON a.customer_id = c.customer_id
                WHERE a.customer_id = ?
                AND a.active = TRUE;
                """;

        String tokenSql = """
                INSERT INTO bank_access_tokens (
                    customer_id,
                    token_hash,
                    expires_at
                )
                VALUES (?, ?, ?)
                """;

        try (Connection connection = DatabaseConfig.getConnection()) {

            // Start a manual transaction so token creation is atomic
            connection.setAutoCommit(false);

            try {

                UUID customerId;
                String passwordHash;
                String passwordSalt;
                int iterations;

                // Step 1: Look up stored PBKDF2 password parameters for the client code
                try (PreparedStatement statement = connection.prepareStatement(credentialsSql)) {

                    statement.setString(1, clientCode.trim());

                    try (ResultSet resultSet = statement.executeQuery()) {

                        if (!resultSet.next()) {
                            throw new RemoteException("Invalid client code or password.");
                        }

                        customerId = resultSet.getObject("customer_id", UUID.class);
                        passwordHash = resultSet.getString("password_hash");
                        passwordSalt = resultSet.getString("password_salt");
                        iterations = resultSet.getInt("iterations");
                    }
                }

                // Step 2: Verify the password against the stored salt and hash
                boolean validPassword = PasswordHasher.verifyPassword(password, passwordSalt, passwordHash, iterations);

                if (!validPassword) {
                    throw new RemoteException("Invalid client code or password.");
                }

                // Step 3: Load all active bank accounts belonging to this customer
                List<BankAccountInfo> accounts = new ArrayList<>();

                try (PreparedStatement statement = connection.prepareStatement(accountsSql)) {

                    statement.setObject(1, customerId);

                    try (ResultSet resultSet = statement.executeQuery()) {

                        while (resultSet.next()) {

                            BankAccountInfo account = new BankAccountInfo(
                                    resultSet.getObject("account_id", UUID.class),
                                    resultSet.getString("owner"),
                                    resultSet.getString("iban"),
                                    resultSet.getString("currency"),
                                    resultSet.getTimestamp("opened_at")
                            );

                            accounts.add(account);
                        }
                    }
                }

                if (accounts.isEmpty()) {
                    throw new RemoteException("No active bank accounts found.");
                }

                // Step 4: Generate a random 256-bit token and hash it before saving
                byte[] tokenBytes = new byte[32];
                secureRandom.nextBytes(tokenBytes);

                String accessToken = Base64.getUrlEncoder()
                        .withoutPadding()
                        .encodeToString(tokenBytes);

                byte[] tokenHashBytes = MessageDigest
                        .getInstance("SHA-256")
                        .digest(accessToken.getBytes(StandardCharsets.UTF_8));

                String tokenHash = HexFormat.of().formatHex(tokenHashBytes);

                long expirationTime = System.currentTimeMillis() + TOKEN_VALIDITY_HOURS * 60 * 60 * 1000;
                Timestamp expiresAt = new Timestamp(expirationTime);

                // Save only the token hash in the database for security
                try (PreparedStatement statement = connection.prepareStatement(tokenSql)) {

                    statement.setObject(1, customerId);
                    statement.setString(2, tokenHash);
                    statement.setTimestamp(3, expiresAt);

                    statement.executeUpdate();
                }

                connection.commit();

                return new BankAuthenticationResult(
                        accessToken,
                        expiresAt,
                        accounts
                );

            } catch (SQLException | GeneralSecurityException | RemoteException e) {

                connection.rollback();

                if (e instanceof RemoteException) {
                    throw (RemoteException) e;
                }

                throw new RemoteException("Unable to authenticate customer.", e);
            }

        } catch (SQLException | IllegalStateException e) {
            throw new RemoteException("Unable to access bank database.", e);
        }
    }

    /**
     * Retrieves the current balance of a customer's bank account.
     *
     * @param accessToken the customer's valid access token
     * @param accountId   the target bank account ID
     * @return the current account balance
     * @throws RemoteException if the token is invalid or the account does not belong to the customer
     */
    @Override
    public BigDecimal getBalance(String accessToken, UUID accountId) throws RemoteException {

        if (accountId == null) {
            throw new RemoteException("Invalid account ID.");
        }

        String sql = """
                SELECT balance
                FROM bank_accounts
                WHERE account_id = ?
                  AND customer_id = ?
                  AND active = TRUE
                """;

        try (Connection connection = DatabaseConfig.getConnection()) {

            UUID customerId = validateAccessToken(connection, accessToken);

            try (PreparedStatement statement = connection.prepareStatement(sql)) {

                statement.setObject(1, accountId);
                statement.setObject(2, customerId);

                try (ResultSet resultSet = statement.executeQuery()) {

                    if (!resultSet.next()) {
                        throw new RemoteException("Account not found or access denied.");
                    }

                    return resultSet.getBigDecimal("balance");
                }
            }

        } catch (SQLException | IllegalStateException e) {
            throw new RemoteException("Unable to retrieve account balance.", e);
        }
    }

    /**
     * Deposits money into a customer's bank account and records a {@code DEPOSIT} transaction.
     * Uses row-level locking ({@code FOR UPDATE}) to prevent concurrent balance conflicts.
     *
     * @param accessToken the customer's valid access token
     * @param accountId   the account to credit
     * @param amount      the positive amount to deposit
     * @param description optional operation description
     * @return a {@link TransactionResult} with the updated balance and transaction receipt
     * @throws RemoteException if validation fails or a database error occurs
     */
    @Override
    public TransactionResult deposit(String accessToken, UUID accountId, BigDecimal amount, String description) throws RemoteException {

        validateTransactionInput(accountId, amount);

        // Lock the account row until commit to prevent concurrent updates
        String accountSql = """
                SELECT balance, currency
                FROM bank_accounts
                WHERE account_id = ?
                  AND customer_id = ?
                  AND active = TRUE
                FOR UPDATE
                """;

        String updateSql = """
                UPDATE bank_accounts
                SET balance = balance + ?
                WHERE account_id = ?
                """;

        String transactionSql = """
                INSERT INTO transactions (
                    account_id,
                    type,
                    amount,
                    currency,
                    status,
                    description
                )
                VALUES (?, 'DEPOSIT', ?, ?, 'COMPLETED', ?)
                RETURNING transaction_id, created_at
                """;

        try (Connection connection = DatabaseConfig.getConnection()) {

            connection.setAutoCommit(false);

            try {

                UUID customerId = validateAccessToken(connection, accessToken);

                BigDecimal currentBalance;
                String currency;

                try (PreparedStatement statement = connection.prepareStatement(accountSql)) {

                    statement.setObject(1, accountId);
                    statement.setObject(2, customerId);

                    try (ResultSet resultSet = statement.executeQuery()) {

                        if (!resultSet.next()) {
                            throw new RemoteException("Account not found or access denied.");
                        }

                        currentBalance = resultSet.getBigDecimal("balance");
                        currency = resultSet.getString("currency");
                    }
                }

                BigDecimal newBalance = currentBalance.add(amount);

                try (PreparedStatement statement = connection.prepareStatement(updateSql)) {

                    statement.setBigDecimal(1, amount);
                    statement.setObject(2, accountId);
                    statement.executeUpdate();
                }

                UUID transactionId;
                Timestamp createdAt;

                try (PreparedStatement statement = connection.prepareStatement(transactionSql)) {

                    statement.setObject(1, accountId);
                    statement.setBigDecimal(2, amount);
                    statement.setString(3, currency);
                    statement.setString(4, description);

                    try (ResultSet resultSet = statement.executeQuery()) {

                        resultSet.next();

                        transactionId = resultSet.getObject("transaction_id", UUID.class);
                        createdAt = resultSet.getTimestamp("created_at");
                    }
                }

                connection.commit();

                Transaction transaction = new Transaction(
                        transactionId,
                        accountId,
                        "DEPOSIT",
                        amount,
                        currency,
                        "COMPLETED",
                        null,
                        null,
                        description,
                        createdAt
                );

                return new TransactionResult(
                        true,
                        "Deposit completed successfully.",
                        newBalance,
                        transaction
                );

            } catch (SQLException | RemoteException e) {

                connection.rollback();

                if (e instanceof RemoteException) {
                    throw (RemoteException) e;
                }

                throw new RemoteException("Unable to complete deposit.", e);
            }

        } catch (SQLException | IllegalStateException e) {
            throw new RemoteException("Unable to access bank database.", e);
        }
    }

    /**
     * Withdraws money from a customer's bank account after verifying sufficient funds.
     *
     * @param accessToken the customer's valid access token
     * @param accountId   the account to debit
     * @param amount      the positive amount to withdraw
     * @param description optional operation description
     * @return a {@link TransactionResult} with the updated balance and transaction receipt
     * @throws RemoteException if funds are insufficient or validation fails
     */
    @Override
    public TransactionResult withdraw(String accessToken, UUID accountId, BigDecimal amount, String description) throws RemoteException {

        validateTransactionInput(accountId, amount);

        String accountSql = """
                SELECT balance, currency
                FROM bank_accounts
                WHERE account_id = ?
                  AND customer_id = ?
                  AND active = TRUE
                FOR UPDATE
                """;

        String updateSql = """
                UPDATE bank_accounts
                SET balance = balance - ?
                WHERE account_id = ?
                """;

        String transactionSql = """
                INSERT INTO transactions (
                    account_id,
                    type,
                    amount,
                    currency,
                    status,
                    description
                )
                VALUES (?, 'WITHDRAWAL', ?, ?, 'COMPLETED', ?)
                RETURNING transaction_id, created_at
                """;

        try (Connection connection = DatabaseConfig.getConnection()) {

            connection.setAutoCommit(false);

            try {

                UUID customerId = validateAccessToken(connection, accessToken);

                BigDecimal currentBalance;
                String currency;

                try (PreparedStatement statement = connection.prepareStatement(accountSql)) {

                    statement.setObject(1, accountId);
                    statement.setObject(2, customerId);

                    try (ResultSet resultSet = statement.executeQuery()) {

                        if (!resultSet.next()) {
                            throw new RemoteException("Account not found or access denied.");
                        }

                        currentBalance = resultSet.getBigDecimal("balance");
                        currency = resultSet.getString("currency");
                    }
                }

                if (currentBalance.compareTo(amount) < 0) {
                    throw new RemoteException("Insufficient funds.");
                }

                BigDecimal newBalance = currentBalance.subtract(amount);

                try (PreparedStatement statement = connection.prepareStatement(updateSql)) {

                    statement.setBigDecimal(1, amount);
                    statement.setObject(2, accountId);
                    statement.executeUpdate();
                }

                UUID transactionId;
                Timestamp createdAt;

                try (PreparedStatement statement = connection.prepareStatement(transactionSql)) {

                    statement.setObject(1, accountId);
                    statement.setBigDecimal(2, amount);
                    statement.setString(3, currency);
                    statement.setString(4, description);

                    try (ResultSet resultSet = statement.executeQuery()) {

                        resultSet.next();

                        transactionId = resultSet.getObject("transaction_id", UUID.class);
                        createdAt = resultSet.getTimestamp("created_at");
                    }
                }

                connection.commit();

                Transaction transaction = new Transaction(
                        transactionId,
                        accountId,
                        "WITHDRAWAL",
                        amount,
                        currency,
                        "COMPLETED",
                        null,
                        null,
                        description,
                        createdAt
                );

                return new TransactionResult(
                        true,
                        "Withdrawal completed successfully.",
                        newBalance,
                        transaction
                );

            } catch (SQLException | RemoteException e) {

                connection.rollback();

                if (e instanceof RemoteException) {
                    throw (RemoteException) e;
                }

                throw new RemoteException("Unable to complete withdrawal.", e);
            }

        } catch (SQLException | IllegalStateException e) {
            throw new RemoteException("Unable to access bank database.", e);
        }
    }

    /**
     * Retrieves all transactions for a customer's account ordered from newest to oldest.
     *
     * @param accessToken the customer's valid access token
     * @param accountId   the target bank account ID
     * @return a list of {@link Transaction} records
     * @throws RemoteException if authentication or database access fails
     */
    @Override
    public List<Transaction> getTransactionHistory(String accessToken, UUID accountId) throws RemoteException {

        if (accountId == null) {
            throw new RemoteException("Invalid account ID.");
        }

        String sql = """
                SELECT
                    t.transaction_id,
                    t.account_id,
                    t.type,
                    t.amount,
                    t.currency,
                    t.status,
                    t.counterparty_iban,
                    t.reference_id,
                    t.description,
                    t.created_at
                FROM transactions t
                JOIN bank_accounts a
                    ON t.account_id = a.account_id
                WHERE a.account_id = ?
                  AND a.customer_id = ?
                ORDER BY t.created_at DESC
                """;

        List<Transaction> transactions = new ArrayList<>();

        try (Connection connection = DatabaseConfig.getConnection()) {

            UUID customerId = validateAccessToken(connection, accessToken);

            try (PreparedStatement statement = connection.prepareStatement(sql)) {

                statement.setObject(1, accountId);
                statement.setObject(2, customerId);

                try (ResultSet resultSet = statement.executeQuery()) {

                    while (resultSet.next()) {

                        Transaction transaction = new Transaction(
                                resultSet.getObject("transaction_id", UUID.class),
                                resultSet.getObject("account_id", UUID.class),
                                resultSet.getString("type"),
                                resultSet.getBigDecimal("amount"),
                                resultSet.getString("currency"),
                                resultSet.getString("status"),
                                resultSet.getString("counterparty_iban"),
                                resultSet.getObject("reference_id", UUID.class),
                                resultSet.getString("description"),
                                resultSet.getTimestamp("created_at")
                        );

                        transactions.add(transaction);
                    }
                }
            }

        } catch (SQLException | IllegalStateException e) {
            throw new RemoteException("Unable to retrieve transaction history.", e);
        }

        return transactions;
    }

    /**
     * Executes an atomic intra-bank transfer between two accounts belonging to this same bank.
     * Both accounts are locked in deterministic {@code account_id} order to prevent deadlocks.
     *
     * @param accessToken     the sender's valid access token
     * @param sourceAccountId the sender's account ID
     * @param destinationIban the recipient's IBAN within this bank
     * @param amount          the positive amount to transfer
     * @param description     optional payment reference
     * @return a {@link TransactionResult} describing the outcome
     * @throws RemoteException if validation fails or either account is invalid
     */
    @Override
    public TransactionResult transfer(String accessToken, UUID sourceAccountId, String destinationIban, BigDecimal amount, String description) throws RemoteException {

        validateTransactionInput(sourceAccountId, amount);

        if (destinationIban == null || destinationIban.isBlank()) {
            throw new RemoteException("Invalid destination IBAN.");
        }

        destinationIban = destinationIban.trim().toUpperCase();

        // Lock both source and destination rows ordered by account_id to avoid deadlocks
        String accountsSql = """
                SELECT account_id, customer_id, iban, currency, balance
                FROM bank_accounts
                WHERE (account_id = ? OR iban = ?)
                  AND active = TRUE
                ORDER BY account_id
                FOR UPDATE
                """;

        String debitSql = """
                UPDATE bank_accounts
                SET balance = balance - ?
                WHERE account_id = ?
                """;

        String creditSql = """
                UPDATE bank_accounts
                SET balance = balance + ?
                WHERE iban = ?
                  AND active = TRUE
                """;

        String transactionSql = """
                INSERT INTO transactions (
                    account_id,
                    type,
                    amount,
                    currency,
                    status,
                    counterparty_iban,
                    reference_id,
                    description
                )
                VALUES (?, ?, ?, ?, 'COMPLETED', ?, ?, ?)
                RETURNING transaction_id, created_at
                """;

        try (Connection connection = DatabaseConfig.getConnection()) {

            connection.setAutoCommit(false);

            try {

                UUID customerId = validateAccessToken(connection, accessToken);

                UUID destinationAccountId = null;
                String sourceIban = null;
                String sourceCurrency = null;
                BigDecimal sourceBalance = null;
                String destinationCurrency = null;

                // Separate the locked rows into source account and destination account
                try (PreparedStatement statement = connection.prepareStatement(accountsSql)) {

                    statement.setObject(1, sourceAccountId);
                    statement.setString(2, destinationIban);

                    try (ResultSet resultSet = statement.executeQuery()) {

                        while (resultSet.next()) {

                            UUID currentAccountId = resultSet.getObject("account_id", UUID.class);

                            if (currentAccountId.equals(sourceAccountId)) {

                                if (!customerId.equals(resultSet.getObject("customer_id", UUID.class))) {
                                    throw new RemoteException("Source account access denied.");
                                }

                                sourceIban = resultSet.getString("iban");
                                sourceCurrency = resultSet.getString("currency");
                                sourceBalance = resultSet.getBigDecimal("balance");

                            } else {

                                destinationAccountId = currentAccountId;
                                destinationCurrency = resultSet.getString("currency");
                            }
                        }
                    }
                }

                if (sourceBalance == null) {
                    throw new RemoteException("Source account not found or inactive.");
                }

                if (sourceIban.equalsIgnoreCase(destinationIban)) {
                    throw new RemoteException("Source and destination accounts must be different.");
                }

                if (destinationAccountId == null) {
                    throw new RemoteException("Destination account not found in this bank.");
                }

                if (!sourceCurrency.equals(destinationCurrency)) {
                    throw new RemoteException("Account currencies do not match.");
                }

                if (sourceBalance.compareTo(amount) < 0) {
                    connection.rollback();

                    return new TransactionResult(
                            false,
                            "Insufficient funds. Your account balance is not sufficient to complete this transfer.",
                            sourceBalance,
                            null
                    );
                }

                BigDecimal newBalance = sourceBalance.subtract(amount);
                UUID referenceId = UUID.randomUUID();

                // Debit sender
                try (PreparedStatement statement = connection.prepareStatement(debitSql)) {

                    statement.setBigDecimal(1, amount);
                    statement.setObject(2, sourceAccountId);
                    statement.executeUpdate();
                }

                // Credit recipient
                try (PreparedStatement statement = connection.prepareStatement(creditSql)) {

                    statement.setBigDecimal(1, amount);
                    statement.setString(2, destinationIban);

                    int updatedRows = statement.executeUpdate();

                    if (updatedRows != 1) {
                        throw new SQLException("Unable to credit destination account.");
                    }
                }

                // Record TRANSFER_OUT on sender's ledger
                UUID transactionId;
                Timestamp createdAt;

                try (PreparedStatement statement = connection.prepareStatement(transactionSql)) {

                    statement.setObject(1, sourceAccountId);
                    statement.setString(2, "TRANSFER_OUT");
                    statement.setBigDecimal(3, amount);
                    statement.setString(4, sourceCurrency);
                    statement.setString(5, destinationIban);
                    statement.setObject(6, referenceId);
                    statement.setString(7, description);

                    try (ResultSet resultSet = statement.executeQuery()) {

                        resultSet.next();

                        transactionId = resultSet.getObject("transaction_id", UUID.class);
                        createdAt = resultSet.getTimestamp("created_at");
                    }
                }

                // Record TRANSFER_IN on recipient's ledger with the same referenceId
                try (PreparedStatement statement = connection.prepareStatement(transactionSql)) {

                    statement.setObject(1, destinationAccountId);
                    statement.setString(2, "TRANSFER_IN");
                    statement.setBigDecimal(3, amount);
                    statement.setString(4, destinationCurrency);
                    statement.setString(5, sourceIban);
                    statement.setObject(6, referenceId);
                    statement.setString(7, description);

                    statement.executeQuery().close();
                }

                connection.commit();

                Transaction transaction = new Transaction(
                        transactionId,
                        sourceAccountId,
                        "TRANSFER_OUT",
                        amount,
                        sourceCurrency,
                        "COMPLETED",
                        destinationIban,
                        referenceId,
                        description,
                        createdAt
                );

                return new TransactionResult(
                        true,
                        "Transfer completed successfully.",
                        newBalance,
                        transaction
                );

            } catch (SQLException | RemoteException e) {

                connection.rollback();

                if (e instanceof RemoteException) {
                    throw (RemoteException) e;
                }

                throw new RemoteException("Unable to complete transfer.", e);
            }

        } catch (SQLException | IllegalStateException e) {
            throw new RemoteException("Unable to access bank database.", e);
        }
    }

    /**
     * Queries the status of an interbank transfer step ({@code TRANSFER_OUT}, {@code TRANSFER_IN},
     * or {@code TRANSFER_REVERSAL}) by its {@code referenceId}.
     * Used by the coordinator during crash recovery.
     *
     * @param coordinatorKey  the shared secret key authenticating the coordinator
     * @param referenceId     the unique interbank transfer identifier
     * @param transactionType the step type to look up
     * @return the matching {@link Transaction}, or {@code null} if not yet recorded
     * @throws RemoteException if unauthorized or parameters are invalid
     */
    @Override
    public Transaction getInterbankTransferStatus(String coordinatorKey, UUID referenceId, String transactionType) throws RemoteException {

        validateCoordinatorKey(coordinatorKey);

        if (referenceId == null) {
            throw new RemoteException("Invalid transfer reference.");
        }

        if (!"TRANSFER_OUT".equals(transactionType)
                && !"TRANSFER_IN".equals(transactionType)
                && !"TRANSFER_REVERSAL".equals(transactionType)) {

            throw new RemoteException("Invalid transaction type.");
        }

        try (Connection connection = DatabaseConfig.getConnection()) {

            return findTransactionByReference(
                    connection,
                    referenceId,
                    transactionType
            );

        } catch (SQLException e) {

            throw new RemoteException("Unable to retrieve the transfer status.", e);
        }
    }

    /**
     * Debits the sender's account as the first step of an interbank transfer.
     * <p>
     * This operation is <b>idempotent</b>: if a {@code TRANSFER_OUT} with the same
     * {@code referenceId} already exists, it returns the previous result without
     * debiting the account a second time.
     *
     * @param accessToken     the sender's valid access token
     * @param sourceAccountId the sender's account ID
     * @param destinationIban the recipient's external IBAN
     * @param amount          the positive amount to debit
     * @param referenceId     the unique Saga reference ID generated by the coordinator
     * @param description     optional payment reference
     * @return a {@link TransactionResult} confirming the debit or reporting insufficient funds
     * @throws RemoteException if validation fails or a reference conflict occurs
     */
    @Override
    public TransactionResult debitInterbankTransfer(String accessToken, UUID sourceAccountId, String destinationIban, BigDecimal amount, UUID referenceId, String description) throws RemoteException {

        validateTransactionInput(sourceAccountId, amount);

        if (destinationIban == null || destinationIban.isBlank()
                || referenceId == null) {
            throw new RemoteException("Invalid interbank transfer data.");
        }

        destinationIban = destinationIban.trim().toUpperCase();

        String accountSql = """
                SELECT iban, currency, balance
                FROM bank_accounts
                WHERE account_id = ?
                  AND customer_id = ?
                  AND active = TRUE
                FOR UPDATE
                """;

        try (Connection connection = DatabaseConfig.getConnection()) {

            connection.setAutoCommit(false);

            try {

                UUID customerId = validateAccessToken(connection, accessToken);

                String sourceIban;
                String currency;
                BigDecimal currentBalance;

                // Lock the source account before checking idempotency and balance
                try (PreparedStatement statement = connection.prepareStatement(accountSql)) {

                    statement.setObject(1, sourceAccountId);
                    statement.setObject(2, customerId);

                    try (ResultSet resultSet = statement.executeQuery()) {

                        if (!resultSet.next()) {
                            throw new RemoteException("Source account not found or access denied.");
                        }

                        sourceIban = resultSet.getString("iban");
                        currency = resultSet.getString("currency");
                        currentBalance = resultSet.getBigDecimal("balance");
                    }
                }

                // Idempotency check: verify if this referenceId was already debited
                Transaction existing = findTransactionByReference(
                        connection, referenceId, "TRANSFER_OUT"
                );

                if (existing != null) {

                    // Reject if the same referenceId is reused with different parameters
                    if (!"COMPLETED".equals(existing.getStatus())
                            || !existing.getAccountId().equals(sourceAccountId)
                            || existing.getAmount().compareTo(amount) != 0
                            || !existing.getCurrency().equals(currency)
                            || !destinationIban.equalsIgnoreCase(existing.getCounterpartyIban())) {

                        throw new RemoteException("Transfer reference already used for another operation.");
                    }

                    // If the transfer was already reversed, do not allow reprocessing
                    Transaction reversal = findTransactionByReference(
                            connection, referenceId, "TRANSFER_REVERSAL"
                    );

                    if (reversal != null) {

                        if (!reversal.getAccountId().equals(sourceAccountId)
                                || reversal.getAmount().compareTo(amount) != 0
                                || !reversal.getCurrency().equals(currency)) {

                            throw new RemoteException("Invalid existing reversal transaction.");
                        }

                        connection.commit();

                        return new TransactionResult(
                                false,
                                "This transfer was already reversed and cannot be processed again.",
                                currentBalance,
                                reversal
                        );
                    }

                    connection.commit();

                    return new TransactionResult(
                            true,
                            "Transfer was already processed.",
                            currentBalance,
                            existing
                    );
                }

                if (sourceIban.equalsIgnoreCase(destinationIban)) {
                    throw new RemoteException("Source and destination accounts must be different.");
                }

                if (currentBalance.compareTo(amount) < 0) {
                    connection.rollback();

                    return new TransactionResult(
                            false,
                            "Insufficient funds. Your account balance is not sufficient to complete this transfer.",
                            currentBalance,
                            null
                    );
                }

                // Subtract amount from the sender's balance
                String updateSql = """
                        UPDATE bank_accounts
                        SET balance = balance - ?
                        WHERE account_id = ?
                        """;

                try (PreparedStatement statement = connection.prepareStatement(updateSql)) {

                    statement.setBigDecimal(1, amount);
                    statement.setObject(2, sourceAccountId);

                    int updatedRows = statement.executeUpdate();

                    if (updatedRows != 1) {
                        throw new SQLException("Unable to debit source account.");
                    }
                }

                // Insert the TRANSFER_OUT ledger entry
                String transactionSql = """
                        INSERT INTO transactions (
                            account_id, type, amount, currency, status,
                            counterparty_iban, reference_id, description
                        )
                        VALUES (?, 'TRANSFER_OUT', ?, ?, 'COMPLETED', ?, ?, ?)
                        RETURNING transaction_id, created_at
                        """;

                UUID transactionId;
                Timestamp createdAt;

                try (PreparedStatement statement = connection.prepareStatement(transactionSql)) {

                    statement.setObject(1, sourceAccountId);
                    statement.setBigDecimal(2, amount);
                    statement.setString(3, currency);
                    statement.setString(4, destinationIban);
                    statement.setObject(5, referenceId);
                    statement.setString(6, description);

                    try (ResultSet resultSet = statement.executeQuery()) {

                        resultSet.next();

                        transactionId = resultSet.getObject("transaction_id", UUID.class);

                        createdAt = resultSet.getTimestamp("created_at");
                    }
                }

                connection.commit();

                Transaction transaction = new Transaction(
                        transactionId,
                        sourceAccountId,
                        "TRANSFER_OUT",
                        amount,
                        currency,
                        "COMPLETED",
                        destinationIban,
                        referenceId,
                        description,
                        createdAt
                );

                return new TransactionResult(
                        true,
                        "Interbank debit completed successfully.",
                        currentBalance.subtract(amount),
                        transaction
                );

            } catch (SQLException | RemoteException e) {

                connection.rollback();

                if (e instanceof RemoteException) {
                    throw (RemoteException) e;
                }

                throw new RemoteException("Unable to debit source account.", e);
            }

        } catch (SQLException | IllegalStateException e) {
            throw new RemoteException("Unable to access bank database.", e);
        }
    }

    /**
     * Credits a local bank account for an incoming interbank transfer.
     * <p>
     * Uses {@code ON CONFLICT (reference_id, type) DO NOTHING} to guarantee
     * idempotency: if the coordinator retries this call after a network timeout,
     * the balance update is rolled back and the existing confirmation is returned.
     *
     * @param coordinatorKey  the shared secret key authenticating the coordinator
     * @param destinationIban the recipient's local IBAN
     * @param sourceIban      the sender's external IBAN
     * @param amount          the positive amount to credit
     * @param referenceId     the unique Saga reference ID
     * @param description     optional payment reference
     * @return a {@link TransactionResult} indicating success or why the transfer was rejected
     * @throws RemoteException if unauthorized or a database error occurs
     */
    @Override
    public TransactionResult receiveInterbankTransfer(String coordinatorKey, String destinationIban, String sourceIban, BigDecimal amount, UUID referenceId, String description) throws RemoteException {

        validateCoordinatorKey(coordinatorKey);

        if (destinationIban == null || destinationIban.isBlank()
                || sourceIban == null || sourceIban.isBlank()
                || referenceId == null) {

            return new TransactionResult(
                    false,
                    "Invalid transfer details.",
                    null,
                    null
            );
        }

        try {
            validateAmount(amount);
        } catch (RemoteException e) {
            return new TransactionResult(
                    false,
                    "The transfer amount is not valid.",
                    null,
                    null
            );
        }

        destinationIban = destinationIban.trim().toUpperCase();
        sourceIban = sourceIban.trim().toUpperCase();

        if (destinationIban.equals(sourceIban)) {
            return new TransactionResult(
                    false,
                    "The source and destination accounts must be different.",
                    null,
                    null
            );
        }

        try (Connection connection = DatabaseConfig.getConnection()) {

            connection.setAutoCommit(false);

            try {
                // Lock the recipient's account row
                String accountSql = """
                    SELECT account_id, currency, balance
                    FROM bank_accounts
                    WHERE iban = ?
                      AND active = TRUE
                    FOR UPDATE
                    """;

                UUID destinationAccountId;
                String currency;
                BigDecimal currentBalance;

                try (PreparedStatement statement = connection.prepareStatement(accountSql)) {

                    statement.setString(1, destinationIban);

                    try (ResultSet resultSet = statement.executeQuery()) {

                        if (!resultSet.next()) {
                            connection.rollback();

                            return new TransactionResult(
                                    false,
                                    "The destination account was not found or is inactive.",
                                    null,
                                    null
                            );
                        }

                        destinationAccountId = resultSet.getObject(
                                "account_id",
                                UUID.class
                        );

                        currency = resultSet.getString("currency");
                        currentBalance = resultSet.getBigDecimal("balance");
                    }
                }

                if (!"EUR".equalsIgnoreCase(currency)) {
                    connection.rollback();

                    return new TransactionResult(
                            false,
                            "The destination account does not support EUR transfers.",
                            currentBalance,
                            null
                    );
                }

                // Optimistically add the amount to the recipient's balance
                String updateSql = """
                    UPDATE bank_accounts
                    SET balance = balance + ?
                    WHERE account_id = ?
                    """;

                try (PreparedStatement statement = connection.prepareStatement(updateSql)) {

                    statement.setBigDecimal(1, amount);
                    statement.setObject(2, destinationAccountId);

                    if (statement.executeUpdate() != 1) {
                        throw new SQLException("Unable to update destination balance.");
                    }
                }

                // Insert TRANSFER_IN only if (reference_id, 'TRANSFER_IN') does not exist yet
                String transactionSql = """
                    INSERT INTO transactions (
                        account_id,
                        type,
                        amount,
                        currency,
                        status,
                        counterparty_iban,
                        reference_id,
                        description
                    )
                    VALUES (?, 'TRANSFER_IN', ?, ?, 'COMPLETED', ?, ?, ?)
                    ON CONFLICT (reference_id, type)
                    WHERE reference_id IS NOT NULL
                    DO NOTHING
                    RETURNING transaction_id, created_at
                    """;

                UUID transactionId;
                Timestamp createdAt;

                try (PreparedStatement statement = connection.prepareStatement(transactionSql)) {

                    statement.setObject(1, destinationAccountId);
                    statement.setBigDecimal(2, amount);
                    statement.setString(3, currency);
                    statement.setString(4, sourceIban);
                    statement.setObject(5, referenceId);
                    statement.setString(6, description);

                    try (ResultSet resultSet = statement.executeQuery()) {

                        if (!resultSet.next()) {
                            // Duplicate reference detected: undo the balance increment above
                            connection.rollback();

                            // Verify that the existing transaction matches the exact same parameters
                            try (Connection checkConnection = DatabaseConfig.getConnection()) {

                                String existingSql = """
                                    SELECT account_id, amount, currency,
                                           counterparty_iban
                                    FROM transactions
                                    WHERE reference_id = ?
                                      AND type = 'TRANSFER_IN'
                                      AND status = 'COMPLETED'
                                    """;

                                try (PreparedStatement checkStatement = checkConnection.prepareStatement(existingSql)) {

                                    checkStatement.setObject(1, referenceId);

                                    try (ResultSet existingResult = checkStatement.executeQuery()) {

                                        if (!existingResult.next()) {
                                            return new TransactionResult(
                                                    false,
                                                    "The transfer could not be confirmed.",
                                                    null,
                                                    null
                                            );
                                        }

                                        boolean sameOperation =
                                                destinationAccountId.equals(
                                                        existingResult.getObject(
                                                                "account_id",
                                                                UUID.class
                                                        ))
                                                        && amount.compareTo(
                                                        existingResult.getBigDecimal("amount")
                                                ) == 0
                                                        && "EUR".equalsIgnoreCase(
                                                        existingResult.getString("currency")
                                                )
                                                        && sourceIban.equalsIgnoreCase(
                                                        existingResult.getString("counterparty_iban")
                                                );

                                        if (!sameOperation) {
                                            return new TransactionResult(
                                                    false,
                                                    "This transfer reference has already been used.",
                                                    null,
                                                    null
                                            );
                                        }
                                    }
                                }

                                Transaction existingTransaction =
                                        findTransactionByReference(
                                                checkConnection,
                                                referenceId,
                                                "TRANSFER_IN"
                                        );

                                BigDecimal balance = null;

                                String balanceSql = """
                                    SELECT balance
                                    FROM bank_accounts
                                    WHERE account_id = ?
                                    """;

                                try (PreparedStatement balanceStatement = checkConnection.prepareStatement(balanceSql)) {

                                    balanceStatement.setObject(1, destinationAccountId);

                                    try (ResultSet balanceResult = balanceStatement.executeQuery()) {

                                        if (balanceResult.next()) {
                                            balance = balanceResult.getBigDecimal("balance");
                                        }
                                    }
                                }

                                return new TransactionResult(
                                        true,
                                        "This transfer has already been received.",
                                        balance,
                                        existingTransaction
                                );
                            }
                        }

                        transactionId = resultSet.getObject(
                                "transaction_id",
                                UUID.class
                        );

                        createdAt = resultSet.getTimestamp("created_at");
                    }
                }

                connection.commit();

                Transaction transaction = new Transaction(
                        transactionId,
                        destinationAccountId,
                        "TRANSFER_IN",
                        amount,
                        currency,
                        "COMPLETED",
                        sourceIban,
                        referenceId,
                        description,
                        createdAt
                );

                return new TransactionResult(
                        true,
                        "The transfer was received successfully.",
                        currentBalance.add(amount),
                        transaction
                );

            } catch (SQLException e) {
                connection.rollback();
                throw e;
            }

        } catch (SQLException | IllegalStateException e) {
            throw new RemoteException("Unable to process the incoming transfer.", e);
        }
    }

    /**
     * Executes a compensating transaction ({@code TRANSFER_REVERSAL}) that refunds
     * a previously debited interbank transfer when the destination bank rejects or
     * fails to accept the funds.
     * <p>
     * This operation is <b>idempotent</b>: calling it multiple times with the same
     * {@code referenceId} refunds the sender only once.
     *
     * @param coordinatorKey the shared secret key authenticating the coordinator
     * @param referenceId    the unique Saga reference ID of the original debit
     * @param description    optional explanation for the reversal
     * @return a {@link TransactionResult} confirming the refund
     * @throws RemoteException if the original debit does not exist or a database error occurs
     */
    @Override
    public TransactionResult reverseInterbankTransfer(String coordinatorKey, UUID referenceId, String description) throws RemoteException {

        validateCoordinatorKey(coordinatorKey);

        if (referenceId == null) {
            throw new RemoteException("Invalid transfer reference.");
        }

        try (Connection connection = DatabaseConfig.getConnection()) {

            connection.setAutoCommit(false);

            try {

                // Step 1: Find the original completed TRANSFER_OUT to know which account and amount to refund
                Transaction original = findTransactionByReference(connection, referenceId, "TRANSFER_OUT");

                if (original == null || !"COMPLETED".equals(original.getStatus())) {
                    throw new RemoteException("Original completed transfer not found.");
                }

                UUID sourceAccountId = original.getAccountId();

                // Step 2: Lock the sender's account row
                String accountsSql = """
                        SELECT account_id, currency, balance
                        FROM bank_accounts
                        WHERE account_id = ?
                          AND active = TRUE
                        FOR UPDATE
                        """;

                BigDecimal currentBalance;
                String currency;

                try (PreparedStatement statement = connection.prepareStatement(accountsSql)) {

                    statement.setObject(1, sourceAccountId);

                    try (ResultSet resultSet = statement.executeQuery()) {

                        if (!resultSet.next()) {
                            throw new RemoteException("Source account not found or inactive.");
                        }

                        currentBalance = resultSet.getBigDecimal("balance");
                        currency = resultSet.getString("currency");
                    }
                }

                if (!currency.equals(original.getCurrency())) {
                    throw new RemoteException("Original transfer currency does not match the source account.");
                }

                // Step 3: Idempotency check - return immediately if already reversed
                Transaction existing = findTransactionByReference(connection, referenceId, "TRANSFER_REVERSAL");

                if (existing != null) {

                    if (!"COMPLETED".equals(existing.getStatus())
                            || !existing.getAccountId().equals(sourceAccountId)
                            || existing.getAmount().compareTo(original.getAmount()) != 0
                            || !existing.getCurrency().equals(original.getCurrency())) {

                        throw new RemoteException("Invalid existing reversal transaction.");
                    }

                    connection.commit();

                    return new TransactionResult(
                            true,
                            "Transfer was already reversed.",
                            currentBalance,
                            existing
                    );
                }

                // Step 4: Restore the original amount back into the sender's balance
                String updateSql = """
                        UPDATE bank_accounts
                        SET balance = balance + ?
                        WHERE account_id = ?
                        """;

                try (PreparedStatement statement = connection.prepareStatement(updateSql)) {

                    statement.setBigDecimal(1, original.getAmount());
                    statement.setObject(2, sourceAccountId);

                    int updatedRows = statement.executeUpdate();

                    if (updatedRows != 1) {
                        throw new SQLException("Unable to restore source account balance.");
                    }
                }

                // Step 5: Record the TRANSFER_REVERSAL entry linked by referenceId
                String transactionSql = """
                        INSERT INTO transactions (
                            account_id, type, amount, currency, status,
                            counterparty_iban, reference_id, description
                        )
                        VALUES (?, 'TRANSFER_REVERSAL', ?, ?, 'COMPLETED', ?, ?, ?)
                        RETURNING transaction_id, created_at
                        """;

                UUID transactionId;
                Timestamp createdAt;

                String reversalDescription = description;

                if (reversalDescription == null || reversalDescription.isBlank()) {
                    reversalDescription = "Reversal of interbank transfer";
                }

                try (PreparedStatement statement = connection.prepareStatement(transactionSql)) {

                    statement.setObject(1, sourceAccountId);
                    statement.setBigDecimal(2, original.getAmount());
                    statement.setString(3, original.getCurrency());
                    statement.setString(4, original.getCounterpartyIban());
                    statement.setObject(5, referenceId);
                    statement.setString(6, reversalDescription);

                    try (ResultSet resultSet = statement.executeQuery()) {

                        resultSet.next();

                        transactionId = resultSet.getObject("transaction_id", UUID.class);
                        createdAt = resultSet.getTimestamp("created_at");
                    }
                }

                connection.commit();

                Transaction reversal = new Transaction(
                        transactionId,
                        sourceAccountId,
                        "TRANSFER_REVERSAL",
                        original.getAmount(),
                        original.getCurrency(),
                        "COMPLETED",
                        original.getCounterpartyIban(),
                        referenceId,
                        reversalDescription,
                        createdAt
                );

                return new TransactionResult(
                        true,
                        "Interbank transfer reversed successfully.",
                        currentBalance.add(original.getAmount()),
                        reversal
                );

            } catch (SQLException | RemoteException e) {

                connection.rollback();

                if (e instanceof RemoteException) {
                    throw (RemoteException) e;
                }

                throw new RemoteException("Unable to reverse interbank transfer.", e);
            }

        } catch (SQLException | IllegalStateException e) {
            throw new RemoteException("Unable to access bank database.", e);
        }
    }
}