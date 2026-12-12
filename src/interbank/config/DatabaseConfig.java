package interbank.config;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Utility class that provides JDBC connections to PostgreSQL.
 * <p>
 * Connection parameters ({@code DB_URL}, {@code DB_USER}, {@code DB_PASSWORD}) are read
 * from environment variables so each server process (Coordinator or individual Bank)
 * connects to its own isolated database without hardcoded credentials.
 */
public final class DatabaseConfig {

    /**
     * Private constructor to prevent instantiation of this utility class.
     */
    private DatabaseConfig() {
        // Utility class
    }

    /**
     * Opens and returns a new PostgreSQL database connection using environment variables.
     *
     * @return an active JDBC {@link Connection}
     * @throws SQLException          if a database access error occurs
     * @throws IllegalStateException if any required environment variable is missing or blank
     */
    public static Connection getConnection() throws SQLException {

        // Read connection details passed by the startup script
        String databaseUrl = getRequiredEnvironmentVariable("DB_URL");
        String databaseUser = getRequiredEnvironmentVariable("DB_USER");
        String databasePassword = getRequiredEnvironmentVariable("DB_PASSWORD");

        return DriverManager.getConnection(
                databaseUrl,
                databaseUser,
                databasePassword
        );
    }

    /**
     * Reads a mandatory environment variable and fails fast if it is not set.
     *
     * @param name the name of the environment variable
     * @return the non-blank value of the environment variable
     * @throws IllegalStateException if the variable is null or empty
     */
    private static String getRequiredEnvironmentVariable(String name) {

        String value = System.getenv(name);

        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing required environment variable: " + name);
        }

        return value;
    }
}