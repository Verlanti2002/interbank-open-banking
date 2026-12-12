#!/bin/bash

# Stop the script immediately if any command fails
set -e

echo "Creating InterBank databases and application users"

# Connect as admin user and pass application passwords safely as SQL variables
psql \
    -v ON_ERROR_STOP=1 \
    --username "$POSTGRES_USER" \
    --dbname postgres \
    -v interbank_password="$INTERBANK_DB_PASSWORD" \
    -v unicredit_password="$UNICREDIT_DB_PASSWORD" \
    -v isp_password="$ISP_DB_PASSWORD" \
    -v bpm_password="$BPM_DB_PASSWORD" \
    -v mps_password="$MPS_DB_PASSWORD"<<'SQL'

-- Create dedicated database users for the coordinator and each bank
CREATE ROLE interbank_app
    LOGIN PASSWORD :'interbank_password';

CREATE ROLE unicredit_app
    LOGIN PASSWORD :'unicredit_password';

CREATE ROLE isp_app
    LOGIN PASSWORD :'isp_password';

CREATE ROLE bpm_app
    LOGIN PASSWORD :'bpm_password';

CREATE ROLE mps_app
    LOGIN PASSWORD :'mps_password';

-- Create separate databases owned by their respective application users
CREATE DATABASE interbank_db OWNER interbank_app;
CREATE DATABASE unicredit_db OWNER unicredit_app;
CREATE DATABASE isp_db OWNER isp_app;
CREATE DATABASE bpm_db OWNER bpm_app;
CREATE DATABASE mps_db OWNER mps_app;

SQL

echo "Database and user creation completed."

# Create tables for the InterBank coordinator database
echo "Initializing InterBank schema..."
psql -v ON_ERROR_STOP=1 \
    --username interbank_app \
    --dbname interbank_db \
    -f /sql/interbank/schema.sql

# Insert initial bank configurations into the coordinator database
echo "Initializing InterBank demo data..."
psql -v ON_ERROR_STOP=1 \
    --username interbank_app \
    --dbname interbank_db \
    -f /sql/interbank/seed.sql

echo "Initializing bank schemas and demo data..."

# Loop through all banks to create their tables and insert sample accounts
for bank in unicredit isp bpm mps; do

    # Select the database user matching the current bank
    case "$bank" in
        unicredit) db_user="unicredit_app" ;;
        isp)       db_user="isp_app" ;;
        bpm)       db_user="bpm_app" ;;
        mps)       db_user="mps_app" ;;
    esac

    # Apply the shared bank table structure
    echo "Initializing $bank schema..."
    psql -v ON_ERROR_STOP=1 \
        --username "$db_user" \
        --dbname "${bank}_db" \
        -f /sql/bank/schema.sql

    # Load sample customers, credentials, and accounts for this bank
    echo "Initializing $bank demo data..."
    psql -v ON_ERROR_STOP=1 \
        --username "$db_user" \
        --dbname "${bank}_db" \
        -f "/sql/bank/$bank/seed.sql"

done

echo "All databases initialized successfully."