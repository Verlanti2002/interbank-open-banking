
-- InterBank demo data

-- Demo InterBank user
INSERT INTO users (
    user_id,
    username,
    password_hash,
    password_salt,
    iterations
)
VALUES (
       'a1000000-0000-4000-8000-000000000001',
       'fferrari',
       'ad89a49231e2a2a6ee4a0e9d1b0cecb7ee906e7ac738ac4e7720b43d05fc747c',
       '7baae6470330a61759fcafdd4805f6ea',
       310000
       );

-- Available banks
INSERT INTO banks (
    bank_id,
    bank_name,
    bic,
    abi,
    cab,
    country_code,
    host,
    rmi_port,
    service_name
)
VALUES (
        'UNICREDIT',
        'UniCredit',
        'UNCRITMMXXX',
        '02008',
        '66323',
        'IT',
        'localhost',
        1101,
        'BankService_UNICREDIT'
    ),
    (
        'ISP',
        'Intesa Sanpaolo',
        'BCITITMMXXX',
        '03069',
        '66323',
        'IT',
        'localhost',
        1102,
        'BankService_ISP'
    ),
    (
        'BPM',
        'Banco BPM',
        'BAPPIT21XXX',
        '05034',
        '66320',
        'IT',
        'localhost',
        1103,
        'BankService_BPM'
    );
