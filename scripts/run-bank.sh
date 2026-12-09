
#!/bin/bash

set -e

PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$PROJECT_ROOT"

# Checks the bank identifier
if [ "$#" -ne 1 ]; then
    echo "Usage: ./scripts/run-bank.sh <UNICREDIT|ISP|BPM>"
    exit 1
fi

# Loads environment variables
set -a
source .env
set +a

# Configures the selected banking institution
case "$1" in

    UNICREDIT)
        BANK_NAME="UniCredit"
        DB_NAME="unicredit_db"
        DB_USER="unicredit_app"
        DB_PASSWORD="$UNICREDIT_DB_PASSWORD"
        RMI_PORT=1101
        SERVICE_NAME="BankService_UNICREDIT"
        ;;

    ISP)
        BANK_NAME="Intesa Sanpaolo"
        DB_NAME="isp_db"
        DB_USER="isp_app"
        DB_PASSWORD="$ISP_DB_PASSWORD"
        RMI_PORT=1102
        SERVICE_NAME="BankService_ISP"
        ;;

    BPM)
        BANK_NAME="Banco BPM"
        DB_NAME="bpm_db"
        DB_USER="bpm_app"
        DB_PASSWORD="$BPM_DB_PASSWORD"
        RMI_PORT=1103
        SERVICE_NAME="BankService_BPM"
        ;;

    *)
        echo "Unknown bank: $1"
        echo "Available banks: UNICREDIT, ISP, BPM"
        exit 1
        ;;
esac

# Starts the selected banking institution server
exec env \
    DB_URL="jdbc:postgresql://127.0.0.1:5432/$DB_NAME" \
    DB_USER="$DB_USER" \
    DB_PASSWORD="$DB_PASSWORD" \
    java -cp "out:lib/postgresql.jar" \
    interbank.bank.BankServer \
    "$1" "$BANK_NAME" "$RMI_PORT" "$SERVICE_NAME"
