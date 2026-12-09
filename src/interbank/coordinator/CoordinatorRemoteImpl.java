
package interbank.coordinator;

import interbank.config.DatabaseConfig;
import interbank.interfaces.BankRemote;
import interbank.interfaces.CoordinatorRemote;
import interbank.security.PasswordHasher;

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

// Implements the remote operations exposed by the InterBank coordinator
public class CoordinatorRemoteImpl implements CoordinatorRemote {

    private static final int REGISTRY_PORT = 1099;

    @Override
    public String ping() throws RemoteException {
        return "InterBank coordinator is running!";
    }

    @Override
    public void registerUser(String username, String password) throws RemoteException {

        if (username == null || username.isBlank()) {
            throw new RemoteException("Username cannot be empty.");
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
                username,
                password_hash,
                password_salt,
                iterations
            )
            VALUES (?, ?, ?, ?, ?)
            """;

        try (Connection connection = DatabaseConfig.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setObject(1, UUID.randomUUID());
            statement.setString(2, username.trim());
            statement.setString(3, passwordHash);
            statement.setString(4, salt);
            statement.setInt(5, iterations);

            statement.executeUpdate();

        } catch (SQLException e) {
            if ("23505".equals(e.getSQLState())) {
                throw new RemoteException("Username already exists.");
            }

            throw new RemoteException("Unable to register user.", e);
        }
    }

    @Override
    public UUID loginUser(String username, String password) throws RemoteException {

        if (username == null || username.isBlank() || password == null) {
            throw new RemoteException("Invalid username or password.");
        }

        String sql = """
            SELECT user_id, password_hash, password_salt, iterations
            FROM users
            WHERE username = ?
            """;

        try (Connection connection = DatabaseConfig.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, username.trim());

            try (ResultSet result = statement.executeQuery()) {

                if (!result.next()) {
                    throw new RemoteException("Invalid username or password.");
                }

                UUID userId = result.getObject("user_id", UUID.class);
                String passwordHash = result.getString("password_hash");
                String passwordSalt = result.getString("password_salt");
                int iterations = result.getInt("iterations");

                boolean valid = PasswordHasher.verifyPassword(password, passwordSalt, passwordHash, iterations);

                if (!valid) {
                    throw new RemoteException("Invalid username or password.");
                }

                return userId;
            }

        } catch (SQLException | GeneralSecurityException e) {
            throw new RemoteException("Unable to authenticate user.", e);
        }
    }

    // Retrieves the identifiers of all enabled banking institutions
    @Override
    public List<String> getAvailableBanks() throws RemoteException {

        String sql = """
                SELECT bank_id
                FROM banks
                WHERE enabled = TRUE
                ORDER BY bank_id
                """;

        List<String> banks = new ArrayList<>();

        try (Connection connection = DatabaseConfig.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {

            while (resultSet.next()) {
                banks.add(resultSet.getString("bank_id"));
            }

        } catch (SQLException | IllegalStateException e) {
            throw new RemoteException(
                    "Unable to retrieve available banks.",
                    e
            );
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

            throw new RemoteException(
                    "Unable to contact banking institution: " + bankId,
                    e
            );
        }
    }

    // Temporary diagnostic operation
    @Override
    public int getBankAccountCount(String bankId) throws RemoteException {
        return getBankRemote(bankId).getBankAccountCount();
    }
}
