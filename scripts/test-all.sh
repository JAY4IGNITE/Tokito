#!/bin/sh
# Every automated test with one command: laptop agent (with coverage) and the Android unit tests.
set -e
cd "$(dirname "$0")/.."
(cd agent && npm ci --silent 2>/dev/null || npm install --silent; npm test)
./gradlew :app:testDebugUnitTest -PskipModel
