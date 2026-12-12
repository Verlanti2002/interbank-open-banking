package interbank.model;

import java.io.Serializable;
import java.sql.Timestamp;
import java.util.UUID;

/**
 * Data Transfer Object representing an external bank account linked to
 * an InterBank user, including connection status and token expiration metadata.
 */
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

    /**
     * Creates a new linked account view for the client.
     *
     * @param linkedAccountId   the internal InterBank identifier for this linked account
     * @param connectionId      the identifier of the parent bank connection
     * @param externalAccountId the account identifier on the external bank server
     * @param bankId            the unique identifier of the bank
     * @param bankName          the display name of the bank
     * @param iban              the account's IBAN
     * @param currency          the account's currency code
     * @param owner             the account holder's full name
     * @param openedAt          the timestamp when the account was opened
     * @param tokenExpiresAt    the expiration timestamp of the underlying bank access token
     */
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

    /** @return the internal InterBank linked account ID */
    public UUID getLinkedAccountId() {
        return linkedAccountId;
    }

    /** @return the parent bank connection ID */
    public UUID getConnectionId() {
        return connectionId;
    }

    /** @return the external bank account ID */
    public UUID getExternalAccountId() {
        return externalAccountId;
    }

    /** @return the unique bank identifier */
    public String getBankId() {
        return bankId;
    }

    /** @return the display name of the bank */
    public String getBankName() {
        return bankName;
    }

    /** @return the account's IBAN */
    public String getIban() {
        return iban;
    }

    /** @return the three-letter currency code */
    public String getCurrency() {
        return currency;
    }

    /** @return the account holder's full name */
    public String getOwner() {
        return owner;
    }

    /** @return the timestamp when the account was opened */
    public Timestamp getOpenedAt() {
        return openedAt;
    }

    /** @return the expiration timestamp of the bank access token */
    public Timestamp getTokenExpiresAt() {
        return tokenExpiresAt;
    }
}