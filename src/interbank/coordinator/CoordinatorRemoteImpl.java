
package interbank.coordinator;

import interbank.config.DatabaseConfig;
import interbank.interfaces.BankRemote;
import interbank.interfaces.CoordinatorRemote;
import interbank.model.BankAccountInfo;
import interbank.model.BankAuthenticationResult;
import interbank.model.BankIntegrationResult;
import interbank.model.LinkedAccountInfo;
import interbank.model.Transaction;
import interbank.model.TransactionResult;
import interbank.model.BankInfo;

import interbank.security.PasswordHasher;
import interbank.security.TokenEncryption;

import java.rmi.NotBoundException;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;

import java.security.GeneralSecurityException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.math.BigDecimal;

// Implements the remote operations exposed by the InterBank coordinator
public class CoordinatorRemoteImpl implements CoordinatorRemote {

    private static final int REGISTRY_PORT = 1099;

    @Override
    public void registerUser(String email, String password) throws RemoteException {

        if (email == null || email.isBlank()) {
            throw new RemoteException("Email cannot be empty.");
        }

        if (password == null || password.length() < 8) {
            throw new RemoteException("Password must contain at least 8 characters.");
        }

        String salt = PasswordHasher.generateSalt();
        int iterations = PasswordHasher.getIterations();

        String passwordHash;

        try {
            passwordHash = PasswordHasher.hashPassword(password, salt, iterations);
        } catch (GeneralSecurityException e) {
            throw new RemoteException("Unable to process password.", e);
        }

        String sql = """
            INSERT INTO users (
                user_id,
                email,
                password_hash,
                password_salt,
                iterations
            )
            VALUES (?, ?, ?, ?, ?)
            """;

        try (Connection connection = DatabaseConfig.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setObject(1, UUID.randomUUID());
            statement.setString(2, email.trim());
            statement.setString(3, passwordHash);
            statement.setString(4, salt);
            statement.setInt(5, iterations);

            statement.executeUpdate();

        } catch (SQLException e) {
            if ("23505".equals(e.getSQLState())) {
                throw new RemoteException("Email already exists.");
            }

            throw new RemoteException("Unable to register user.", e);
        }
    }

    @Override
    public UUID loginUser(String email, String password) throws RemoteException {

        if (email == null || email.isBlank() || password == null) {
            throw new RemoteException("Invalid email or password.");
        }

        String sql = """
            SELECT user_id, password_hash, password_salt, iterations
            FROM users
            WHERE email = ?
            """;

        try (Connection connection = DatabaseConfig.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, email.trim());

            try (ResultSet result = statement.executeQuery()) {

                if (!result.next()) {
                    throw new RemoteException("Invalid email or password.");
                }

                UUID userId = result.getObject("user_id", UUID.class);
                String passwordHash = result.getString("password_hash");
                String passwordSalt = result.getString("password_salt");
                int iterations = result.getInt("iterations");

                boolean valid = PasswordHasher.verifyPassword(password, passwordSalt, passwordHash, iterations);

                if (!valid) {
                    throw new RemoteException("Invalid email or password.");
                }

                return userId;
            }

        } catch (SQLException | GeneralSecurityException e) {
            throw new RemoteException("Unable to authenticate user.", e);
        }
    }


    // Retrieves enabled banks not yet integrated by the user
    @Override
    public List<BankInfo> getAvailableBanks(UUID userId) throws RemoteException {

        if (userId == null) {
            throw new RemoteException("Invalid user.");
        }

        String sql = """
            SELECT
                b.bank_id,
                b.bank_name
            FROM banks b
            WHERE b.enabled = TRUE
              AND NOT EXISTS (
                  SELECT 1
                  FROM bank_connections bc
                  WHERE bc.user_id = ?
                    AND bc.bank_id = b.bank_id
                    AND bc.revoked_at IS NULL
                    AND bc.expires_at > CURRENT_TIMESTAMP
              )
            ORDER BY b.bank_name
            """;

        List<BankInfo> banks = new ArrayList<>();

        try (Connection connection = DatabaseConfig.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setObject(1, userId);

            try (ResultSet resultSet = statement.executeQuery()) {

                while (resultSet.next()) {

                    BankInfo bank = new BankInfo(
                            resultSet.getString("bank_id"),
                            resultSet.getString("bank_name")
                    );

                    banks.add(bank);
                }
            }

        } catch (SQLException | IllegalStateException e) {
            throw new RemoteException("Unable to retrieve available banks.", e);
        }

        return banks;
    }


    // Retrieves the remote service of a banking institution
    private BankRemote getBankRemote(String bankId) throws RemoteException {

        String sql = """
                SELECT host, service_name
                FROM banks
                WHERE bank_id = ?
                  AND enabled = TRUE
                """;

        try (Connection connection = DatabaseConfig.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, bankId);

            try (ResultSet resultSet = statement.executeQuery()) {

                if (!resultSet.next()) {
                    throw new RemoteException(
                            "Bank not found or unavailable: " + bankId
                    );
                }

                Registry registry = LocateRegistry.getRegistry(
                        resultSet.getString("host"),
                        REGISTRY_PORT
                );

                return (BankRemote) registry.lookup(
                        resultSet.getString("service_name")
                );
            }

        } catch (SQLException | NotBoundException |
                 IllegalStateException e) {

            throw new RemoteException("Unable to contact banking institution: " + bankId, e);
        }
    }

    // Authenticates a bank customer and links their accounts to InterBank
    @Override
    public BankIntegrationResult integrateBank(UUID userId, String bankId, String clientCode, String bankPassword) throws RemoteException {

        if (userId == null || bankId == null || bankId.isBlank()
                || clientCode == null || clientCode.isBlank()
                || bankPassword == null || bankPassword.isEmpty()) {

            throw new RemoteException("Invalid bank integration data.");
        }

        // Authenticate the customer with the selected bank
        BankRemote bank = getBankRemote(bankId);

        BankAuthenticationResult authentication = bank.authenticateCustomer(clientCode, bankPassword);

        if (authentication == null
                || authentication.getAccessToken() == null
                || authentication.getAccounts() == null
                || authentication.getAccounts().isEmpty()) {

            throw new RemoteException("Bank authentication returned no usable accounts.");
        }

        // Encrypt the access token before storing it in InterBank
        String encryptedToken;

        try {
            encryptedToken = TokenEncryption.encrypt(authentication.getAccessToken()
            );
        } catch (GeneralSecurityException | IllegalStateException e) {
            throw new RemoteException("Unable to encrypt bank access token.", e);
        }

        String bankName = bank.getBankName();

        String expireOldConnectionsSql = """
                UPDATE bank_connections
                SET revoked_at = CURRENT_TIMESTAMP
                WHERE user_id = ?
                  AND bank_id = ?
                  AND revoked_at IS NULL
                  AND expires_at <= CURRENT_TIMESTAMP
                """;

        String connectionSql = """
                INSERT INTO bank_connections (
                    user_id,
                    bank_id,
                    encrypted_access_token,
                    expires_at
                )
                VALUES (?, ?, ?, ?)
                RETURNING connection_id
                """;

        String accountSql = """
                INSERT INTO linked_accounts (
                    connection_id,
                    external_account_id,
                    iban,
                    currency,
                    owner, 
                    opened_at
                )
                VALUES (?, ?, ?, ?, ?, ?)
                """;

        try (Connection connection = DatabaseConfig.getConnection()) {

            connection.setAutoCommit(false);

            try {

                // Mark expired connections as revoked
                try (PreparedStatement statement = connection.prepareStatement(expireOldConnectionsSql)) {

                    statement.setObject(1, userId);
                    statement.setString(2, bankId);
                    statement.executeUpdate();
                }

                // Create the new bank connection
                UUID connectionId;

                try (PreparedStatement statement = connection.prepareStatement(connectionSql)) {

                    statement.setObject(1, userId);
                    statement.setString(2, bankId);
                    statement.setString(3, encryptedToken);
                    statement.setTimestamp(4, authentication.getExpiresAt());

                    try (ResultSet resultSet = statement.executeQuery()) {

                        if (!resultSet.next()) {
                            throw new SQLException("Unable to create bank connection.");
                        }

                        connectionId = resultSet.getObject("connection_id", UUID.class
                        );
                    }
                }

                // Link all accounts returned by the bank
                try (PreparedStatement statement = connection.prepareStatement(accountSql)) {

                    for (BankAccountInfo account : authentication.getAccounts()) {

                        statement.setObject(1, connectionId);
                        statement.setObject(2, account.getAccountId());
                        statement.setString(3, account.getIban());
                        statement.setString(4, account.getCurrency());
                        statement.setString(5, account.getOwner());
                        statement.setTimestamp(6, account.getOpenedAt());

                        statement.executeUpdate();
                    }
                }

                connection.commit();

                return new BankIntegrationResult(bankName, authentication.getAccounts());

            } catch (SQLException e) {

                connection.rollback();

                if ("23505".equals(e.getSQLState())) {
                    throw new RemoteException("This bank is already integrated.");
                }

                throw new RemoteException("Unable to save bank integration.", e);

            }

        } catch (SQLException | IllegalStateException e) {

            throw new RemoteException("Unable to access InterBank database.", e);
        }
    }


    // Retrieves all bank accounts linked to an InterBank user
    @Override
    public List<LinkedAccountInfo> getLinkedAccounts(UUID userId) throws RemoteException {

        if (userId == null) {
            throw new RemoteException("Invalid user ID.");
        }

        String sql = """
                SELECT
                    la.linked_account_id,
                    la.connection_id,
                    la.external_account_id,
                    b.bank_id,
                    b.bank_name,
                    la.iban,
                    la.currency,
                    la.owner,
                    la.opened_at,
                    bc.expires_at
                FROM linked_accounts la
                JOIN bank_connections bc
                    ON la.connection_id = bc.connection_id
                JOIN banks b
                    ON bc.bank_id = b.bank_id
                WHERE bc.user_id = ?
                  AND bc.revoked_at IS NULL
                ORDER BY b.bank_name, la.iban
                """;

        List<LinkedAccountInfo> accounts = new ArrayList<>();

        try (Connection connection = DatabaseConfig.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setObject(1, userId);

            try (ResultSet resultSet = statement.executeQuery()) {

                while (resultSet.next()) {

                    LinkedAccountInfo account = new LinkedAccountInfo(
                            resultSet.getObject("linked_account_id", UUID.class),
                            resultSet.getObject("connection_id", UUID.class),
                            resultSet.getObject("external_account_id", UUID.class),
                            resultSet.getString("bank_id"),
                            resultSet.getString("bank_name"),
                            resultSet.getString("iban"),
                            resultSet.getString("currency"),
                            resultSet.getString("owner"),
                            resultSet.getTimestamp("opened_at"),
                            resultSet.getTimestamp("expires_at")
                    );

                    accounts.add(account);
                }
            }

            return accounts;

        } catch (SQLException e) {
            throw new RemoteException("Unable to retrieve linked accounts.", e);
        }
    }


    // Executes an intra-bank or interbank transfer
    @Override
    public TransactionResult transfer(
            UUID userId,
            UUID linkedAccountId,
            String destinationIban,
            BigDecimal amount,
            String description
    ) throws RemoteException {

        if (userId == null || linkedAccountId == null) {
            throw new RemoteException("Invalid user or account.");
        }

        if (amount == null
                || amount.compareTo(BigDecimal.ZERO) <= 0
                || amount.stripTrailingZeros().scale() > 2
                || amount.precision() - amount.scale() > 17) {

            throw new RemoteException("Invalid transfer amount.");
        }

        if (destinationIban == null) {
            throw new RemoteException("Invalid destination IBAN.");
        }

        destinationIban = destinationIban.trim().toUpperCase();

        // Validate the Italian IBAN format
        if (!destinationIban.matches(
                "IT[0-9]{2}[A-Z][0-9]{10}[A-Z0-9]{12}")) {

            throw new RemoteException("Invalid Italian IBAN format.");
        }

        // Retrieve the source account and its bank connection
        String sourceSql = """
                SELECT
                    la.external_account_id,
                    la.iban,
                    la.currency,
                    bc.encrypted_access_token,
                    b.bank_id
                FROM linked_accounts la
                JOIN bank_connections bc
                    ON la.connection_id = bc.connection_id
                JOIN banks b
                    ON bc.bank_id = b.bank_id
                WHERE bc.user_id = ?
                  AND la.linked_account_id = ?
                  AND bc.revoked_at IS NULL
                  AND bc.expires_at > CURRENT_TIMESTAMP
                """;

        UUID sourceAccountId;
        String sourceIban;
        String sourceCurrency;
        String sourceBankId;
        String encryptedToken;

        try (Connection connection = DatabaseConfig.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(sourceSql)) {

            statement.setObject(1, userId);
            statement.setObject(2, linkedAccountId);

            try (ResultSet resultSet = statement.executeQuery()) {

                if (!resultSet.next()) {
                    throw new RemoteException(
                            "Source account not found or bank connection expired."
                    );
                }

                sourceAccountId = resultSet.getObject(
                        "external_account_id", UUID.class
                );

                sourceIban = resultSet.getString("iban");
                sourceCurrency = resultSet.getString("currency");
                sourceBankId = resultSet.getString("bank_id");
                encryptedToken = resultSet.getString(
                        "encrypted_access_token"
                );
            }

        } catch (SQLException | IllegalStateException e) {
            throw new RemoteException("Unable to retrieve source account.", e);
        }

        if (!"EUR".equalsIgnoreCase(sourceCurrency)) {
            throw new RemoteException("Only EUR transfers are supported.");
        }

        // Prevent transfers to the same account
        if (sourceIban.equalsIgnoreCase(destinationIban)) {
            throw new RemoteException(
                    "Source and destination accounts must be different."
            );
        }

        // Identify the destination bank using the ABI
        String destinationAbi = destinationIban.substring(5, 10);

        String destinationBankSql = """
                SELECT bank_id
                FROM banks
                WHERE abi = ?
                  AND enabled = TRUE
                """;

        String destinationBankId;

        try (Connection connection = DatabaseConfig.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(destinationBankSql)) {

            statement.setString(1, destinationAbi);

            try (ResultSet resultSet = statement.executeQuery()) {

                if (!resultSet.next()) {
                    throw new RemoteException(
                            "Destination bank not found or unavailable."
                    );
                }

                destinationBankId = resultSet.getString("bank_id");
            }

        } catch (SQLException | IllegalStateException e) {
            throw new RemoteException(
                    "Unable to identify destination bank.", e
            );
        }

        // Decrypt the source bank access token
        String accessToken;

        try {
            accessToken = TokenEncryption.decrypt(encryptedToken);
        } catch (GeneralSecurityException | IllegalStateException e) {
            throw new RemoteException(
                    "Unable to decrypt bank access token.", e
            );
        }

        // Retrieve the source bank service
        BankRemote sourceBank = getBankRemote(sourceBankId);

        // Handle transfers between accounts of the same bank
        if (sourceBankId.equals(destinationBankId)) {

            return sourceBank.transfer(
                    accessToken,
                    sourceAccountId,
                    destinationIban,
                    amount,
                    description
            );
        }

        // Retrieve the destination bank service
        BankRemote destinationBank = getBankRemote(destinationBankId);

        // Retrieve the shared coordinator key
        String coordinatorKey = System.getenv(
                "INTERBANK_COORDINATOR_KEY"
        );

        if (coordinatorKey == null || coordinatorKey.isBlank()) {
            throw new RemoteException(
                    "Coordinator key is not configured."
            );
        }

        // Generate a unique reference for this interbank transfer
        UUID referenceId = UUID.randomUUID();

        // Debit the source account
        TransactionResult debitResult;

        try {

            debitResult = sourceBank.debitInterbankTransfer(
                    accessToken,
                    sourceAccountId,
                    destinationIban,
                    amount,
                    referenceId,
                    description
            );

        } catch (RemoteException e) {

            // The source debit outcome could not be confirmed.
            // Do not continue with the destination credit.

            return new TransactionResult(
                    false,
                    "Unable to confirm the source debit. " +
                            "The transfer was not continued. " +
                            "Check the source account before retrying.",
                    null,
                    null
            );
        }

        if (debitResult == null) {

            return new TransactionResult(
                    false,
                    "Source bank returned no result. " +
                            "The debit outcome could not be confirmed. " +
                            "Check the source account before retrying.",
                    null,
                    null
            );
        }

        if (!debitResult.isSuccessful()) {

            return new TransactionResult(
                    false,
                    debitResult.getMessage(),
                    debitResult.getBalance(),
                    debitResult.getTransaction()
            );
        }

        // Credit the destination account
        TransactionResult creditResult;

        try {

            creditResult = destinationBank.receiveInterbankTransfer(
                    coordinatorKey,
                    destinationIban,
                    sourceIban,
                    amount,
                    referenceId,
                    description
            );

        } catch (RemoteException e) {

            // The destination bank outcome is unknown.
            // Do not reverse automatically because the credit may have succeeded.

            return new TransactionResult(
                    false,
                    "Destination bank response is uncertain. " +
                            "The source account has been debited. " +
                            "Manual reconciliation is required. Do not retry blindly.",
                    debitResult.getBalance(),
                    debitResult.getTransaction()
            );
        }

        if (creditResult == null) {

            return new TransactionResult(
                    false,
                    "Destination bank returned no result. " +
                            "The credit outcome could not be confirmed. " +
                            "The source account has been debited. " +
                            "Manual reconciliation is required. Do not retry blindly.",
                    debitResult.getBalance(),
                    debitResult.getTransaction()
            );
        }

        if (!creditResult.isSuccessful()) {

            // The destination explicitly rejected the transfer.
            // Compensate the source debit.

            try {

                TransactionResult reversalResult =
                        sourceBank.reverseInterbankTransfer(
                                coordinatorKey,
                                referenceId,
                                "Reversal of failed interbank transfer"
                        );

                if (reversalResult != null
                        && reversalResult.isSuccessful()) {

                    return new TransactionResult(
                            false,
                            "Interbank transfer failed. " +
                                    "The source debit was successfully reversed.",
                            reversalResult.getBalance(),
                            reversalResult.getTransaction()
                    );
                }

                return new TransactionResult(
                        false,
                        "Interbank transfer failed. " +
                                "The source reversal was unsuccessful. " +
                                "Manual reconciliation is required.",
                        debitResult.getBalance(),
                        debitResult.getTransaction()
                );

            } catch (RemoteException e) {

                // The compensation outcome could not be confirmed.
                // Do not retry automatically.

                return new TransactionResult(
                        false,
                        "Interbank transfer failed. " +
                                "The source reversal could not be confirmed. " +
                                "Manual reconciliation is required.",
                        debitResult.getBalance(),
                        debitResult.getTransaction()
                );
            }
        }

        // Return the source account transaction and balance
        return new TransactionResult(
                true,
                "Interbank transfer completed successfully.",
                debitResult.getBalance(),
                debitResult.getTransaction()
        );
    }

    // Stores the information needed to contact a linked bank account
    private static class LinkedAccountConnection {

        private final UUID accountId;
        private final String bankId;
        private final String accessToken;

        private LinkedAccountConnection(
                UUID accountId,
                String bankId,
                String accessToken
        ) {
            this.accountId = accountId;
            this.bankId = bankId;
            this.accessToken = accessToken;
        }
    }

    // Retrieves and decrypts the connection information of a linked account
    private LinkedAccountConnection getLinkedAccountConnection(UUID userId, UUID linkedAccountId) throws RemoteException {

        String sql = """
                SELECT
                    la.external_account_id,
                    bc.encrypted_access_token,
                    b.bank_id
                FROM linked_accounts la
                JOIN bank_connections bc
                    ON la.connection_id = bc.connection_id
                JOIN banks b
                    ON bc.bank_id = b.bank_id
                WHERE bc.user_id = ?
                  AND la.linked_account_id = ?
                  AND bc.revoked_at IS NULL
                  AND bc.expires_at > CURRENT_TIMESTAMP
                """;

        try (Connection connection = DatabaseConfig.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setObject(1, userId);
            statement.setObject(2, linkedAccountId);

            try (ResultSet resultSet = statement.executeQuery()) {

                if (!resultSet.next()) {
                    throw new RemoteException("Linked account not found or connection expired.");
                }

                UUID accountId = resultSet.getObject("external_account_id", UUID.class);

                String bankId = resultSet.getString("bank_id");
                String encryptedToken = resultSet.getString("encrypted_access_token");

                String accessToken;

                try {
                    accessToken = TokenEncryption.decrypt(encryptedToken);
                } catch (GeneralSecurityException | IllegalStateException e) {
                    throw new RemoteException("Unable to decrypt bank access token.", e);
                }

                return new LinkedAccountConnection(accountId, bankId, accessToken);
            }

        } catch (SQLException e) {
            throw new RemoteException("Unable to retrieve linked account information.", e);
        }
    }

    // Retrieves the balance of a linked bank account
    @Override
    public BigDecimal getBalance(UUID userId, UUID linkedAccountId) throws RemoteException {

        if (userId == null || linkedAccountId == null) {
            throw new RemoteException("Invalid user or account.");
        }

        LinkedAccountConnection account = getLinkedAccountConnection(userId, linkedAccountId);

        BankRemote bank = getBankRemote(account.bankId);

        return bank.getBalance(account.accessToken, account.accountId);
    }

    // Deposits money into a linked bank account
    @Override
    public TransactionResult deposit(UUID userId, UUID linkedAccountId, BigDecimal amount, String description) throws RemoteException {

        if (userId == null || linkedAccountId == null) {
            throw new RemoteException("Invalid user or account.");
        }

        LinkedAccountConnection account = getLinkedAccountConnection(userId, linkedAccountId);

        BankRemote bank = getBankRemote(account.bankId);

        return bank.deposit(
                account.accessToken,
                account.accountId,
                amount,
                description
        );
    }

    // Withdraws money from a linked bank account
    @Override
    public TransactionResult withdraw(UUID userId, UUID linkedAccountId, BigDecimal amount, String description) throws RemoteException {

        if (userId == null || linkedAccountId == null) {
            throw new RemoteException("Invalid user or account.");
        }

        LinkedAccountConnection account = getLinkedAccountConnection(userId, linkedAccountId);

        BankRemote bank = getBankRemote(account.bankId);

        return bank.withdraw(
                account.accessToken,
                account.accountId,
                amount,
                description
        );
    }

    // Retrieves the transaction history of a linked bank account
    @Override
    public List<Transaction> getTransactionHistory(UUID userId, UUID linkedAccountId) throws RemoteException {

        if (userId == null || linkedAccountId == null) {
            throw new RemoteException("Invalid user or account.");
        }

        LinkedAccountConnection account = getLinkedAccountConnection(userId, linkedAccountId);

        BankRemote bank = getBankRemote(account.bankId);

        return bank.getTransactionHistory(
                account.accessToken,
                account.accountId
        );
    }
}
