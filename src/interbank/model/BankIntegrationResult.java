package interbank.model;

import java.io.Serializable;
import java.util.List;

/**
 * Data Transfer Object returned to the client after successfully linking
 * an external bank to a user's InterBank account.
 */
public class BankIntegrationResult implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String bankName;
    private final List<BankAccountInfo> accounts;

    /**
     * Creates a new bank integration result.
     *
     * @param bankName the display name of the connected bank
     * @param accounts the list of bank accounts linked during integration
     */
    public BankIntegrationResult(String bankName, List<BankAccountInfo> accounts) {
        this.bankName = bankName;
        this.accounts = accounts;
    }

    /** @return the display name of the connected bank */
    public String getBankName() {
        return bankName;
    }

    /** @return the list of newly linked bank accounts */
    public List<BankAccountInfo> getAccounts() {
        return accounts;
    }
}