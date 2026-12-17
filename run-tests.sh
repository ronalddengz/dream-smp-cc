#!/usr/bin/env bash
set -euo pipefail

PROJECT_ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
cd "$PROJECT_ROOT"

"$PROJECT_ROOT/compile.sh"
mkdir -p target/test-classes
find src/test/java -type f -name '*.java' -print | sort > target/test-sources.txt
javac --release 17 -cp 'lib/*:target/classes' -d target/test-classes @target/test-sources.txt

TEST_CLASSPATH='lib/*:target/classes:target/test-classes'
java -ea -cp "$TEST_CLASSPATH" fogchess.game.GameRulesTest
java -ea -cp "$TEST_CLASSPATH" fogchess.net.PeerNetworkTest
