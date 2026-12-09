<#
.SYNOPSIS
    Creates (or updates) the local PostgreSQL role and database for the Mini Banking API.

.DESCRIPTION
    Reads DB_URL, DB_USERNAME and DB_PASSWORD from the project's .env file, then connects
    as the PostgreSQL superuser "postgres" (you type its password when psql asks) and:
      1. creates the app role if it does not exist (LOGIN only, NOT a superuser),
      2. sets the role's password to the one in .env,
      3. creates the database owned by that role if it does not exist.
    Safe to run more than once.

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File .\scripts\setup-dev-database.ps1
#>
param(
    [string]$EnvFile = (Join-Path $PSScriptRoot "..\.env"),
    [string]$SuperUser = "postgres"
)

$ErrorActionPreference = "Stop"

if (-not (Test-Path $EnvFile)) {
    throw "No .env file found at $EnvFile. Copy .env.example to .env and fill it in first."
}

# Parse KEY=VALUE lines, ignoring comments and blank lines.
$settings = @{}
foreach ($line in Get-Content $EnvFile) {
    if ($line -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*)\s*$') {
        $settings[$Matches[1]] = $Matches[2]
    }
}
foreach ($key in "DB_URL", "DB_USERNAME", "DB_PASSWORD") {
    if (-not $settings[$key]) { throw "$key is missing in $EnvFile" }
}

# jdbc:postgresql://host:port/dbname?params
if ($settings["DB_URL"] -notmatch '^jdbc:postgresql://([^:/]+)(?::(\d+))?/([^?]+)') {
    throw "DB_URL must look like jdbc:postgresql://localhost:5432/minibank"
}
$dbHost = $Matches[1]
$dbPort = if ($Matches[2]) { $Matches[2] } else { "5432" }
$dbName = $Matches[3]

# Find psql: PATH first, then the default installer location.
$psql = (Get-Command psql -ErrorAction SilentlyContinue).Source
if (-not $psql) {
    $psql = Get-ChildItem "C:\Program Files\PostgreSQL\*\bin\psql.exe" -ErrorAction SilentlyContinue |
        Sort-Object FullName -Descending | Select-Object -First 1 -ExpandProperty FullName
}
if (-not $psql) { throw "psql not found. Install PostgreSQL 18 (with Command Line Tools) first." }

Write-Host "Using $psql"
Write-Host "Creating role '$($settings["DB_USERNAME"])' and database '$dbName' on ${dbHost}:$dbPort"
Write-Host "psql will ask for the password of the PostgreSQL superuser '$SuperUser'."

# :'name' inserts a psql variable as a quoted literal and :"name" as a quoted identifier,
# so values are escaped safely. \gexec runs the generated statement only when the
# WHERE clause finds nothing, which makes the script safe to re-run.
$sql = @'
SELECT format('CREATE ROLE %I LOGIN', :'app_user')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'app_user')\gexec
ALTER ROLE :"app_user" WITH LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD :'app_password';
SELECT format('CREATE DATABASE %I OWNER %I ENCODING %L', :'db_name', :'app_user', 'UTF8')
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = :'db_name')\gexec
'@

$sql | & $psql -U $SuperUser -h $dbHost -p $dbPort -d postgres `
    -v ON_ERROR_STOP=1 `
    -v "app_user=$($settings["DB_USERNAME"])" `
    -v "app_password=$($settings["DB_PASSWORD"])" `
    -v "db_name=$dbName"

if ($LASTEXITCODE -ne 0) { throw "psql failed with exit code $LASTEXITCODE" }
Write-Host "Done. The app can now connect as '$($settings["DB_USERNAME"])'."
