#!/usr/bin/env bash
# Compile sources, then run rule, circuit, and four-peer protocol checks.
set -euo pipefail

PROJECT_ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
cd "$PROJECT_ROOT"

case "$(uname -s)" in
    MINGW*|MSYS*|CYGWIN*)
        CLASSPATH_SEPARATOR=';'
        export MSYS2_ARG_CONV_EXCL='*'
        ;;
    *)
        CLASSPATH_SEPARATOR=':'
        ;;
esac

"$PROJECT_ROOT/compile.sh"
mkdir -p target/test-classes
/usr/bin/find src/test/java -type f -name '*.java' -print | sort > target/test-sources.txt
javac --release 17 -cp "lib/*${CLASSPATH_SEPARATOR}target/classes" -d target/test-classes @target/test-sources.txt

TEST_CLASSPATH="lib/*${CLASSPATH_SEPARATOR}target/classes${CLASSPATH_SEPARATOR}target/test-classes"
java -ea -cp "$TEST_CLASSPATH" fogchess.game.GameRulesTest
java -ea -cp "$TEST_CLASSPATH" fogchess.smpc.VisibilityCircuitTest
java -ea -cp "$TEST_CLASSPATH" fogchess.net.PeerNetworkTest
