package interbank.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.UUID;

/**
 * Data Transfer Object representing a single ledger movement on a bank account
 * (such as a deposit, withdrawal, intra-bank transfer, interbank transfer, or reversal).
 */
public class Transaction implements Serializable {

    private static final long serialVersionUID = 1L;

    private final UUID transactionId;
    private final UUID accountId;
    private final String type;
    private final BigDecimal amount;
    private final String currency;
    private final String status;
    private final String counterpartyIban;
    private final UUID referenceId;
    private final String description;
    private final Timestamp createdAt;

    /**
     * Creates an immutable transaction record.
     *
     * @param transactionId    the unique identifier of the transaction
     * @param accountId        the identifier of the account affected by this transaction
     * @param type             the movement type (e.g., {@code DEPOSIT}, {@code TRANSFER_OUT})
     * @param amount           the positive transaction amount
     * @param currency         the three-letter currency code
     * @param status           the lifecycle status (e.g., {@code COMPLETED}, {@code REVERSED})
     * @param counterpartyIban the other party's IBAN for transfers, or {@code null} otherwise
     * @param referenceId      the shared reference ID linking transfer legs, or {@code null}
     * @param description      optional human-readable payment description
     * @param createdAt        the timestamp when the transaction was recorded
     */
    public Transaction(
            UUID transactionId,
            UUID accountId,
            String type,
            BigDecimal amount,
            String currency,
            String status,
            String counterpartyIban,
            UUID referenceId,
            String description,
            Timestamp createdAt
    ) {
        this.transactionId = transactionId;
        this.accountId = accountId;
        this.type = type;
        this.amount = amount;
        this.currency = currency;
        this.status = status;
        this.counterpartyIban = counterpartyIban;
        this.referenceId = referenceId;
        this.description = description;
        this.createdAt = createdAt;
    }

    /** @return the unique transaction ID */
    public UUID getTransactionId() {
        return transactionId;
    }

    /** @return the affected bank account ID */
    public UUID getAccountId() {
        return accountId;
    }

    /** @return the transaction type */
    public String getType() {
        return type;
    }

    /** @return the positive monetary amount */
    public BigDecimal getAmount() {
        return amount;
    }

    /** @return the three-letter currency code */
    public String getCurrency() {
        return currency;
    }

    /** @return the transaction status */
    public String getStatus() {
        return status;
    }

    /** @return the counterparty IBAN, or {@code null} if not applicable */
    public String getCounterpartyIban() {
        return counterpartyIban;
    }

    /** @return the shared transfer reference ID, or {@code null} if not applicable */
    public UUID getReferenceId() {
        return referenceId;
    }

    /** @return the optional payment description */
    public String getDescription() {
        return description;
    }

    /** @return the creation timestamp */
    public Timestamp getCreatedAt() {
        return createdAt;
    }
}