
-- InterBank database schema

-- Registered InterBank users
CREATE TABLE users (
    user_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email VARCHAR(50) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    password_salt VARCHAR(64) NOT NULL,
    iterations INTEGER NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Available banking institutions
CREATE TABLE banks (
    bank_id VARCHAR(30) PRIMARY KEY,
    bank_name VARCHAR(100) NOT NULL,
    bic VARCHAR(11) NOT NULL,
    abi VARCHAR(5) NOT NULL,
    cab VARCHAR(5) NOT NULL,
    country_code CHAR(2) NOT NULL,
    host VARCHAR(255) NOT NULL,
    rmi_port INTEGER NOT NULL,
    service_name VARCHAR(100) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,

    CONSTRAINT chk_banks_rmi_port
        CHECK (rmi_port BETWEEN 1 AND 65535)
);

-- Connections between InterBank users and banks
CREATE TABLE bank_connections (
      connection_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
      user_id UUID NOT NULL,
      bank_id VARCHAR(30) NOT NULL,
      encrypted_access_token TEXT NOT NULL,
      expires_at TIMESTAMP NOT NULL,
      created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
      revoked_at TIMESTAMP,

  CONSTRAINT fk_connections_user
      FOREIGN KEY (user_id)
          REFERENCES users(user_id)
          ON DELETE CASCADE,

  CONSTRAINT fk_connections_bank
      FOREIGN KEY (bank_id)
          REFERENCES banks(bank_id)
          ON DELETE RESTRICT
);

-- One active connection per user and bank
CREATE UNIQUE INDEX uq_active_bank_connection ON bank_connections(user_id, bank_id) WHERE revoked_at IS NULL;

-- Bank accounts linked to InterBank users
CREATE TABLE linked_accounts (
    linked_account_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    connection_id UUID NOT NULL,
    external_account_id UUID NOT NULL,
    iban VARCHAR(34) NOT NULL,
    currency CHAR(3) NOT NULL DEFAULT 'EUR',
    owner VARCHAR(50) NOT NULL,
    opened_at TIMESTAMP NOT NULL,
    linked_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

     CONSTRAINT fk_linked_accounts_connection
         FOREIGN KEY (connection_id)
             REFERENCES bank_connections(connection_id)
             ON DELETE CASCADE,

     CONSTRAINT uq_linked_external_account
         UNIQUE (connection_id, external_account_id),

     CONSTRAINT uq_linked_iban
         UNIQUE (connection_id, iban)
);

-- Useful indexes
CREATE INDEX idx_connections_user ON bank_connections(user_id);

CREATE INDEX idx_linked_accounts_connection ON linked_accounts(connection_id);

-- Tracks interbank transfer states for crash recovery and Saga orchestration
CREATE TABLE interbank_transfers (
     reference_id UUID PRIMARY KEY,
     user_id UUID NOT NULL,
     source_bank_id VARCHAR(30) NOT NULL,
     source_account_id UUID NOT NULL,
     source_iban VARCHAR(34) NOT NULL,
     destination_bank_id VARCHAR(30) NOT NULL,
     destination_iban VARCHAR(34) NOT NULL,
     amount NUMERIC(19,2) NOT NULL,
     description VARCHAR(255),
     status VARCHAR(20) NOT NULL,
     retry_count INTEGER NOT NULL DEFAULT 0,
     updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

     CONSTRAINT chk_interbank_transfer_status
         CHECK (status IN (
                           'DEBIT_PENDING',
                           'DEBITED',
                           'CREDIT_FAILED',
                           'COMPLETED',
                           'REVERSED',
                           'FAILED'
             ))
);

CREATE INDEX idx_interbank_transfers_status
    ON interbank_transfers(status)
    WHERE status IN ('DEBIT_PENDING', 'DEBITED', 'CREDIT_FAILED');