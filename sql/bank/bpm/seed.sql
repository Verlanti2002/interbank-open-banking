
-- Banco BPM demo data

INSERT INTO customers (
    customer_id, tax_id, first_name, last_name,
    birth_date, email, phone
)
VALUES
    (
        'd387b960-eed7-5300-87c2-f681d45785e3',
        'RMNANN99R05E187X', 'Anna', 'Romano',
        '1999-05-18', 'anna.romano@example.it', '+393662520215'
    ),
    (
        'b1e2c5dd-b950-5643-b316-f3eb2a8fc319',
        'ESTMTT94C19G341T', 'Mattia', 'Esposito',
        '1994-01-09', 'mattia.esposito@example.it', '+393322022351'
    ),
    (
        '1cd331d4-1a87-549d-8494-7175f2c8ec1c',
        'RCCRCO88D15D612K', 'Riccardo', 'Ricci',
        '1988-04-15', 'riccardo.ricci@example.it', '+393969211645'
    );

INSERT INTO credentials (
    customer_id, client_code, password_hash,
    password_salt, iterations
)
VALUES
    (
        'd387b960-eed7-5300-87c2-f681d45785e3',
        '45456783',
        'f4ed1f6f23702e5a7532ad70ddeda4a1d5c39788b0cb980c2d10db026c90b683',
        'e971775beebe7468d8255c1507f0f40a',
        310000
    ),
    (
        'b1e2c5dd-b950-5643-b316-f3eb2a8fc319',
        '78834540',
        '261f7bf25b41034490bde98742c27ba8fca11493aa38aad32575f47084721d8f',
        '5b95e615711df1e5d05b47bc772c37cc',
        310000
    ),
    (
        '1cd331d4-1a87-549d-8494-7175f2c8ec1c',
        '10025345',
        '18919b22adb771cde81e79d3bc493272b442e81cd58c22d816208f9a1e83694a',
        'cc0aa6a0cbea3b71ee4fdc4ba1a54f12',
        310000
    );

INSERT INTO bank_accounts (
    account_id, customer_id, iban, currency, balance
)
VALUES
    (
        'c48d7cad-6b70-50b5-aff6-3f0b9f735698',
        'd387b960-eed7-5300-87c2-f681d45785e3',
        'IT02J0503466320003000000001',
        'EUR', 2450.50
    ),
    (
        '90ef91e6-789a-5e60-8060-bd00444ad545',
        'b1e2c5dd-b950-5643-b316-f3eb2a8fc319',
        'IT53L0503466320003000000003',
        'EUR', 1820.00
    ),
    (
        'f20dd1f3-f46f-5f71-9dce-e010431ece31',
        '1cd331d4-1a87-549d-8494-7175f2c8ec1c',
        'IT09X0000300003003000000003',
        'EUR', 760.00
    );

INSERT INTO transactions (
    transaction_id, account_id, type, amount,
    currency, status, description, created_at
)
VALUES
    (
        'a7ab3384-f28b-5682-9b05-f2e2a72f2ebc',
        'c48d7cad-6b70-50b5-aff6-3f0b9f735698',
        'DEPOSIT', 3000.00, 'EUR', 'COMPLETED',
        'Initial account funding', '2026-11-01 10:00:00'
    ),
    (
        '742698ed-ccf5-5db5-8dc1-11d5ddec119c',
        'c48d7cad-6b70-50b5-aff6-3f0b9f735698',
        'PAYMENT', 549.50, 'EUR', 'COMPLETED',
        'Utility bill payment', '2026-11-15 12:30:00'
    ),
    (
        '426e7008-125c-5c1f-9ba6-08431db3c353',
        '90ef91e6-789a-5e60-8060-bd00444ad545',
        'DEPOSIT', 2000.00, 'EUR', 'COMPLETED',
        'Initial account funding', '2026-11-02 09:00:00'
    ),
    (
        'b2838ee0-ff48-540c-be68-dd0e0c52cf46',
        '90ef91e6-789a-5e60-8060-bd00444ad545',
        'PAYMENT', 180.00, 'EUR', 'COMPLETED',
        'Online purchase', '2026-11-16 15:20:00'
    ),
    (
        '2bdbab45-f0b7-5c26-8f01-791d480cb675',
        'f20dd1f3-f46f-5f71-9dce-e010431ece31',
        'DEPOSIT', 1000.00, 'EUR', 'COMPLETED',
        'Initial account funding', '2026-11-03 11:00:00'
    ),
    (
        '7a0f3eef-53ec-51d3-af43-d9febc5944c3',
        'f20dd1f3-f46f-5f71-9dce-e010431ece31',
        'WITHDRAWAL', 240.00, 'EUR', 'COMPLETED',
        'Cash withdrawal', '2026-11-17 16:00:00'
    );
