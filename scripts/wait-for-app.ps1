<#
.SYNOPSIS
    Waits until the API answers on /v3/api-docs (or the timeout passes).
.EXAMPLE
    .\scripts\wait-for-app.ps1 -TimeoutSeconds 90
#>
param(
    [string]$BaseUrl = "http://localhost:8080",
    [int]$TimeoutSeconds = 120
)

$deadline = (Get-Date).AddSeconds($TimeoutSeconds)
while ((Get-Date) -lt $deadline) {
    try {
        Invoke-WebRequest -UseBasicParsing "$BaseUrl/v3/api-docs" -TimeoutSec 3 | Out-Null
        Write-Host "API is up at $BaseUrl"
        exit 0
    } catch {
        Start-Sleep -Seconds 2
    }
}
Write-Error "API did not come up within $TimeoutSeconds seconds"
exit 1
