$projectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
# Compile the project and open one PowerShell game process per player.
$escapedRoot = $projectRoot.Replace("'", "''")

Push-Location -LiteralPath $projectRoot
$compileScript = Join-Path $projectRoot "compile.ps1"
& $compileScript
$compileExit = $LASTEXITCODE
Pop-Location
if ($compileExit -ne 0) { throw "Java compilation failed with exit code $compileExit." }

for ($player = 1; $player -le 4; $player++) {
    $command = "Set-Location -LiteralPath '$escapedRoot'; java -cp '$escapedRoot\lib\*;$escapedRoot\target\classes' fogchess.Main $player --verbose"
    $encodedCommand = [Convert]::ToBase64String([Text.Encoding]::Unicode.GetBytes($command))
    Start-Process -FilePath "powershell.exe" -ArgumentList @("-NoExit", "-EncodedCommand", $encodedCommand)
}
