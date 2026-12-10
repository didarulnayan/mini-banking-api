<#
.SYNOPSIS
    End-to-end check of the main API flows against a running instance.

.DESCRIPTION
    Registers two customers, moves money, reads history and the mini statement, then
    (if ADMIN_EMAIL / ADMIN_PASSWORD are set in the environment or in .env) exercises the
    admin endpoints: freeze, rejected transfer, unfreeze, transaction search, audit log.
    Prints PASS/FAIL per check and exits 1 on any failure. Never prints secrets.

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File .\scripts\smoke-test.ps1
#>
param([string]$BaseUrl = "http://localhost:8080/api/v1")

$ErrorActionPreference = "Stop"
$failures = 0

function Read-EnvValue([string]$Name) {
    $fromEnv = [Environment]::GetEnvironmentVariable($Name)
    if ($fromEnv) { return $fromEnv }
    $envFile = Join-Path (Split-Path $PSScriptRoot -Parent) ".env"
    if (Test-Path $envFile) {
        $line = Get-Content $envFile | Where-Object { $_ -like "$Name=*" } | Select-Object -First 1
        if ($line) { return $line.Substring($Name.Length + 1) }
    }
    return $null
}

function Call([string]$Method, [string]$Path, [string]$Token, $Body, [string]$Key) {
    $headers = @{}
    if ($Token) { $headers.Authorization = "Bearer $Token" }
    if ($Key) { $headers['Idempotency-Key'] = $Key }
    $json = if ($null -eq $Body) { $null } elseif ($Body -is [string]) { $Body } else { $Body | ConvertTo-Json -Compress }
    if ($PSVersionTable.PSVersion.Major -ge 7) {
        # PowerShell 7 (Linux CI): read error responses without exceptions
        $r = Invoke-WebRequest -Method $Method -Uri "$BaseUrl$Path" -Headers $headers `
            -ContentType 'application/json' -Body $json -SkipHttpErrorCheck
        # Error bodies are application/problem+json, which PowerShell 7 returns as raw bytes
        $text = if ($r.Content -is [byte[]]) { [Text.Encoding]::UTF8.GetString($r.Content) } else { $r.Content }
        $content = if ($text) { $text | ConvertFrom-Json } else { $null }
        return [pscustomobject]@{ Status = [int]$r.StatusCode; Json = $content }
    }
    try {
        $r = Invoke-WebRequest -UseBasicParsing -Method $Method -Uri "$BaseUrl$Path" -Headers $headers `
            -ContentType 'application/json' -Body $json
        $content = if ($r.Content) { $r.Content | ConvertFrom-Json } else { $null }
        return [pscustomobject]@{ Status = [int]$r.StatusCode; Json = $content }
    } catch {
        $resp = $_.Exception.Response
        if (-not $resp) { throw }
        $text = (New-Object IO.StreamReader($resp.GetResponseStream())).ReadToEnd()
        $content = if ($text) { $text | ConvertFrom-Json } else { $null }
        return [pscustomobject]@{ Status = [int]$resp.StatusCode; Json = $content }
    }
}

function Check([string]$Name, [bool]$Condition, [string]$Detail = "") {
    if ($Condition) { Write-Host "PASS  $Name $Detail" -ForegroundColor Green }
    else { Write-Host "FAIL  $Name $Detail" -ForegroundColor Red; $script:failures++ }
}

function New-Key { [guid]::NewGuid().ToString() }

function New-Customer([string]$Label) {
    $email = "$Label-$([guid]::NewGuid().ToString('N').Substring(0,8))@example.test"
    $password = "Sm0keTest$(Get-Random)"
    Call POST "/auth/register" $null @{ fullName = "Smoke $Label"; email = $email; password = $password } | Out-Null
    $token = (Call POST "/auth/login" $null @{ email = $email; password = $password }).Json.accessToken
    $me = (Call GET "/users/me" $token).Json
    $account = (Call POST "/accounts" $token @{ type = "SAVINGS" }).Json.accountNumber
    return [pscustomobject]@{ Token = $token; Account = $account; Id = $me.id; Email = $email }
}

# ---------------------------------------------------------------- customer flows
$a = New-Customer "alice"
$b = New-Customer "bob"
Check "customers registered with accounts" ($a.Account -and $b.Account)

$r = Call POST "/accounts/$($a.Account)/deposit" $a.Token @{ amount = 1000.00; description = "Salary" } (New-Key)
Check "deposit 1000" ($r.Status -eq 201 -and $r.Json.balanceAfter -eq 1000)

$r = Call POST "/accounts/$($a.Account)/withdraw" $a.Token @{ amount = 100.00; description = "ATM" } (New-Key)
Check "withdraw 100" ($r.Status -eq 201 -and $r.Json.balanceAfter -eq 900)

$r = Call POST "/transfers" $a.Token @{ fromAccount = $a.Account; toAccount = $b.Account; amount = 250.00; description = "Rent" } (New-Key)
Check "transfer 250 to Bob" ($r.Status -eq 201 -and $r.Json.balanceAfter -eq 650)

$r = Call GET "/accounts/$($a.Account)/transactions?size=10" $a.Token
$types = @($r.Json.content | ForEach-Object { "$($_.type)/$($_.direction)" }) -join ","
Check "history newest first with directions" ($r.Status -eq 200 -and $r.Json.totalElements -eq 3 -and $types -eq "TRANSFER/DEBIT,WITHDRAWAL/DEBIT,DEPOSIT/CREDIT") $types
Check "history shows transfer counterparty" ($r.Json.content[0].counterpartyAccount -eq $b.Account)

$r = Call GET "/accounts/$($b.Account)/mini-statement" $b.Token
Check "Bob's mini statement shows the credit" ($r.Status -eq 200 -and $r.Json.currentBalance -eq 250 -and $r.Json.lastTransactions[0].direction -eq "CREDIT" -and $r.Json.lastTransactions[0].counterpartyAccount -eq $a.Account)

$today = (Get-Date).ToString("yyyy-MM-dd")
$r = Call GET "/accounts/$($a.Account)/transactions?from=2000-01-01&to=2000-01-31" $a.Token
Check "date filter excludes other days" ($r.Status -eq 200 -and $r.Json.totalElements -eq 0)
$r = Call GET "/accounts/$($a.Account)/transactions?from=$today&to=2000-01-01" $a.Token
Check "reversed date range rejected" ($r.Status -eq 400 -and $r.Json.code -eq "INVALID_DATE_RANGE")

$r = Call GET "/accounts/$($a.Account)/transactions" $b.Token
Check "someone else's history is 404" ($r.Status -eq 404)
$r = Call GET "/admin/transactions" $a.Token
Check "customer cannot use admin endpoints" ($r.Status -eq 403)

$r = Call POST "/accounts/$($a.Account)/withdraw" $a.Token @{ amount = 99999.00 } (New-Key)
Check "overdraft refused" ($r.Status -eq 422 -and $r.Json.code -eq "INSUFFICIENT_FUNDS")

# ---------------------------------------------------------------- admin flows
$adminEmail = Read-EnvValue "ADMIN_EMAIL"
$adminPassword = Read-EnvValue "ADMIN_PASSWORD"
if (-not ($adminEmail -and $adminPassword)) {
    Write-Host "SKIP  admin checks (ADMIN_EMAIL / ADMIN_PASSWORD not set)" -ForegroundColor Yellow
} else {
    $admin = (Call POST "/auth/login" $null @{ email = $adminEmail; password = $adminPassword }).Json.accessToken
    Check "admin login" ([bool]$admin)

    $r = Call POST "/admin/accounts/$($b.Account)/freeze" $admin @{ reason = "Smoke test: suspected fraud" }
    Check "admin freezes Bob's account" ($r.Status -eq 200 -and $r.Json.status -eq "FROZEN" -and $r.Json.ownerEmail -eq $b.Email)

    $r = Call POST "/admin/accounts/$($b.Account)/freeze" $admin @{ reason = "again" }
    Check "freezing twice is a conflict" ($r.Status -eq 409 -and $r.Json.code -eq "ACCOUNT_FROZEN")

    $r = Call POST "/transfers" $a.Token @{ fromAccount = $a.Account; toAccount = $b.Account; amount = 10.00 } (New-Key)
    Check "transfer into frozen account refused" ($r.Status -eq 422 -and $r.Json.code -eq "DESTINATION_ACCOUNT_UNAVAILABLE")

    $r = Call POST "/accounts/$($b.Account)/withdraw" $b.Token @{ amount = 10.00 } (New-Key)
    Check "owner cannot withdraw from frozen account" ($r.Status -eq 409 -and $r.Json.code -eq "ACCOUNT_FROZEN")

    $r = Call GET "/accounts/$($b.Account)/mini-statement" $b.Token
    Check "owner can still read a frozen account" ($r.Status -eq 200 -and $r.Json.status -eq "FROZEN")

    $r = Call POST "/admin/accounts/$($b.Account)/freeze" $admin @{ reason = "" }
    Check "freeze without reason rejected" ($r.Status -eq 400 -and $r.Json.errors.reason)

    $r = Call POST "/admin/accounts/$($b.Account)/unfreeze" $admin @{ reason = "Smoke test: cleared" }
    Check "admin unfreezes" ($r.Status -eq 200 -and $r.Json.status -eq "ACTIVE")

    $r = Call GET "/admin/accounts?status=FROZEN&ownerId=$($b.Id)" $admin
    Check "admin account search by status and owner" ($r.Status -eq 200 -and $r.Json.totalElements -eq 0)

    $r = Call GET "/admin/transactions?accountNumber=$($a.Account)" $admin
    Check "admin sees all of Alice's transactions" ($r.Status -eq 200 -and $r.Json.totalElements -eq 3 -and $r.Json.content[0].initiatedByUserId -eq $a.Id)

    $r = Call GET "/admin/transactions?type=TRANSFER&accountNumber=$($b.Account)" $admin
    Check "admin transaction filter by type" ($r.Status -eq 200 -and $r.Json.totalElements -eq 1)

    $r = Call GET "/admin/audit-logs?targetId=$($b.Account)" $admin
    $actions = @($r.Json.content | ForEach-Object { "$($_.action):$($_.outcome)" }) -join ","
    Check "audit trail of Bob's account" ($r.Status -eq 200 -and $actions -match "ACCOUNT_UNFROZEN:SUCCESS" -and $actions -match "ACCOUNT_FROZEN:FAILURE" -and $actions -match "ACCOUNT_FROZEN:SUCCESS" -and $actions -match "ACCOUNT_OPENED:SUCCESS") $actions

    $r = Call GET "/admin/audit-logs?actorUserId=$($a.Id)&outcome=FAILURE" $admin
    $codes = @($r.Json.content | ForEach-Object { $_.details.errorCode }) -join ","
    Check "Alice's rejected actions are audited with error codes" ($codes -match "INSUFFICIENT_FUNDS" -and $codes -match "DESTINATION_ACCOUNT_UNAVAILABLE") $codes

    Call POST "/auth/login" $null @{ email = $a.Email; password = "WrongPassw0rd" } | Out-Null
    $r = Call GET "/admin/audit-logs?action=LOGIN_FAILED&targetId=$($a.Id)" $admin
    Check "failed login is audited as FAILURE" ($r.Json.totalElements -ge 1 -and $r.Json.content[0].outcome -eq "FAILURE" -and $r.Json.content[0].details.reason -eq "WRONG_PASSWORD")

    $r = Call POST "/admin/users/$($b.Id)/disable" $admin @{ reason = "Smoke test" }
    Check "admin disables Bob" ($r.Status -eq 200 -and $r.Json.status -eq "DISABLED")
    $r = Call POST "/accounts/$($b.Account)/withdraw" $b.Token @{ amount = 1.00 } (New-Key)
    Check "disabled user cannot move money with an old token" ($r.Status -eq 403 -and $r.Json.code -eq "USER_DISABLED")
    $r = Call POST "/admin/users/$($b.Id)/enable" $admin @{ reason = "Smoke test done" }
    Check "admin re-enables Bob" ($r.Status -eq 200 -and $r.Json.status -eq "ACTIVE")
}

Write-Host ""
if ($failures -eq 0) { Write-Host "ALL CHECKS PASSED" -ForegroundColor Green; exit 0 }
Write-Host "$failures CHECK(S) FAILED" -ForegroundColor Red
exit 1
