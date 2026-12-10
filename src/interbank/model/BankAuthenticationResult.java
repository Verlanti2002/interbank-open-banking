
package interbank.model;

import java.io.Serializable;
import java.sql.Timestamp;
import java.util.List;

// Represents the result of a successful bank authentication
public class BankAuthenticationResult implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String accessToken;
    private final Timestamp expiresAt;
    private final List<BankAccountInfo> accounts;

    public BankAuthenticationResult(
            String accessToken,
            Timestamp expiresAt,
            List<BankAccountInfo> accounts) {

        this.accessToken = accessToken;
        this.expiresAt = expiresAt;
        this.accounts = accounts;
    }

    public String getAccessToken() {
        return accessToken;
    }

    public Timestamp getExpiresAt() {
        return expiresAt;
    }

    public List<BankAccountInfo> getAccounts() {
        return accounts;
    }
}
