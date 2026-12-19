$projectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
# Compile sources, then run rule, circuit, and four-peer protocol checks.
Push-Location -LiteralPath $projectRoot
try {
    New-Item -ItemType Directory -Force -Path "target/classes", "target/test-classes" | Out-Null
    $mainFiles = Get-ChildItem -Path "src/main/java" -Recurse -Filter "*.java" |
        ForEach-Object { $_.FullName }
    javac --release 17 -cp "lib/*" -d target/classes $mainFiles
    $compileExit = $LASTEXITCODE
    if ($compileExit -ne 0) { throw "Main source compilation failed with exit code $compileExit." }

    $testFiles = Get-ChildItem -Path "src/test/java" -Recurse -Filter "*.java" |
        ForEach-Object { $_.FullName }
    javac --release 17 -cp "lib/*;target/classes" -d target/test-classes $testFiles
    $compileExit = $LASTEXITCODE
    if ($compileExit -ne 0) { throw "Test source compilation failed with exit code $compileExit." }

    $testClasspath = "lib/*;target/classes;target/test-classes"
    java -ea -cp $testClasspath fogchess.game.GameRulesTest
    if ($LASTEXITCODE -ne 0) { throw "Game rules tests failed with exit code $LASTEXITCODE." }
    java -ea -cp $testClasspath fogchess.smpc.VisibilityCircuitTest
    if ($LASTEXITCODE -ne 0) { throw "Visibility circuit checks failed with exit code $LASTEXITCODE." }
    java -ea -cp $testClasspath fogchess.net.PeerNetworkTest
    if ($LASTEXITCODE -ne 0) { throw "Peer network integration test failed with exit code $LASTEXITCODE." }
} finally {
    Pop-Location
}
