#!/usr/bin/env bash
set -euo pipefail

PROJECT_ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
cd "$PROJECT_ROOT"

mkdir -p target/classes
find src/main/java -type f -name '*.java' -print | sort > target/main-sources.txt
javac --release 17 -cp 'lib/*' -d target/classes @target/main-sources.txt
