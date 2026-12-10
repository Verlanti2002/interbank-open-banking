
package interbank.model;

import java.io.Serializable;
import java.math.BigDecimal;

// Represents the result of a banking operation
public class TransactionResult implements Serializable {

    private static final long serialVersionUID = 1L;

    private final boolean successful;
    private final String message;
    private final BigDecimal balance;
    private final Transaction transaction;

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

    public boolean isSuccessful() {
        return successful;
    }

    public String getMessage() {
        return message;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public Transaction getTransaction() {
        return transaction;
    }
}
