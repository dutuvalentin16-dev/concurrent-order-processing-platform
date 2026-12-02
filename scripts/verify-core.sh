#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
classes=$(mktemp -d)
trap 'rm -rf "$classes"' EXIT
javac --release 21 -d "$classes" src/main/java/example/orders/core/*.java checks/*.java
java -cp "$classes" ConcurrencyChecks
java -cp "$classes" GenerateDemo docs/snapshot.json
