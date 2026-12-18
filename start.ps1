$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot

$jar = $null
if (Test-Path ".\mshd2.jar") {
    $jar = ".\mshd2.jar"
} elseif (Test-Path ".\target\mshd2.jar") {
    $jar = ".\target\mshd2.jar"
}

if (-not $jar) {
    Write-Host "[ERROR] mshd2.jar not found. Build first with: mvn clean package" -ForegroundColor Red
    exit 1
}

if (-not (Test-Path ".\data")) {
    New-Item -ItemType Directory -Path ".\data" | Out-Null
}

Write-Host "Starting MSHD 2.0 on http://localhost:8080 ..." -ForegroundColor Cyan
Write-Host "Data directory: $(Join-Path (Get-Location) 'data')"
java -jar $jar
