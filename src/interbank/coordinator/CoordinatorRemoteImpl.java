
package interbank.coordinator;

import interbank.config.DatabaseConfig;
import interbank.interfaces.CoordinatorRemote;

import java.rmi.RemoteException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

// Implements the remote operations exposed by the InterBank coordinator
public class CoordinatorRemoteImpl implements CoordinatorRemote {

    private static final long serialVersionUID = 1L;

    // Checks whether the coordinator is reachable
    @Override
    public String ping() throws RemoteException {
        return "InterBank coordinator is running!";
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
            throw new RemoteException("Unable to retrieve available banks.", e);
        }

        return banks;
    }
}
