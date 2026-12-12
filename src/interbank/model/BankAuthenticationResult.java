package interbank.model;

import java.io.Serializable;
import java.sql.Timestamp;
import java.util.List;

/**
 * Data Transfer Object returned by a bank server after verifying customer credentials.
 * Contains the temporary access token and the customer's active bank accounts.
 */
public class BankAuthenticationResult implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String accessToken;
    private final Timestamp expiresAt;
    private final List<BankAccountInfo> accounts;

    /**
     * Creates a new bank authentication result.
     *
     * @param accessToken the temporary token issued by the bank
     * @param expiresAt   the timestamp when the access token expires
     * @param accounts    the list of active accounts belonging to the customer
     */
    public BankAuthenticationResult(
            String accessToken,
            Timestamp expiresAt,
            List<BankAccountInfo> accounts) {

        this.accessToken = accessToken;
        this.expiresAt = expiresAt;
        this.accounts = accounts;
    }

    /** @return the plain-text temporary access token */
    public String getAccessToken() {
        return accessToken;
    }

    /** @return the token expiration timestamp */
    public Timestamp getExpiresAt() {
        return expiresAt;
    }

    /** @return the list of active bank accounts */
    public List<BankAccountInfo> getAccounts() {
        return accounts;
    }
}