<#
.SYNOPSIS
    Tries to break money movement with truly parallel requests against a running API.

.DESCRIPTION
    Creates two fresh customers with one account each, then runs three attacks:
      1. Deadlock test   : 20 transfers A->B and 20 transfers B->A at the same moment.
                           Without ordered locking these could deadlock; all must succeed.
      2. Overdraft race  : 60 simultaneous transfers of 25.00 from an account holding 1000.00.
                           Exactly 40 may succeed, and the balance must end at exactly 0.00.
      3. Duplicate retry : 20 simultaneous copies of one transfer with the SAME Idempotency-Key.
                           Exactly one may move money; the other 19 must be replays of it.
    Finally it checks that no money was created or destroyed.

    Works in Windows PowerShell 5.1 and PowerShell 7 (uses .NET HttpClient for real parallelism).

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File .\scripts\concurrency-check.ps1
#>
param([string]$BaseUrl = "http://localhost:8080/api/v1")

$ErrorActionPreference = "Stop"
Add-Type -AssemblyName System.Net.Http
# .NET Framework allows only 2 parallel connections per host by default; lift that.
[System.Net.ServicePointManager]::DefaultConnectionLimit = 200
$client = New-Object System.Net.Http.HttpClient
$client.Timeout = [TimeSpan]::FromSeconds(60)
$failures = 0

function New-Request([string]$Method, [string]$Path, [string]$Token, [string]$Body, [string]$Key) {
    $request = New-Object System.Net.Http.HttpRequestMessage ([System.Net.Http.HttpMethod]::new($Method)), "$BaseUrl$Path"
    if ($Token) { $request.Headers.Authorization = New-Object System.Net.Http.Headers.AuthenticationHeaderValue "Bearer", $Token }
    if ($Key) { $request.Headers.Add("Idempotency-Key", $Key) }
    if ($Body) { $request.Content = New-Object System.Net.Http.StringContent $Body, ([Text.Encoding]::UTF8), "application/json" }
    return $request
}

function Send-All([System.Net.Http.HttpRequestMessage[]]$Requests) {
    $tasks = [System.Threading.Tasks.Task[]]@($Requests | ForEach-Object { $client.SendAsync($_) })
    [System.Threading.Tasks.Task]::WaitAll($tasks)
    foreach ($task in $tasks) {
        $response = $task.Result
        $values = $null
        $replayed = $response.Headers.TryGetValues("Idempotent-Replayed", [ref]$values) -and ($values -contains "true")
        [pscustomobject]@{
            Status   = [int]$response.StatusCode
            Body     = $response.Content.ReadAsStringAsync().Result
            Replayed = $replayed
        }
    }
}

function Invoke-One([string]$Method, [string]$Path, [string]$Token, [string]$Body, [string]$Key) {
    $result = Send-All @(New-Request $Method $Path $Token $Body $Key)
    if ($result.Status -ge 300) { throw "$Method $Path failed: $($result.Status) $($result.Body)" }
    return $result.Body | ConvertFrom-Json
}

function Check([string]$Name, [bool]$Condition, [string]$Detail) {
    if ($Condition) { Write-Host "PASS  $Name  ($Detail)" -ForegroundColor Green }
    else { Write-Host "FAIL  $Name  ($Detail)" -ForegroundColor Red; $script:failures++ }
}

function New-Customer([string]$Label) {
    $email = "$Label-$([guid]::NewGuid().ToString('N').Substring(0,10))@example.test"
    $password = "Conc0rrency$(Get-Random)"
    Invoke-One POST "/auth/register" $null (@{ fullName = "Concurrency $Label"; email = $email; password = $password } | ConvertTo-Json) | Out-Null
    $token = (Invoke-One POST "/auth/login" $null (@{ email = $email; password = $password } | ConvertTo-Json)).accessToken
    $account = (Invoke-One POST "/accounts" $token '{"type":"SAVINGS"}').accountNumber
    Invoke-One POST "/accounts/$account/deposit" $token '{"amount":1000.00,"description":"Opening deposit"}' ([guid]::NewGuid()) | Out-Null
    return [pscustomobject]@{ Token = $token; Account = $account }
}

function Get-Balance($Customer) {
    return [decimal](Invoke-One GET "/accounts/$($Customer.Account)" $Customer.Token).balance
}

function Transfer-Body($From, $To, [string]$Amount) {
    return "{""fromAccount"":""$($From.Account)"",""toAccount"":""$($To.Account)"",""amount"":$Amount}"
}

Write-Host "Setting up two customers with 1000.00 each..."
$a = New-Customer "alice"
$b = New-Customer "bob"

# 1. Opposite-direction transfers at the same time (deadlock test)
$requests = for ($i = 0; $i -lt 20; $i++) {
    New-Request POST "/transfers" $a.Token (Transfer-Body $a $b "10.00") ([guid]::NewGuid())
    New-Request POST "/transfers" $b.Token (Transfer-Body $b $a "10.00") ([guid]::NewGuid())
}
$results = Send-All $requests
$ok = @($results | Where-Object Status -eq 201).Count
$errors = @($results | Where-Object { $_.Status -ge 500 }).Count
Check "deadlock test: 40 crossing transfers all succeed" ($ok -eq 40 -and $errors -eq 0) "201=$ok 5xx=$errors"
$balA = Get-Balance $a; $balB = Get-Balance $b
Check "deadlock test: balances unchanged net" ($balA -eq 1000 -and $balB -eq 1000) "A=$balA B=$balB"

# 2. Overdraft race: 60 x 25.00 from 1000.00
$requests = for ($i = 0; $i -lt 60; $i++) {
    New-Request POST "/transfers" $a.Token (Transfer-Body $a $b "25.00") ([guid]::NewGuid())
}
$results = Send-All $requests
$ok = @($results | Where-Object Status -eq 201).Count
$insufficient = @($results | Where-Object { $_.Status -eq 422 -and $_.Body -match 'INSUFFICIENT_FUNDS' }).Count
$other = 60 - $ok - $insufficient
$balA = Get-Balance $a; $balB = Get-Balance $b
Check "overdraft race: exactly 40 of 60 succeed" ($ok -eq 40 -and $insufficient -eq 20 -and $other -eq 0) "201=$ok INSUFFICIENT_FUNDS=$insufficient other=$other"
Check "overdraft race: balance never below zero" ($balA -eq 0 -and $balB -eq 2000) "A=$balA B=$balB"

# 3. Same Idempotency-Key sent 20 times at once
$key = [guid]::NewGuid().ToString()
$body = Transfer-Body $b $a "5.00"
$requests = for ($i = 0; $i -lt 20; $i++) { New-Request POST "/transfers" $b.Token $body $key }
$results = Send-All $requests
$ok = @($results | Where-Object Status -eq 201).Count
$fresh = @($results | Where-Object { $_.Status -eq 201 -and -not $_.Replayed }).Count
$references = @($results | ForEach-Object { ($_.Body | ConvertFrom-Json).reference } | Sort-Object -Unique)
$balA = Get-Balance $a; $balB = Get-Balance $b
Check "idempotency: all 20 answered 201" ($ok -eq 20) "201=$ok"
Check "idempotency: money moved exactly once" ($fresh -eq 1 -and $references.Count -eq 1 -and $balA -eq 5 -and $balB -eq 1995) "fresh=$fresh refs=$($references.Count) A=$balA B=$balB"

# Same key, different amount: must be refused
$reuse = Send-All @(New-Request POST "/transfers" $b.Token (Transfer-Body $b $a "6.00") $key)
Check "idempotency: same key for different request refused" ($reuse.Status -eq 422 -and $reuse.Body -match 'IDEMPOTENCY_KEY_REUSED') "status=$($reuse.Status)"

# Conservation of money
Check "no money created or destroyed" (($balA + $balB) -eq 2000) "A+B=$($balA + $balB)"

Write-Host ""
if ($failures -eq 0) { Write-Host "ALL CHECKS PASSED" -ForegroundColor Green; exit 0 }
Write-Host "$failures CHECK(S) FAILED" -ForegroundColor Red
exit 1
