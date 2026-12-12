package interbank.model;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * Data Transfer Object representing the outcome of a banking operation
 * (deposit, withdrawal, or transfer), including the resulting account balance
 * and receipt details when available.
 */
public class TransactionResult implements Serializable {

    private static final long serialVersionUID = 1L;

    private final boolean successful;
    private final String message;
    private final BigDecimal balance;
    private final Transaction transaction;

    /**
     * Creates a new transaction outcome wrapper.
     *
     * @param successful  {@code true} if the operation succeeded, {@code false} otherwise
     * @param message     a human-readable status or error message
     * @param balance     the updated account balance, or {@code null} if unavailable
     * @param transaction the recorded {@link Transaction}, or {@code null} if none was created
     */
    public TransactionResult(
            boolean successful,
            String message,
            BigDecimal balance,
            Transaction transaction
    ) {
        this.successful = successful;
        this.message = message;
        this.balance = balance;
        this.transaction = transaction;
    }

    /** @return {@code true} if the operation succeeded */
    public boolean isSuccessful() {
        return successful;
    }

    /** @return the status or error message */
    public String getMessage() {
        return message;
    }

    /** @return the updated account balance, or {@code null} if unavailable */
    public BigDecimal getBalance() {
        return balance;
    }

    /** @return the recorded transaction details, or {@code null} if none was created */
    public Transaction getTransaction() {
        return transaction;
    }
}