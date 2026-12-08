
package interbank.config;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

// Provides database connections using environment variables
public final class DatabaseConfig {

    private DatabaseConfig() {
        // Utility class
    }

    // Establishes a connection to the configured PostgreSQL database
    public static Connection getConnection() throws SQLException {

        String databaseUrl = getRequiredEnvironmentVariable("DB_URL");
        String databaseUser = getRequiredEnvironmentVariable("DB_USER");
        String databasePassword = getRequiredEnvironmentVariable("DB_PASSWORD");

        return DriverManager.getConnection(
                databaseUrl,
                databaseUser,
                databasePassword
        );
    }

    // Retrieves a required environment variable
    private static String getRequiredEnvironmentVariable(String name) {

        String value = System.getenv(name);

        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing required environment variable: " + name);
        }

        return value;
    }
}
