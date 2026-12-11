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
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

// Implements the remote operations exposed by the InterBank coordinator
public class CoordinatorRemoteImpl implements CoordinatorRemote {

    private static final int MAX_RECOVERY_RETRIES = 5;
    private final ScheduledExecutorService recoveryScheduler;

    public CoordinatorRemoteImpl() {
        this.recoveryScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "interbank-recovery-worker");
            t.setDaemon(true);
            return t;
        });

        // Runs recovery every 10 seconds starting 5 seconds after boot
        this.recoveryScheduler.scheduleWithFixedDelay(
                this::recoverPendingTransfers,
                5,
                10,
                TimeUnit.SECONDS
        );
    }

    // Checks whether the bank server associated with a linked account is reachable
    @Override
    public boolean isBankOnline(UUID userId, UUID linkedAccountId)
            throws RemoteException {

        if (userId == null || linkedAccountId == null) {
            throw new RemoteException("Invalid linked account.");
        }

        String sql = """
            SELECT b.bank_id
            FROM linked_accounts la
            JOIN bank_connections bc
                ON la.connection_id = bc.connection_id
            JOIN banks b
                ON bc.bank_id = b.bank_id
            WHERE bc.user_id = ?
              AND la.linked_account_id = ?
              AND bc.revoked_at IS NULL
            """;

        try (Connection connection = DatabaseConfig.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setObject(1, userId);
            statement.setObject(2, linkedAccountId);

            try (ResultSet resultSet = statement.executeQuery()) {

                if (!resultSet.next()) {
                    throw new RemoteException("Linked account not found.");
                }

                String bankId = resultSet.getString("bank_id");

                // getBankRemote also performs the ping check
                getBankRemote(bankId);

                return true;
            }

        } catch (SQLException | IllegalStateException e) {
            throw new RemoteException("Unable to check bank server status.", e);
        }
    }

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

    // Retrieves and checks the remote service of a banking institution
    private BankRemote getBankRemote(String bankId) throws RemoteException {

        String sql = """
            SELECT host, rmi_port, service_name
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
                            "Bank not found or disabled: " + bankId
                    );
                }

                Registry registry = LocateRegistry.getRegistry(
                        resultSet.getString("host"),
                        resultSet.getInt("rmi_port")
                );

                BankRemote bank = (BankRemote) registry.lookup(
                        resultSet.getString("service_name")
                );

                // Verify that the actual bank server is reachable
                if (!bank.ping()) {
                    throw new RemoteException(
                            "The bank server is currently unavailable: " + bankId
                    );
                }

                return bank;
            }

        } catch (SQLException | NotBoundException | IllegalStateException e) {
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

        BankRemote bank = getBankRemote(bankId);

        BankAuthenticationResult authentication = bank.authenticateCustomer(clientCode, bankPassword);

        if (authentication == null
                || authentication.getAccessToken() == null
                || authentication.getAccounts() == null
                || authentication.getAccounts().isEmpty()) {

            throw new RemoteException("Bank authentication returned no usable accounts.");
        }

        String encryptedToken;

        try {
            encryptedToken = TokenEncryption.encrypt(authentication.getAccessToken());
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

                try (PreparedStatement statement = connection.prepareStatement(expireOldConnectionsSql)) {
                    statement.setObject(1, userId);
                    statement.setString(2, bankId);
                    statement.executeUpdate();
                }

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

                        connectionId = resultSet.getObject("connection_id", UUID.class);
                    }
                }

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

    // Executes an intra-bank or interbank transfer using Saga persistence
    @Override
    public TransactionResult transfer(UUID userId, UUID linkedAccountId, String destinationIban, BigDecimal amount, String description) throws RemoteException {

        if (userId == null || linkedAccountId == null) {
            throw new RemoteException("Please log in and select an account.");
        }

        if (amount == null
                || amount.compareTo(BigDecimal.ZERO) <= 0
                || amount.stripTrailingZeros().scale() > 2
                || amount.precision() - amount.scale() > 17) {

            throw new RemoteException("Please enter a valid transfer amount.");
        }

        if (destinationIban == null) {
            throw new RemoteException("Please enter the recipient's IBAN.");
        }

        destinationIban = destinationIban.trim().toUpperCase();

        if (!destinationIban.matches("IT[0-9]{2}[A-Z][0-9]{10}[A-Z0-9]{12}")) {
            throw new RemoteException("The recipient's IBAN is not valid.");
        }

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
             PreparedStatement statement = connection.prepareStatement(sourceSql)) {

            statement.setObject(1, userId);
            statement.setObject(2, linkedAccountId);

            try (ResultSet resultSet = statement.executeQuery()) {

                if (!resultSet.next()) {
                    throw new RemoteException("The selected account is unavailable. Please reconnect your bank.");
                }

                sourceAccountId = resultSet.getObject("external_account_id", UUID.class);
                sourceIban = resultSet.getString("iban");
                sourceCurrency = resultSet.getString("currency");
                sourceBankId = resultSet.getString("bank_id");
                encryptedToken = resultSet.getString("encrypted_access_token");
            }

        } catch (RemoteException e) {
            throw e;
        } catch (SQLException | IllegalStateException e) {
            throw new RemoteException("Unable to retrieve the selected account.", e);
        }

        if (!"EUR".equalsIgnoreCase(sourceCurrency)) {
            throw new RemoteException("Only EUR transfers are supported.");
        }

        if (sourceIban.equalsIgnoreCase(destinationIban)) {
            throw new RemoteException("The source and destination accounts must be different.");
        }

        String destinationAbi = destinationIban.substring(5, 10);

        String destinationBankSql = """
            SELECT bank_id
            FROM banks
            WHERE abi = ?
              AND enabled = TRUE
            """;

        String destinationBankId;

        try (Connection connection = DatabaseConfig.getConnection();
             PreparedStatement statement = connection.prepareStatement(destinationBankSql)) {

            statement.setString(1, destinationAbi);

            try (ResultSet resultSet = statement.executeQuery()) {

                if (!resultSet.next()) {
                    throw new RemoteException("The recipient's bank is not supported or is currently unavailable.");
                }

                destinationBankId = resultSet.getString("bank_id");
            }

        } catch (RemoteException e) {
            throw e;
        } catch (SQLException | IllegalStateException e) {
            throw new RemoteException("Unable to identify the recipient's bank.", e);
        }

        String accessToken;

        try {
            accessToken = TokenEncryption.decrypt(encryptedToken);
        } catch (GeneralSecurityException | IllegalStateException e) {
            throw new RemoteException("Unable to access the selected bank account. Please reconnect your bank.", e);
        }

        BankRemote sourceBank;

        try {
            sourceBank = getBankRemote(sourceBankId);
        } catch (RemoteException e) {
            throw new RemoteException("Your bank is currently unavailable. Please try again later.");
        }

        // Intra-bank transfer
        if (sourceBankId.equals(destinationBankId)) {
            try {
                return sourceBank.transfer(
                        accessToken,
                        sourceAccountId,
                        destinationIban,
                        amount,
                        description
                );
            } catch (RemoteException e) {
                throw new RemoteException("The transfer could not be completed. Please check your account before trying again.");
            }
        }

        BankRemote destinationBank;

        try {
            destinationBank = getBankRemote(destinationBankId);
        } catch (RemoteException e) {
            throw new RemoteException("The recipient's bank is currently unavailable. No transfer was started.");
        }

        String coordinatorKey = System.getenv("INTERBANK_COORDINATOR_KEY");

        if (coordinatorKey == null || coordinatorKey.isBlank()) {
            throw new RemoteException("The transfer service is temporarily unavailable.");
        }

        UUID referenceId = UUID.randomUUID();

        // STEP 1: Persist Saga state as DEBIT_PENDING before calling source bank
        saveTransferState(
                referenceId,
                userId,
                sourceBankId,
                sourceAccountId,
                sourceIban,
                destinationBankId,
                destinationIban,
                amount,
                description,
                "DEBIT_PENDING"
        );

        // STEP 2: Debit the source account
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
            // Leave status as DEBIT_PENDING; background worker will check and recover
            return new TransactionResult(
                    false,
                    "Transfer is being processed. Please check your transaction history shortly.",
                    null,
                    null
            );
        }

        if (debitResult == null) {
            return new TransactionResult(
                    false,
                    "Transfer is being processed. Please check your transaction history shortly.",
                    null,
                    null
            );
        }

        if (!debitResult.isSuccessful()) {
            updateTransferStatus(referenceId, "FAILED", false);
            return new TransactionResult(
                    false,
                    debitResult.getMessage(),
                    debitResult.getBalance(),
                    debitResult.getTransaction()
            );
        }

        // Source debit confirmed
        updateTransferStatus(referenceId, "DEBITED", false);

        // Trigger a 10s pause only if the transfer description contains "TEST_DELAY"
        if (description != null && description.toUpperCase().contains("TEST_DELAY")) {
            System.out.println("[FAULT-TEST] Source debited (" + referenceId + "). Pausing 10s before contacting destination bank...");
            try {
                Thread.sleep(10000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        // STEP 3: Credit the destination account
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
            // Leave status as DEBITED; background worker will retry credit or reverse
            return new TransactionResult(
                    false,
                    "Amount debited. The recipient's bank is temporarily unreachable; "
                            + "the transfer will complete or be refunded automatically.",
                    debitResult.getBalance(),
                    debitResult.getTransaction()
            );
        }

        if (creditResult == null) {
            return new TransactionResult(
                    false,
                    "Amount debited. Confirmation from recipient's bank is pending; "
                            + "the transfer will complete or be refunded automatically.",
                    debitResult.getBalance(),
                    debitResult.getTransaction()
            );
        }

        if (!creditResult.isSuccessful()) {
            // Destination explicitly rejected the transfer -> reverse immediately
            updateTransferStatus(referenceId, "CREDIT_FAILED", false);

            try {
                TransactionResult reversalResult = sourceBank.reverseInterbankTransfer(
                        coordinatorKey,
                        referenceId,
                        "Reversal of failed interbank transfer"
                );

                if (reversalResult != null && reversalResult.isSuccessful()) {
                    updateTransferStatus(referenceId, "REVERSED", false);
                    return new TransactionResult(
                            false,
                            "The transfer was rejected by the recipient's bank (" + creditResult.getMessage() + "). "
                                    + "The amount has been returned to your account.",
                            reversalResult.getBalance(),
                            reversalResult.getTransaction()
                    );
                }
            } catch (RemoteException ignored) {
                // Background worker will retry reverseInterbankTransfer
            }

            return new TransactionResult(
                    false,
                    "The transfer was rejected by the recipient's bank. "
                            + "Refund is in progress and will be credited back automatically.",
                    debitResult.getBalance(),
                    debitResult.getTransaction()
            );
        }

        // Both debit and credit succeeded
        updateTransferStatus(referenceId, "COMPLETED", false);

        return new TransactionResult(
                true,
                "The transfer was completed successfully.",
                debitResult.getBalance(),
                debitResult.getTransaction()
        );
    }

    // Background worker that resolves incomplete interbank transfers
    private void recoverPendingTransfers() {
        String coordinatorKey = System.getenv("INTERBANK_COORDINATOR_KEY");
        if (coordinatorKey == null || coordinatorKey.isBlank()) {
            return;
        }

        String selectSql = """
            SELECT reference_id, source_bank_id, source_iban,
                   destination_bank_id, destination_iban,
                   amount, description, status, retry_count, updated_at
            FROM interbank_transfers
            WHERE status IN ('DEBIT_PENDING', 'DEBITED', 'CREDIT_FAILED')
              AND updated_at < CURRENT_TIMESTAMP - INTERVAL '5 seconds'
            ORDER BY updated_at ASC
            LIMIT 20
            """;

        try (Connection connection = DatabaseConfig.getConnection();
             PreparedStatement statement = connection.prepareStatement(selectSql);
             ResultSet rs = statement.executeQuery()) {

            while (rs.next()) {
                UUID referenceId = rs.getObject("reference_id", UUID.class);
                String sourceBankId = rs.getString("source_bank_id");
                String sourceIban = rs.getString("source_iban");
                String destinationBankId = rs.getString("destination_bank_id");
                String destinationIban = rs.getString("destination_iban");
                BigDecimal amount = rs.getBigDecimal("amount");
                String description = rs.getString("description");
                String status = rs.getString("status");
                int retryCount = rs.getInt("retry_count");

                try {
                    if ("DEBIT_PENDING".equals(status)) {
                        BankRemote sourceBank = getBankRemote(sourceBankId);
                        Transaction debitTx = sourceBank.getInterbankTransferStatus(
                                coordinatorKey, referenceId, "TRANSFER_OUT"
                        );

                        if (debitTx != null && "COMPLETED".equals(debitTx.getStatus())) {
                            updateTransferStatus(referenceId, "DEBITED", false);
                        } else if (retryCount >= MAX_RECOVERY_RETRIES) {
                            updateTransferStatus(referenceId, "FAILED", false);
                        } else {
                            updateTransferStatus(referenceId, "DEBIT_PENDING", true);
                        }

                    } else if ("DEBITED".equals(status)) {
                        if (retryCount >= MAX_RECOVERY_RETRIES) {
                            // Too many failed attempts to reach destination -> trigger refund
                            updateTransferStatus(referenceId, "CREDIT_FAILED", false);
                            continue;
                        }

                        BankRemote destinationBank = getBankRemote(destinationBankId);
                        TransactionResult creditResult = destinationBank.receiveInterbankTransfer(
                                coordinatorKey,
                                destinationIban,
                                sourceIban,
                                amount,
                                referenceId,
                                description
                        );

                        if (creditResult != null && creditResult.isSuccessful()) {
                            updateTransferStatus(referenceId, "COMPLETED", false);
                        } else if (creditResult != null) {
                            // Explicit rejection from destination bank
                            updateTransferStatus(referenceId, "CREDIT_FAILED", false);
                        } else {
                            updateTransferStatus(referenceId, "DEBITED", true);
                        }

                    } else if ("CREDIT_FAILED".equals(status)) {
                        BankRemote sourceBank = getBankRemote(sourceBankId);
                        TransactionResult reversalResult = sourceBank.reverseInterbankTransfer(
                                coordinatorKey,
                                referenceId,
                                "Reversal of failed interbank transfer"
                        );

                        if (reversalResult != null && reversalResult.isSuccessful()) {
                            updateTransferStatus(referenceId, "REVERSED", false);
                        } else {
                            updateTransferStatus(referenceId, "CREDIT_FAILED", true);
                        }
                    }

                } catch (RemoteException e) {
                    // Bank still offline: increment retry_count and try again on next cycle
                    updateTransferStatus(referenceId, status, true);
                }
            }

        } catch (Exception e) {
            System.err.println("[RecoveryWorker] Error during recovery cycle: " + e.getMessage());
        }
    }

    private void saveTransferState(
            UUID referenceId,
            UUID userId,
            String sourceBankId,
            UUID sourceAccountId,
            String sourceIban,
            String destinationBankId,
            String destinationIban,
            BigDecimal amount,
            String description,
            String status) throws RemoteException {

        String sql = """
            INSERT INTO interbank_transfers (
                reference_id, user_id, source_bank_id, source_account_id,
                source_iban, destination_bank_id, destination_iban,
                amount, description, status
            )
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

        try (Connection connection = DatabaseConfig.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setObject(1, referenceId);
            statement.setObject(2, userId);
            statement.setString(3, sourceBankId);
            statement.setObject(4, sourceAccountId);
            statement.setString(5, sourceIban);
            statement.setString(6, destinationBankId);
            statement.setString(7, destinationIban);
            statement.setBigDecimal(8, amount);
            statement.setString(9, description);
            statement.setString(10, status);

            statement.executeUpdate();

        } catch (SQLException e) {
            throw new RemoteException("Unable to initialize interbank transfer state.", e);
        }
    }

    private void updateTransferStatus(UUID referenceId, String newStatus, boolean incrementRetry) {
        String sql = incrementRetry
                ? """
                  UPDATE interbank_transfers
                  SET status = ?, retry_count = retry_count + 1, updated_at = CURRENT_TIMESTAMP
                  WHERE reference_id = ?
                  """
                : """
                  UPDATE interbank_transfers
                  SET status = ?, updated_at = CURRENT_TIMESTAMP
                  WHERE reference_id = ?
                  """;

        try (Connection connection = DatabaseConfig.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, newStatus);
            statement.setObject(2, referenceId);
            statement.executeUpdate();

        } catch (SQLException e) {
            System.err.println("[RecoveryWorker] Failed to update status for " + referenceId + ": " + e.getMessage());
        }
    }

    // Stores the information needed to contact a linked bank account
    private static class LinkedAccountConnection {

        private final UUID accountId;
        private final String bankId;
        private final String accessToken;

        private LinkedAccountConnection(UUID accountId, String bankId, String accessToken) {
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