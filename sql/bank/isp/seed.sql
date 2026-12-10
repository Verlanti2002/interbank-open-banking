
-- ISP demo data

INSERT INTO customers (
    customer_id, tax_id, first_name, last_name,
    birth_date, email, phone
)
VALUES
    (
        '8eade886-acb8-510b-a9ed-ca44584d67ac',
        'RSSMRA90A01F257X', 'Mario', 'Rossi',
        '1990-01-01', 'mario.rossi@example.it', '+393331112233'
    ),
    (
        '91973e6d-a7f2-5c9a-a29e-20ba0a983a1f',
        'FRISME98F17I310B', 'Simone', 'Ferrari',
        '1998-08-17', 'simone.ferrari@example.it', '+393291612150'
    ),
    (
        '4933b32d-9763-53f5-b0e1-fa4036476da4',
        'VZZANR88R19D144U', 'Andrea', 'Vezzani',
        '1970-01-19', 'andrea.vezzani@example.it', '+393012303468'
    );

INSERT INTO credentials (
    customer_id, client_code, password_hash,
    password_salt, iterations
)
VALUES
    (
        '8eade886-acb8-510b-a9ed-ca44584d67ac',
        '25535200',
        '81973842005cf1ca0869a4c2419067dda9cee03fcddaf991d6f99ce572e53bba',
        '0b0e4bd0dccbb991286cffb229d214d8',
        310000
    ),
    (
        '91973e6d-a7f2-5c9a-a29e-20ba0a983a1f',
        '12325341',
        '4923d5b072d21affd2928e8ea026a7be2b8b1f41040ceb38b570405f4b6ebec3',
        '98210791e428b6b7ff7a668295b4bfcb',
        310000
    ),
    (
        '4933b32d-9763-53f5-b0e1-fa4036476da4',
        '32523210',
        'c788d458a15bfaba4177e5dd2c846a863d8a4a839c3e61b1d795f0c71d84962d',
        '49149856ea94a006411808516d1a97f7',
        310000
    );

INSERT INTO bank_accounts (
    account_id, customer_id, iban, currency, balance
)
VALUES
    (
        '80399274-e098-54ee-a13b-1ea100240913',
        '8eade886-acb8-510b-a9ed-ca44584d67ac',
        'IT72X0306966323002000000001',
        'EUR', 2450.50
    ),
    (
        '28c70153-be7c-56fd-9e20-c97ecfd7de98',
        '91973e6d-a7f2-5c9a-a29e-20ba0a983a1f',
        'IT49Y0306966323002000000002',
        'EUR', 1820.00
    ),
    (
        '0a2b9f9c-7330-51b2-b543-aaeda364dee1',
        '4933b32d-9763-53f5-b0e1-fa4036476da4',
        'IT26Z0306966323002000000003',
        'EUR', 760.00
    );

INSERT INTO transactions (
    transaction_id, account_id, type, amount,
    currency, status, description, created_at
)
VALUES
    (
        'd2ac348c-f718-5d07-9138-3d2f4b9dffae',
        '80399274-e098-54ee-a13b-1ea100240913',
        'DEPOSIT', 3000.00, 'EUR', 'COMPLETED',
        'Initial account funding', '2026-11-01 10:00:00'
    ),
    (
        '45980b3f-28f9-570e-8b2c-90becb912a90',
        '80399274-e098-54ee-a13b-1ea100240913',
        'PAYMENT', 549.50, 'EUR', 'COMPLETED',
        'Utility bill payment', '2026-11-15 12:30:00'
    ),
    (
        '8618564f-ba00-588f-a03d-b7596036e103',
        '28c70153-be7c-56fd-9e20-c97ecfd7de98',
        'DEPOSIT', 2000.00, 'EUR', 'COMPLETED',
        'Initial account funding', '2026-11-02 09:00:00'
    ),
    (
        '1a48b8ab-1824-5bfb-81ed-825c6aaca8c1',
        '28c70153-be7c-56fd-9e20-c97ecfd7de98',
        'PAYMENT', 180.00, 'EUR', 'COMPLETED',
        'Online purchase', '2026-11-16 15:20:00'
    ),
    (
        '09741978-0a32-58f2-a11a-a6e9937907f8',
        '0a2b9f9c-7330-51b2-b543-aaeda364dee1',
        'DEPOSIT', 1000.00, 'EUR', 'COMPLETED',
        'Initial account funding', '2026-11-03 11:00:00'
    ),
    (
        'a8132d26-0c21-5edb-b6ff-807c2e75ed5d',
        '0a2b9f9c-7330-51b2-b543-aaeda364dee1',
        'WITHDRAWAL', 240.00, 'EUR', 'COMPLETED',
        'Cash withdrawal', '2026-11-17 16:00:00'
    );
