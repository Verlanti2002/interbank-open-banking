
package interbank.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.UUID;

// Represents a bank transaction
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

    public UUID getTransactionId() {
        return transactionId;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public String getType() {
        return type;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public String getStatus() {
        return status;
    }

    public String getCounterpartyIban() {
        return counterpartyIban;
    }

    public UUID getReferenceId() {
        return referenceId;
    }

    public String getDescription() {
        return description;
    }

    public Timestamp getCreatedAt() {
        return createdAt;
    }
}
