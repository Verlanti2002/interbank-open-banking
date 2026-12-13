#!/bin/bash

# Stop compilation if any error occurs
set -e

echo "Compiling InterBank project..."

# Create the output folder for compiled .class files if it does not exist
mkdir -p out

# Find all .java files under src/ and compile them with the PostgreSQL JDBC driver
javac -cp "lib/postgresql.jar" \
      -d out \
      $(find src -name "*.java")

echo "Compilation successful!"