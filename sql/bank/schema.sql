-- Bank database schema
-- Shared table structure used by every bank database (UniCredit, ISP, BPM).

-- Stores personal details of bank customers
CREATE TABLE customers (
    customer_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tax_id VARCHAR(16) NOT NULL UNIQUE,
    first_name VARCHAR(50) NOT NULL,
    last_name VARCHAR(50) NOT NULL,
    birth_date DATE NOT NULL,
    email VARCHAR(100) NOT NULL,
    phone VARCHAR(20),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Stores login credentials used by customers to link their bank to InterBank
CREATE TABLE credentials (
     customer_id UUID PRIMARY KEY,
     client_code VARCHAR(8) NOT NULL UNIQUE,
     password_hash VARCHAR(255) NOT NULL,
     password_salt VARCHAR(64) NOT NULL,
     iterations INTEGER NOT NULL,
     created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

-- Delete credentials automatically if the customer is removed
     CONSTRAINT fk_credentials_customer
         FOREIGN KEY (customer_id)
             REFERENCES customers(customer_id)
             ON DELETE CASCADE
);

-- Stores bank accounts and their current balance
CREATE TABLE bank_accounts (
    account_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id UUID NOT NULL UNIQUE,
    iban VARCHAR(34) NOT NULL UNIQUE,
    currency CHAR(3) NOT NULL DEFAULT 'EUR',
    balance NUMERIC(19,2) NOT NULL DEFAULT 0.00,
    opened_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    active BOOLEAN NOT NULL DEFAULT TRUE,

-- Prevent deleting a customer who still owns a bank account
    CONSTRAINT fk_accounts_customer
        FOREIGN KEY (customer_id)
            REFERENCES customers(customer_id)
            ON DELETE RESTRICT,

-- Ensure the account balance can never go below zero
    CONSTRAINT chk_account_balance
        CHECK (balance >= 0)
);

-- Stores all movements (deposits, withdrawals, transfers, reversals) for each account
CREATE TABLE transactions (
      transaction_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
      account_id UUID NOT NULL,
      type VARCHAR(20) NOT NULL,
      amount NUMERIC(19,2) NOT NULL,
      currency CHAR(3) NOT NULL DEFAULT 'EUR',
      status VARCHAR(20) NOT NULL DEFAULT 'COMPLETED',
      counterparty_iban VARCHAR(34),
      reference_id UUID,
      description VARCHAR(255),
      created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

-- Keep transaction history intact by blocking account deletion
      CONSTRAINT fk_transactions_account
          FOREIGN KEY (account_id)
              REFERENCES bank_accounts(account_id)
              ON DELETE RESTRICT,

-- Only allow strictly positive transaction amounts
      CONSTRAINT chk_transaction_amount
          CHECK (amount > 0),

-- Restrict transaction types to supported banking operations
      CONSTRAINT chk_transaction_type
          CHECK (type IN (
                          'DEPOSIT',
                          'WITHDRAWAL',
                          'TRANSFER_IN',
                          'TRANSFER_OUT',
                          'TRANSFER_REVERSAL',
                          'PAYMENT'
              )),

-- Restrict transaction statuses to valid lifecycle values
      CONSTRAINT chk_transaction_status
          CHECK (status IN (
                            'PENDING',
                            'COMPLETED',
                            'FAILED',
                            'REVERSED'
              ))
);

-- Speed up queries filtering accounts by customer or transactions by account and date
CREATE INDEX idx_accounts_customer ON bank_accounts(customer_id);
CREATE INDEX idx_transactions_account ON transactions(account_id);
CREATE INDEX idx_transactions_created_at ON transactions(created_at);

-- Enforce idempotency: block duplicate interbank operations with the same reference_id and type
CREATE UNIQUE INDEX uq_transactions_reference_type
    ON transactions(reference_id, type)
    WHERE reference_id IS NOT NULL;

-- Stores SHA-256 hashes of temporary access tokens issued to InterBank
CREATE TABLE bank_access_tokens (
    token_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id UUID NOT NULL,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMP NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    revoked_at TIMESTAMP,

-- Remove issued tokens if the customer is deleted
    CONSTRAINT fk_bank_access_tokens_customer
        FOREIGN KEY (customer_id)
            REFERENCES customers(customer_id)
            ON DELETE CASCADE
);

-- Speed up token lookups by customer and expiration checks
CREATE INDEX idx_bank_access_tokens_customer ON bank_access_tokens(customer_id);
CREATE INDEX idx_bank_access_tokens_expiration ON bank_access_tokens(expires_at);