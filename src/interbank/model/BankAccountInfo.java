package interbank.model;

import java.io.Serializable;
import java.sql.Timestamp;
import java.util.UUID;

/**
 * Data Transfer Object representing an external bank account returned
 * by a banking institution upon customer authentication.
 */
public class BankAccountInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private final UUID accountId;
    private final String owner;
    private final String iban;
    private final String currency;
    private final Timestamp openedAt;

    /**
     * Creates a new immutable bank account summary.
     *
     * @param accountId the unique identifier of the account at the bank
     * @param owner     the full name of the account holder
     * @param iban      the account's International Bank Account Number
     * @param currency  the three-letter ISO currency code (e.g., {@code "EUR"})
     * @param openedAt  the timestamp when the account was opened
     */
    public BankAccountInfo(UUID accountId, String owner, String iban, String currency, Timestamp openedAt) {
        this.accountId = accountId;
        this.owner = owner;
        this.iban = iban;
        this.currency = currency;
        this.openedAt = openedAt;
    }

    /** @return the unique identifier of the account at the bank */
    public UUID getAccountId() {
        return accountId;
    }

    /** @return the full name of the account holder */
    public String getOwner() {
        return owner;
    }

    /** @return the account's IBAN */
    public String getIban() {
        return iban;
    }

    /** @return the currency code */
    public String getCurrency() {
        return currency;
    }

    /** @return the timestamp when the account was opened */
    public Timestamp getOpenedAt() {
        return openedAt;
    }
}