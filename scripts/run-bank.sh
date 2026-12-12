#!/bin/bash

# Stop the script immediately if any command fails
set -e

# Move to the project root folder regardless of where the script is called from
PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$PROJECT_ROOT"

# Make sure the user passed exactly one bank identifier
if [ "$#" -ne 1 ]; then
    echo "Usage: ./scripts/run-bank.sh <UNICREDIT|ISP|BPM>"
    exit 1
fi

# Load database passwords and secret keys from the .env file
set -a
source .env
set +a

# Set database credentials and RMI settings based on the chosen bank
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

    MPS)
        BANK_NAME="Monte dei Paschi di Siena"
        DB_NAME="mps_db"
        DB_USER="mps_app"
        DB_PASSWORD="$MPS_DB_PASSWORD"
        RMI_PORT=1104
        SERVICE_NAME="BankService_MPS"
            ;;

    *)
        echo "Unknown bank: $1"
        echo "Available banks: UNICREDIT, ISP, BPM, MPS"
        exit 1
        ;;
esac

# Pass database connection details as environment variables and start the Java bank server
exec env \
    DB_URL="jdbc:postgresql://127.0.0.1:5432/$DB_NAME" \
    DB_USER="$DB_USER" \
    DB_PASSWORD="$DB_PASSWORD" \
    java -cp "out:lib/postgresql.jar" \
    interbank.bank.BankServer \
    "$1" "$BANK_NAME" "$RMI_PORT" "$SERVICE_NAME"