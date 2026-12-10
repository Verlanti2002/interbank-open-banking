
package interbank.model;

import java.io.Serializable;
import java.sql.Timestamp;
import java.util.UUID;

// Represents a bank account linked to an InterBank user
public class LinkedAccountInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private final UUID linkedAccountId;
    private final UUID connectionId;
    private final UUID externalAccountId;

    private final String bankId;
    private final String bankName;
    private final String iban;
    private final String currency;

    private final String owner;
    private final Timestamp openedAt;

    private final Timestamp tokenExpiresAt;

    public LinkedAccountInfo(
            UUID linkedAccountId,
            UUID connectionId,
            UUID externalAccountId,
            String bankId,
            String bankName,
            String iban,
            String currency,
            String owner,
            Timestamp openedAt,
            Timestamp tokenExpiresAt
    ) {
        this.linkedAccountId = linkedAccountId;
        this.connectionId = connectionId;
        this.externalAccountId = externalAccountId;
        this.bankId = bankId;
        this.bankName = bankName;
        this.iban = iban;
        this.currency = currency;
        this.owner = owner;
        this.openedAt = openedAt;
        this.tokenExpiresAt = tokenExpiresAt;
    }

    public UUID getLinkedAccountId() {
        return linkedAccountId;
    }

    public UUID getConnectionId() {
        return connectionId;
    }

    public UUID getExternalAccountId() {
        return externalAccountId;
    }

    public String getBankId() {
        return bankId;
    }

    public String getBankName() {
        return bankName;
    }

    public String getIban() {
        return iban;
    }

    public String getCurrency() {
        return currency;
    }

    public String getOwner() { return owner; }

    public Timestamp getOpenedAt() { return openedAt; }

    public Timestamp getTokenExpiresAt() {
        return tokenExpiresAt;
    }
}
