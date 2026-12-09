package interbank.bank;

import interbank.config.DatabaseConfig;
import interbank.interfaces.BankRemote;

import java.rmi.RemoteException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

// Implements the remote operations exposed by a banking institution
public class BankRemoteImpl implements BankRemote {

    private final String bankId;
    private final String bankName;

    public BankRemoteImpl(String bankId, String bankName) {
        this.bankId = bankId;
        this.bankName = bankName;
    }

    // Checks whether the bank server is reachable
    @Override
    public String ping() throws RemoteException {
        return bankName + " server is running!";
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
            throw new RemoteException("Unable to retrieve bank account count.", e);
        }
    }
}