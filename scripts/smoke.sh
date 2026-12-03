#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
src=domain/src/main/kotlin/org/azin/vpn/domain
kotlinc "$src"/{ReconnectPolicy,RoutingDefaults,NetworkOptions,SubscriptionFormat}.kt scripts/tests/Smoke.kt -include-runtime -d "$tmp/smoke.jar"
java -jar "$tmp/smoke.jar"
