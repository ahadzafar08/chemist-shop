$ErrorActionPreference = 'Stop'
$path = Join-Path $PSScriptRoot '..\New-FirstOwner.ps1'
$ast = [System.Management.Automation.Language.Parser]::ParseFile($path, [ref]$null, [ref]$null)
foreach ($name in 'Invoke-KeycloakAdmin', 'Get-TemporaryAdminUsers') {
    $fn = $ast.Find({ param($n) $n -is [System.Management.Automation.Language.FunctionDefinitionAst] -and $n.Name -eq $name }, $true)
    . ([scriptblock]::Create($fn.Extent.Text))
}
function Invoke-RestMethod { Write-Output -NoEnumerate (New-Object object[] 0) }
$script:AccessToken = 'fake'
$script:AccessTokenExpiresAt = (Get-Date).AddHours(1)
$script:KeycloakBaseUrl = 'http://invalid.local'
$script:BootstrapUsernamePrefix = 'setup-'
$script:BootstrapAdminUsername = 'setup-current'

$list = @(Invoke-KeycloakAdmin -Method Get -Path '/x')
$admins = @(Get-TemporaryAdminUsers)
if ($list.Count -ne 0 -or $admins.Count -ne 0) { throw 'FAIL: empty list was counted as an item' }
Write-Host 'PASS'