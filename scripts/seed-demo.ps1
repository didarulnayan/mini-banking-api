<#
.SYNOPSIS
  Creates two demo customers with accounts and a few transactions, using only the public API.

.DESCRIPTION
  For trying the web app locally. Safe to run more than once: existing demo users are reused.
  These are throwaway LOCAL test credentials - never use them anywhere real.

    Customer 1: demo.ayesha@example.test
    Customer 2: demo.rahim@example.test
    Password (both): Demo-Passw0rd1
#>
param([string]$BaseUrl = 'http://localhost:8080/api/v1')

$ErrorActionPreference = 'Stop'
$password = 'Demo-Passw0rd1'

function Invoke-Api($Method, $Path, $Body = $null, $Token = $null, $Key = $null) {
    $headers = @{}
    if ($Token) { $headers['Authorization'] = "Bearer $Token" }
    if ($Key) { $headers['Idempotency-Key'] = $Key }
    $params = @{ Method = $Method; Uri = "$BaseUrl$Path"; Headers = $headers; ContentType = 'application/json' }
    if ($null -ne $Body) { $params['Body'] = ($Body | ConvertTo-Json) }
    Invoke-RestMethod @params
}

function Get-DemoUser($Name, $Email) {
    try { Invoke-Api POST '/auth/register' @{ fullName = $Name; email = $Email; password = $password } | Out-Null }
    catch { if ($_.Exception.Response.StatusCode.value__ -ne 409) { throw } }
    $token = (Invoke-Api POST '/auth/login' @{ email = $Email; password = $password }).accessToken
    # Assign first: Windows PowerShell 5.1 would pipe an empty JSON array as one item.
    $list = Invoke-Api GET '/accounts' -Token $token
    $accounts = @(@($list) | Where-Object { $_.status -ne 'CLOSED' })
    [pscustomobject]@{ Token = $token; Accounts = $accounts; Fresh = $accounts.Count -eq 0 }
}

function Move-Money($Token, $Path, $Body) {
    Invoke-Api POST $Path $Body $Token ([guid]::NewGuid().ToString()) | Out-Null
}

$ayesha = Get-DemoUser 'Ayesha Rahman' 'demo.ayesha@example.test'
$rahim = Get-DemoUser 'Rahim Chowdhury' 'demo.rahim@example.test'

if ($ayesha.Fresh) {
    $current = Invoke-Api POST '/accounts' @{ type = 'CURRENT' } $ayesha.Token
    $savings = Invoke-Api POST '/accounts' @{ type = 'SAVINGS' } $ayesha.Token
    $rahimAcc = Invoke-Api POST '/accounts' @{ type = 'CURRENT' } $rahim.Token

    Move-Money $ayesha.Token "/accounts/$($current.accountNumber)/deposit" @{ amount = 85000; description = 'Salary - November' }
    Move-Money $ayesha.Token "/accounts/$($current.accountNumber)/withdraw" @{ amount = 4500; description = 'Cash for groceries' }
    Move-Money $ayesha.Token '/transfers' @{ fromAccount = $current.accountNumber; toAccount = $savings.accountNumber; amount = 20000; description = 'Monthly savings' }
    Move-Money $ayesha.Token '/transfers' @{ fromAccount = $current.accountNumber; toAccount = $rahimAcc.accountNumber; amount = 18000; description = 'Rent for December' }
    Move-Money $rahim.Token "/accounts/$($rahimAcc.accountNumber)/deposit" @{ amount = 12000; description = 'Freelance payment' }
    Move-Money $rahim.Token '/transfers' @{ fromAccount = $rahimAcc.accountNumber; toAccount = $current.accountNumber; amount = 2500; description = 'Dinner split' }
    Move-Money $ayesha.Token "/accounts/$($current.accountNumber)/withdraw" @{ amount = 1200; description = 'Pharmacy' }
    Write-Host 'Demo customers created with accounts and transactions.'
} else {
    Write-Host 'Demo customers already exist; nothing to do.'
}
Write-Host 'Sign in as demo.ayesha@example.test or demo.rahim@example.test (password in this script).'
