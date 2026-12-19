$projectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
# Compile the raw Java 17 sources without a build-tool dependency.
Push-Location -LiteralPath $projectRoot
try {
    New-Item -ItemType Directory -Force -Path "target/classes" | Out-Null
    $mainFiles = Get-ChildItem -Path "src/main/java" -Recurse -Filter "*.java" |
        ForEach-Object { $_.FullName }
    javac --release 17 -cp "lib/*" -d target/classes $mainFiles
    $compileExit = $LASTEXITCODE
    if ($compileExit -ne 0) { throw "Main source compilation failed with exit code $compileExit." }
} finally {
    Pop-Location
}
