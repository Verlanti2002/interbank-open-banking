
package interbank.bank;

import interbank.config.DatabaseConfig;
import interbank.interfaces.BankRemote;
import interbank.model.BankAccountInfo;
import interbank.model.BankAuthenticationResult;
import interbank.model.Transaction;
import interbank.model.TransactionResult;
import interbank.security.PasswordHasher;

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

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

// Implements the remote operations exposed by a banking institution
public class BankRemoteImpl implements BankRemote {

    private static final long TOKEN_VALIDITY_HOURS = 24;

    private static final SecureRandom secureRandom = new SecureRandom();

    private final String bankId;
    private final String bankName;

    public BankRemoteImpl(String bankId, String bankName) {
        this.bankId = bankId;
        this.bankName = bankName;
    }

    // Retrieves the customer associated with a valid access token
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

    // Validates the amount of a banking transaction
    private void validateAmount(BigDecimal amount) throws RemoteException {

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new RemoteException("Amount must be greater than zero.");
        }

        if (amount.stripTrailingZeros().scale() > 2) {
            throw new RemoteException(
                    "Amount cannot have more than two decimal places."
            );
        }

        if (amount.precision() - amount.scale() > 17) {
            throw new RemoteException(
                    "Amount exceeds the maximum supported value."
            );
        }
    }

    // Validates the input of a banking transaction
    private void validateTransactionInput(UUID accountId, BigDecimal amount) throws RemoteException {

        if (accountId == null) {
            throw new RemoteException("Invalid account ID.");
        }

        validateAmount(amount);
    }

    // Validates requests received from the InterBank coordinator
    private void validateCoordinatorKey(String coordinatorKey) throws RemoteException {

        String expectedKey = System.getenv("INTERBANK_COORDINATOR_KEY");

        if (expectedKey == null || expectedKey.isBlank()) {
            throw new RemoteException(
                    "Coordinator key is not configured on this bank server."
            );
        }

        if (coordinatorKey == null
                || !MessageDigest.isEqual(
                expectedKey.getBytes(StandardCharsets.UTF_8),
                coordinatorKey.getBytes(StandardCharsets.UTF_8))) {

            throw new RemoteException("Unauthorized coordinator request.");
        }
    }

    // Retrieves an existing transaction using its reference and type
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

    // Checks whether the bank server is reachable
    @Override
    public boolean ping() throws RemoteException {
        return true;
    }

    // Returns the identifier of the banking institution
    @Override
    public String getBankId() throws RemoteException {
        return bankId;
    }

    // Returns the name of the banking institution
    @Override
    public String getBankName() throws RemoteException {
        return bankName;
    }

    // Retrieves the number of bank accounts stored in the database
    @Override
    public int getBankAccountCount() throws RemoteException {

        String sql = "SELECT COUNT(*) FROM bank_accounts";

        try (Connection connection = DatabaseConfig.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {

            resultSet.next();

            return resultSet.getInt(1);

        } catch (SQLException | IllegalStateException e) {
            throw new RemoteException(
                    "Unable to retrieve bank account count.",
                    e
            );
        }
    }

    // Authenticates a customer and issues an access token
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

            connection.setAutoCommit(false);

            try {

                UUID customerId;
                String passwordHash;
                String passwordSalt;
                int iterations;

                // Retrieve customer credentials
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

                // Verify customer password
                boolean validPassword = PasswordHasher.verifyPassword(password, passwordSalt, passwordHash, iterations);

                if (!validPassword) {
                    throw new RemoteException("Invalid client code or password.");
                }

                // Retrieve active customer accounts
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

                // Generate a random access token
                byte[] tokenBytes = new byte[32];
                secureRandom.nextBytes(tokenBytes);

                String accessToken = Base64.getUrlEncoder()
                        .withoutPadding()
                        .encodeToString(tokenBytes);

                // Calculate the token hash
                byte[] tokenHashBytes = MessageDigest
                        .getInstance("SHA-256")
                        .digest(accessToken.getBytes(StandardCharsets.UTF_8));

                String tokenHash = HexFormat.of().formatHex(tokenHashBytes);

                // Set token expiration
                long expirationTime = System.currentTimeMillis() + TOKEN_VALIDITY_HOURS * 60 * 60 * 1000;

                Timestamp expiresAt = new Timestamp(expirationTime);

                // Store only the token hash
                try (PreparedStatement statement = connection.prepareStatement(tokenSql)) {

                    statement.setObject(1, customerId);
                    statement.setString(2, tokenHash);
                    statement.setTimestamp(3, expiresAt);

                    statement.executeUpdate();
                }

                connection.commit();

                // Return the original token and linked account information
                return new BankAuthenticationResult(
                        accessToken,
                        expiresAt,
                        accounts
                );

            } catch (SQLException | GeneralSecurityException |
                     RemoteException e) {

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

    // Retrieves the balance of a bank account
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

            // Validate the access token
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

    // Deposits money into a bank account
    @Override
    public TransactionResult deposit(String accessToken, UUID accountId, BigDecimal amount, String description) throws RemoteException {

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

    // Withdraws money from a bank account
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

    // Retrieves the transaction history of a bank account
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

    // Executes a transfer between two accounts of the same bank
    @Override
    public TransactionResult transfer(String accessToken, UUID sourceAccountId, String destinationIban, BigDecimal amount, String description) throws RemoteException {

        validateTransactionInput(sourceAccountId, amount);

        if (destinationIban == null || destinationIban.isBlank()) {
            throw new RemoteException("Invalid destination IBAN.");
        }

        destinationIban = destinationIban.trim().toUpperCase();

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

                // Prevent transfers to the same account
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

                try (PreparedStatement statement = connection.prepareStatement(debitSql)) {

                    statement.setBigDecimal(1, amount);
                    statement.setObject(2, sourceAccountId);
                    statement.executeUpdate();
                }

                try (PreparedStatement statement = connection.prepareStatement(creditSql)) {

                    statement.setBigDecimal(1, amount);
                    statement.setString(2, destinationIban);

                    int updatedRows = statement.executeUpdate();

                    if (updatedRows != 1) {
                        throw new SQLException("Unable to credit destination account.");
                    }
                }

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


    // Retrieves the status of an interbank transfer transaction
    @Override
    public Transaction getInterbankTransferStatus(String coordinatorKey, UUID referenceId, String transactionType) throws RemoteException {

        // Verifies that the request comes from the Coordinator
        validateCoordinatorKey(coordinatorKey);

        // Validates the transaction reference
        if (referenceId == null) {
            throw new RemoteException("Invalid transfer reference.");
        }

        // Allows only interbank transfer transaction types
        if (!"TRANSFER_OUT".equals(transactionType)
                && !"TRANSFER_IN".equals(transactionType)
                && !"TRANSFER_REVERSAL".equals(transactionType)) {

            throw new RemoteException("Invalid transaction type.");
        }

        try (Connection connection = DatabaseConfig.getConnection()) {

            // Searches for the transaction using its reference and type
            return findTransactionByReference(
                    connection,
                    referenceId,
                    transactionType
            );

        } catch (SQLException e) {

            throw new RemoteException("Unable to retrieve the transfer status.", e);
        }
    }

    // Debits an account for an interbank transfer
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

                // Lock the source account
                try (PreparedStatement statement = connection.prepareStatement(accountSql)) {

                    statement.setObject(1, sourceAccountId);
                    statement.setObject(2, customerId);

                    try (ResultSet resultSet = statement.executeQuery()) {

                        if (!resultSet.next()) {
                            throw new RemoteException(
                                    "Source account not found or access denied."
                            );
                        }

                        sourceIban = resultSet.getString("iban");
                        currency = resultSet.getString("currency");
                        currentBalance = resultSet.getBigDecimal("balance");
                    }
                }


// Check whether this transfer was already processed
                Transaction existing = findTransactionByReference(
                        connection, referenceId, "TRANSFER_OUT"
                );

                if (existing != null) {

                    if (!"COMPLETED".equals(existing.getStatus())
                            || !existing.getAccountId().equals(sourceAccountId)
                            || existing.getAmount().compareTo(amount) != 0
                            || !existing.getCurrency().equals(currency)
                            || !destinationIban.equalsIgnoreCase(
                            existing.getCounterpartyIban())) {

                        throw new RemoteException(
                                "Transfer reference already used for another operation."
                        );
                    }

                    // Check whether the original debit was already reversed
                    Transaction reversal = findTransactionByReference(
                            connection, referenceId, "TRANSFER_REVERSAL"
                    );

                    if (reversal != null) {

                        if (!reversal.getAccountId().equals(sourceAccountId)
                                || reversal.getAmount().compareTo(amount) != 0
                                || !reversal.getCurrency().equals(currency)) {

                            throw new RemoteException(
                                    "Invalid existing reversal transaction."
                            );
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

                String updateSql = """
                        UPDATE bank_accounts
                        SET balance = balance - ?
                        WHERE account_id = ?
                        """;

                try (PreparedStatement statement =
                             connection.prepareStatement(updateSql)) {

                    statement.setBigDecimal(1, amount);
                    statement.setObject(2, sourceAccountId);

                    int updatedRows = statement.executeUpdate();

                    if (updatedRows != 1) {
                        throw new SQLException(
                                "Unable to debit source account."
                        );
                    }
                }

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

                try (PreparedStatement statement =
                             connection.prepareStatement(transactionSql)) {

                    statement.setObject(1, sourceAccountId);
                    statement.setBigDecimal(2, amount);
                    statement.setString(3, currency);
                    statement.setString(4, destinationIban);
                    statement.setObject(5, referenceId);
                    statement.setString(6, description);

                    try (ResultSet resultSet = statement.executeQuery()) {

                        resultSet.next();

                        transactionId = resultSet.getObject(
                                "transaction_id", UUID.class
                        );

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

    // Receives an incoming interbank transfer
    @Override
    public TransactionResult receiveInterbankTransfer(
            String coordinatorKey,
            String destinationIban,
            String sourceIban,
            BigDecimal amount,
            UUID referenceId,
            String description) throws RemoteException {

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
                // Locks the destination account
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

                try (PreparedStatement statement =
                             connection.prepareStatement(accountSql)) {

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

                // Credits the destination account
                String updateSql = """
                    UPDATE bank_accounts
                    SET balance = balance + ?
                    WHERE account_id = ?
                    """;

                try (PreparedStatement statement =
                             connection.prepareStatement(updateSql)) {

                    statement.setBigDecimal(1, amount);
                    statement.setObject(2, destinationAccountId);

                    if (statement.executeUpdate() != 1) {
                        throw new SQLException("Unable to update destination balance.");
                    }
                }

                // Records the incoming transfer only if it does not already exist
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

                try (PreparedStatement statement =
                             connection.prepareStatement(transactionSql)) {

                    statement.setObject(1, destinationAccountId);
                    statement.setBigDecimal(2, amount);
                    statement.setString(3, currency);
                    statement.setString(4, sourceIban);
                    statement.setObject(5, referenceId);
                    statement.setString(6, description);

                    try (ResultSet resultSet = statement.executeQuery()) {

                        if (!resultSet.next()) {
                            // This reference was already used.
                            // Rollback also cancels the balance update above.
                            connection.rollback();

                            try (Connection checkConnection =
                                         DatabaseConfig.getConnection()) {

                                String existingSql = """
                                    SELECT account_id, amount, currency,
                                           counterparty_iban
                                    FROM transactions
                                    WHERE reference_id = ?
                                      AND type = 'TRANSFER_IN'
                                      AND status = 'COMPLETED'
                                    """;

                                try (PreparedStatement checkStatement =
                                             checkConnection.prepareStatement(existingSql)) {

                                    checkStatement.setObject(1, referenceId);

                                    try (ResultSet existingResult =
                                                 checkStatement.executeQuery()) {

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

                                try (PreparedStatement balanceStatement =
                                             checkConnection.prepareStatement(balanceSql)) {

                                    balanceStatement.setObject(1, destinationAccountId);

                                    try (ResultSet balanceResult =
                                                 balanceStatement.executeQuery()) {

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
            throw new RemoteException(
                    "Unable to process the incoming transfer.",
                    e
            );
        }
    }

    // Reverses a previously executed interbank debit
    @Override
    public TransactionResult reverseInterbankTransfer(String coordinatorKey, UUID referenceId, String description) throws RemoteException {

        validateCoordinatorKey(coordinatorKey);

        if (referenceId == null) {
            throw new RemoteException("Invalid transfer reference.");
        }

        try (Connection connection = DatabaseConfig.getConnection()) {

            connection.setAutoCommit(false);

            try {

                // Retrieve the original debit
                Transaction original = findTransactionByReference(connection, referenceId, "TRANSFER_OUT");

                if (original == null || !"COMPLETED".equals(original.getStatus())) {

                    throw new RemoteException("Original completed transfer not found.");
                }

                UUID sourceAccountId = original.getAccountId();

                // Lock the source account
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

                // Check whether the transfer was already reversed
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

                if (reversalDescription == null
                        || reversalDescription.isBlank()) {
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
