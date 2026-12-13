#!/bin/bash

# Stop the script immediately if any command fails
set -e

# Move to the project root folder regardless of where the script is called from
PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$PROJECT_ROOT"

# Verify that the project has been compiled
if [ ! -d "out" ]; then
    echo "Error: 'out' directory not found. Please run ./scripts/build.sh first."
    exit 1
fi

# Start the InterBank CLI client
exec java -cp "out:lib/postgresql.jar" interbank.client.Client