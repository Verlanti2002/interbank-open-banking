-- Monte dei Paschi di Siena (MPS) demo data

INSERT INTO customers (
    customer_id, tax_id, first_name, last_name,
    birth_date, email, phone
)
VALUES
    (
        'c359a131-dfa4-4500-94a1-c415a34151a1',
        'RVAFNC01L16G144B', 'Francesco', 'Riva',
        '2001-07-16', 'francesco.riva@example.it', '+393415453112'
    ),
    (
        'a5b6c8d1-e631-4120-a121-f1ca5b3da115',
        'PRGEDO90H18B141U', 'Edoardo', 'Perego',
        '1990-03-11', 'edoardo.perego@example.it', '+393534510412'
    ),
    (
        'a2a133a6-4e55-420a-8400-7742a5b5ac1b',
        'SAASME02A52G189A', 'Simone', 'Sala',
        '2002-08-02', 'simone.sala@example.it', '+393354140125'
    );

INSERT INTO credentials (
    customer_id, client_code, password_hash,
    password_salt, iterations
)
VALUES
    (
        'c359a131-dfa4-4500-94a1-c415a34151a1',
        '24510300',
        'f4ed1f6f23702e5a7532ad70ddeda4a1d5c39788b0cb980c2d10db026c90b683',
        'e971775beebe7468d8255c1507f0f40a',
        310000
    ),
    (
        'a5b6c8d1-e631-4120-a121-f1ca5b3da115',
        '27518303',
        '261f7bf25b41034490bde98742c27ba8fca11493aa38aad32575f47084721d8f',
        '5b95e615711df1e5d05b47bc772c37cc',
        310000
    ),
    (
        'a2a133a6-4e55-420a-8400-7742a5b5ac1b',
        '78686453',
        '18919b22adb771cde81e79d3bc493272b442e81cd58c22d816208f9a1e83694a',
        'cc0aa6a0cbea3b71ee4fdc4ba1a54f12',
        310000
    );

INSERT INTO bank_accounts (
    account_id, customer_id, iban, currency, balance
)
VALUES
    (
        'd4e8f902-1b3c-47d9-9e2a-8f01b2c3d4e5',
        'c359a131-dfa4-4500-94a1-c415a34151a1',
        'IT81S0103066320000000000001',
        'EUR', 2450.50
    ),
    (
        '7f19c2a4-6d8e-43b1-b509-2c4e6a8d0f12',
        'a5b6c8d1-e631-4120-a121-f1ca5b3da115',
        'IT58T0103066320000000000002',
        'EUR', 1820.00
    ),
    (
        '9b3d5e7f-2a4c-48e0-a613-5d7f9b1c3e24',
        'a2a133a6-4e55-420a-8400-7742a5b5ac1b',
        'IT35U0103066320000000000003',
        'EUR', 760.00
    );