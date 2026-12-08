
#!/bin/bash

set -e

echo "Compiling InterBank project..."

mkdir -p out

javac -cp "lib/postgresql.jar" \
      -d out \
      $(find src -name "*.java")

echo "Compilation successful!"
