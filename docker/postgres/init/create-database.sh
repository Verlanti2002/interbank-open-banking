
#!/bin/bash

set -e

echo "Creating InterBank databases and application users"

psql \
    -v ON_ERROR_STOP=1 \
    --username "$POSTGRES_USER" \
    --dbname postgres \
    -v interbank_password="$INTERBANK_DB_PASSWORD" \
    -v unicredit_password="$UNICREDIT_DB_PASSWORD" \
    -v isp_password="$ISP_DB_PASSWORD" \
    -v bpm_password="$BPM_DB_PASSWORD" <<'SQL'

CREATE ROLE interbank_app
    LOGIN PASSWORD :'interbank_password';

CREATE ROLE unicredit_app
    LOGIN PASSWORD :'unicredit_password';

CREATE ROLE isp_app
    LOGIN PASSWORD :'isp_password';

CREATE ROLE bpm_app
    LOGIN PASSWORD :'bpm_password';

CREATE DATABASE interbank_db OWNER interbank_app;
CREATE DATABASE unicredit_db OWNER unicredit_app;
CREATE DATABASE isp_db OWNER isp_app;
CREATE DATABASE bpm_db OWNER bpm_app;

SQL

echo "Database and user creation completed."

echo "Initializing InterBank schema..."
psql -v ON_ERROR_STOP=1 \
    --username interbank_app \
    --dbname interbank_db \
    -f /sql/interbank/schema.sql

echo "Initializing InterBank demo data..."
psql -v ON_ERROR_STOP=1 \
    --username interbank_app \
    --dbname interbank_db \
    -f /sql/interbank/seed.sql

echo "Initializing bank schemas and demo data..."

for bank in unicredit isp bpm; do

    case "$bank" in
        unicredit) db_user="unicredit_app" ;;
        isp)       db_user="isp_app" ;;
        bpm)       db_user="bpm_app" ;;
    esac

    echo "Initializing $bank schema..."

    psql -v ON_ERROR_STOP=1 \
        --username "$db_user" \
        --dbname "${bank}_db" \
        -f /sql/bank/schema.sql

    echo "Initializing $bank demo data..."

    psql -v ON_ERROR_STOP=1 \
        --username "$db_user" \
        --dbname "${bank}_db" \
        -f "/sql/bank/$bank/seed.sql"

done

echo "All databases initialized successfully."
