
#!/bin/bash

set -e

PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$PROJECT_ROOT"

# Loads environment variables
set -a
source .env
set +a

# Starts the InterBank coordinator
exec env \
    DB_URL="jdbc:postgresql://127.0.0.1:5432/interbank_db" \
    DB_USER="interbank_app" \
    DB_PASSWORD="$INTERBANK_DB_PASSWORD" \
    java -cp "out:lib/postgresql.jar" \
    interbank.coordinator.CoordinatorServer
