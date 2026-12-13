param([string]$BotDir = $env:ABOUTLIVE_BOT_DIR)
$ErrorActionPreference = 'Stop'
if ($BotDir) {
    $env:ABOUTLIVE_BOT_DIR = (Resolve-Path -LiteralPath $BotDir).Path
}
$python = Join-Path $PSScriptRoot '.venv/Scripts/python.exe'
if (-not (Test-Path -LiteralPath $python)) { $python = 'python' }
& $python -B -m uvicorn weather:app --app-dir $PSScriptRoot --host 127.0.0.1 --port 8080 --no-access-log
