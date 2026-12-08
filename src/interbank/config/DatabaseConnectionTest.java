
package interbank.config;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

// Tests the connection to the configured PostgreSQL database
public class DatabaseConnectionTest {

    public static void main(String[] args) {

        System.out.println("Testing PostgreSQL connection...");

        try (Connection connection = DatabaseConfig.getConnection();
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery(
                     "SELECT current_database(), current_user"
             )) {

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
