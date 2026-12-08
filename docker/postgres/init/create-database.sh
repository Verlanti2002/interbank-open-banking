
#!/bin/bash

set -e

echo "Creating InterBank databases and users..."

psql \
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

echo "Database initialization completed."
