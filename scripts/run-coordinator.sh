#!/bin/bash

# Stop the script immediately if any command fails
set -e

# Move to the project root folder regardless of where the script is called from
PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$PROJECT_ROOT"

# Load database passwords and encryption keys from the .env file
set -a
source .env
set +a

# Pass coordinator database settings as environment variables and start the Java server
exec env \
    DB_URL="jdbc:postgresql://127.0.0.1:5432/interbank_db" \
    DB_USER="interbank_app" \
    DB_PASSWORD="$INTERBANK_DB_PASSWORD" \
    java -cp "out:lib/postgresql.jar" \
    interbank.coordinator.CoordinatorServer