
-- Bank database schema
-- This schema is shared by all bank instances.

-- Bank customers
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

-- Customer authentication credentials
CREATE TABLE credentials (
    customer_id UUID PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    password_salt VARCHAR(64) NOT NULL,
    iterations INTEGER NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

     CONSTRAINT fk_credentials_customer
         FOREIGN KEY (customer_id)
             REFERENCES customers(customer_id)
         ON DELETE CASCADE
);

-- Bank accounts
CREATE TABLE bank_accounts (
   account_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
   customer_id UUID NOT NULL UNIQUE,
   iban VARCHAR(34) NOT NULL UNIQUE,
   currency CHAR(3) NOT NULL DEFAULT 'EUR',
   balance NUMERIC(19,2) NOT NULL DEFAULT 0.00,
   opened_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
   active BOOLEAN NOT NULL DEFAULT TRUE,

   CONSTRAINT fk_accounts_customer
       FOREIGN KEY (customer_id)
           REFERENCES customers(customer_id)
           ON DELETE RESTRICT,

   CONSTRAINT chk_account_balance
       CHECK (balance >= 0)
);

-- Account transactions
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

    CONSTRAINT fk_transactions_account
        FOREIGN KEY (account_id)
            REFERENCES bank_accounts(account_id)
            ON DELETE RESTRICT,

    CONSTRAINT chk_transaction_amount
        CHECK (amount > 0),

    CONSTRAINT chk_transaction_type
        CHECK (type IN (
                      'DEPOSIT',
                      'WITHDRAWAL',
                      'TRANSFER_IN',
                      'TRANSFER_OUT',
                      'PAYMENT'
        )),

    CONSTRAINT chk_transaction_status
        CHECK (status IN (
                        'PENDING',
                        'COMPLETED',
                        'FAILED',
                        'REVERSED'
        ))
);

-- Useful indexes
CREATE INDEX idx_accounts_customer ON bank_accounts(customer_id);

CREATE INDEX idx_transactions_account ON transactions(account_id);

CREATE INDEX idx_transactions_created_at ON transactions(created_at);
