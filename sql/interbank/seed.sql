
-- InterBank demo data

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
