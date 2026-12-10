
-- UniCredit demo data

-- Customers
INSERT INTO customers (
    customer_id, tax_id, first_name, last_name,
    birth_date, email, phone
)
VALUES
    (
        'd6b8481a-8305-5435-a107-540cf025bd2e',
        'RSSMRA90A01F257X', 'Mario', 'Rossi',
        '1990-01-01', 'mario.rossi@example.it', '+393331112233'
    ),
    (
        '676e20d2-9a99-5084-b1fd-1c7ac771d9cf',
        'BNCGLI92C41H501Z', 'Giulia', 'Bianchi',
        '1992-03-01', 'giulia.bianchi@example.it', '+393332223344'
    ),
    (
        '38c643ce-3163-5f6a-8c69-9980455bf79c',
        'VRDLCU88D15D612K', 'Luca', 'Verdi',
        '1988-04-15', 'luca.verdi@example.it', '+393333334455'
    );

-- Credentials
INSERT INTO credentials (
    customer_id, client_code, password_hash,
    password_salt, iterations
)
VALUES
    (
        'd6b8481a-8305-5435-a107-540cf025bd2e',
        '13463330',
        'b0c530c7b4cf547796e1638e97e39e924366b08ce6fc49c34e21f1c1876408f1',
        '251e96a1bafe57d40da90e21b4e48716',
        310000
    ),
    (
        '676e20d2-9a99-5084-b1fd-1c7ac771d9cf',
        '26561743',
        'e8688f608a02563cb2846d7c04bb56e4d00d4547b3b53878021ac79767ac5211',
        '833f070148d8d81768e10dddf1ef9c96',
        310000
    ),
    (
        '38c643ce-3163-5f6a-8c69-9980455bf79c',
        '84032045',
        'd41b7c44de4f7c77ee76fa3b4e484d287f625dc9402226fc86d85832b9ed2af7',
        '5933463ecc112bf9b2a00bb1487d972b',
        310000
    );

-- Bank accounts
INSERT INTO bank_accounts (
    account_id, customer_id, iban, currency, balance
)
VALUES
    (
        '2e3f03bd-f8f1-5bab-b5c9-69dc17d1b059',
        'd6b8481a-8305-5435-a107-540cf025bd2e',
        'IT16J0200866323001000000001',
        'EUR', 2450.50
    ),
    (
        '7b6fd5e4-720d-5d6d-9832-a0614a82d7f7',
        '676e20d2-9a99-5084-b1fd-1c7ac771d9cf',
        'IT90K0200866323001000000002',
        'EUR', 1820.00
    ),
    (
        'aa49a38a-3ae2-5e34-903b-0c1bc901ef5a',
        '38c643ce-3163-5f6a-8c69-9980455bf79c',
        'IT67L0200866323001000000003',
        'EUR', 760.00
    );

-- Transactions
INSERT INTO transactions (
    transaction_id, account_id, type, amount,
    currency, status, description, created_at
)
VALUES
-- Mario Rossi: 3000.00 - 549.50 = 2450.50
(
    '08ba02d0-6253-5e86-aa98-247c09505916',
    '2e3f03bd-f8f1-5bab-b5c9-69dc17d1b059',
    'DEPOSIT', 3000.00, 'EUR', 'COMPLETED',
    'Initial account funding', '2026-11-01 10:00:00'
),
(
    '9a160426-3828-50b7-bfc8-99e723bf22b0',
    '2e3f03bd-f8f1-5bab-b5c9-69dc17d1b059',
    'PAYMENT', 549.50, 'EUR', 'COMPLETED',
    'Utility bill payment', '2026-11-15 12:30:00'
),

-- Giulia Bianchi: 2000.00 - 180.00 = 1820.00
(
    '60693a9a-d60b-5c27-bffc-9ffb28dc2848',
    '7b6fd5e4-720d-5d6d-9832-a0614a82d7f7',
    'DEPOSIT', 2000.00, 'EUR', 'COMPLETED',
    'Initial account funding', '2026-11-02 09:00:00'
),
(
    '6b6004c1-326b-5b12-8243-fa6e88e61083',
    '7b6fd5e4-720d-5d6d-9832-a0614a82d7f7',
    'PAYMENT', 180.00, 'EUR', 'COMPLETED',
    'Online purchase', '2026-11-16 15:20:00'
),

-- Luca Verdi: 1000.00 - 240.00 = 760.00
(
    '96c26e4b-77fc-5e3d-91d7-e4a719fa68ef',
    'aa49a38a-3ae2-5e34-903b-0c1bc901ef5a',
    'DEPOSIT', 1000.00, 'EUR', 'COMPLETED',
    'Initial account funding', '2026-11-03 11:00:00'
),
(
    '2b49df23-d4a7-5f72-a285-1ce3043b6bac',
    'aa49a38a-3ae2-5e34-903b-0c1bc901ef5a',
    'WITHDRAWAL', 240.00, 'EUR', 'COMPLETED',
    'Cash withdrawal', '2026-11-17 16:00:00'
);
