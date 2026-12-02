#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
# Prevent reintroduction of network address queries. Hardware-only OSHI calls are allowed.
if grep -R -nE 'getNetworkIFs|getNetworkInterfaces|getHardwareAddress|getInetAddresses|getIPv4addr|getIPv6addr|getMacaddr|java\.net\.NetworkInterface|SIOCGIFHWADDR|statistics/(rx|tx)_bytes|/address"' src/main/java; then
  echo 'Forbidden hardware/address API in DBHW sources' >&2
  exit 1
fi
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
javac -encoding UTF-8 -d "$tmp" src/main/java/cz/dualboot/dbhw/{Hardware,Config,Report}.java tests/Smoke.java
java -cp "$tmp" cz.dualboot.dbhw.Smoke "$tmp/report.html"
