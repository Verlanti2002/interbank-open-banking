
package interbank.model;

import java.io.Serializable;
import java.util.List;

// Represents the result of a successful bank integration
public class BankIntegrationResult implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String bankName;
    private final List<BankAccountInfo> accounts;

    public BankIntegrationResult(String bankName, List<BankAccountInfo> accounts) {

        this.bankName = bankName;
        this.accounts = accounts;
    }

    public String getBankName() {
        return bankName;
    }

    public List<BankAccountInfo> getAccounts() {
        return accounts;
    }
}
