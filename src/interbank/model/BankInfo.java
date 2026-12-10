
package interbank.model;

import java.io.Serializable;

// Represents a bank available for integration
public class BankInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String bankId;
    private final String bankName;

    public BankInfo(String bankId, String bankName) {
        this.bankId = bankId;
        this.bankName = bankName;
    }

    public String getBankId() {
        return bankId;
    }

    public String getBankName() {
        return bankName;
    }
}
