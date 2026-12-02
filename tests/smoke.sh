#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
javac -encoding UTF-8 -d "$tmp" src/main/java/cz/dualboot/dbhw/{Hardware,Config,Report}.java tests/Smoke.java
java -cp "$tmp" cz.dualboot.dbhw.Smoke "$tmp/report.html"
