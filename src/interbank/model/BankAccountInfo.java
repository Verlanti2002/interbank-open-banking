
package interbank.model;

import java.io.Serializable;
import java.util.UUID;
import java.sql.Timestamp;

// Represents a bank account returned during authentication
public class BankAccountInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private final UUID accountId;
    private final String owner;
    private final String iban;
    private final String currency;
    private final Timestamp openedAt;

    public BankAccountInfo(UUID accountId, String owner, String iban, String currency, Timestamp openedAt) {

        this.accountId = accountId;
        this.owner = owner;
        this.iban = iban;
        this.currency = currency;
        this.openedAt = openedAt;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public String getOwner() { return owner; }

    public String getIban() {
        return iban;
    }

    public String getCurrency() {
        return currency;
    }

    public Timestamp getOpenedAt() { return openedAt; }
}
