package interbank.config;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Standalone diagnostic tool to verify that PostgreSQL is reachable
 * and that the configured environment variables point to the expected database and user.
 */
public class DatabaseConnectionTest {

    /**
     * Connects to the database using {@link DatabaseConfig#getConnection()} and prints
     * the active database name and user role.
     *
     * @param args command-line arguments (not used)
     */
    public static void main(String[] args) {

        System.out.println("Testing PostgreSQL connection...");

        // Try-with-resources ensures Connection, Statement, and ResultSet are closed automatically
        try (Connection connection = DatabaseConfig.getConnection();
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("SELECT current_database(), current_user")) {

            if (resultSet.next()) {
                String databaseName = resultSet.getString(1);
                String databaseUser = resultSet.getString(2);

                System.out.println("Connection successful!");
                System.out.println("Database: " + databaseName);
                System.out.println("User: " + databaseUser);
            }

        } catch (SQLException | IllegalStateException e) {
            System.err.println("Database connection failed!");
            System.err.println(e.getMessage());
            System.exit(1);
        }
    }
}