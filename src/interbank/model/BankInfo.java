package interbank.model;

import java.io.Serializable;

/**
 * Data Transfer Object representing a banking institution available
 * for integration on the InterBank platform.
 */
public class BankInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String bankId;
    private final String bankName;

    /**
     * Creates a new bank summary.
     *
     * @param bankId   the unique bank code (e.g., {@code "UNICREDIT"})
     * @param bankName the human-readable bank name (e.g., {@code "UniCredit"})
     */
    public BankInfo(String bankId, String bankName) {
        this.bankId = bankId;
        this.bankName = bankName;
    }

    /** @return the unique bank identifier */
    public String getBankId() {
        return bankId;
    }

    /** @return the display name of the bank */
    public String getBankName() {
        return bankName;
    }
}