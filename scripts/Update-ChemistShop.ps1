$ErrorActionPreference = 'Stop'

$projectRoot = Split-Path -Parent $PSScriptRoot
$envFile = Join-Path $projectRoot '.env'
if (-not (Test-Path -LiteralPath $envFile -PathType Leaf)) {
    throw 'The .env file is missing. Create it from .env.example first.'
}

$backupSetting = Get-Content -LiteralPath $envFile |
    Where-Object { $_ -match '^\s*CHEMIST_BACKUP_HOST_PATH\s*=' } |
    Select-Object -Last 1
if (-not $backupSetting -or $backupSetting -notmatch '^\s*CHEMIST_BACKUP_HOST_PATH\s*=\s*(.+?)\s*$') {
    throw 'Set CHEMIST_BACKUP_HOST_PATH in .env to a second drive or USB folder.'
}

$backupPath = $Matches[1].Trim('"').Trim("'").Replace('/', '\')
if (-not [System.IO.Path]::IsPathRooted($backupPath) -or
    -not (Test-Path -LiteralPath $backupPath -PathType Container)) {
    throw "The external backup folder is unavailable: $backupPath"
}

$backupDrive = [System.IO.Path]::GetPathRoot([System.IO.Path]::GetFullPath($backupPath))
$systemDrive = [System.IO.Path]::GetPathRoot($env:SystemDrive)
if ($backupDrive -and $systemDrive -and $backupDrive.Equals(
        $systemDrive, [System.StringComparison]::OrdinalIgnoreCase)) {
    throw 'The backup folder must be on a second drive or USB drive, not the Windows system drive.'
}

$timestamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$containerBackup = "/var/lib/chemist-shop/backups/chemist-shop-pre-update-$timestamp.dump"

Push-Location $projectRoot
try {
    & docker compose exec -T postgres sh -c "pg_dump -U `"`$POSTGRES_USER`" -d `"`$POSTGRES_DB`" -Fc -f '$containerBackup'"
    if ($LASTEXITCODE -ne 0) {
        throw 'Pre-update database backup failed. The update was not started.'
    }
    & docker compose exec -T postgres sh -c "test -s '$containerBackup'"
    if ($LASTEXITCODE -ne 0) {
        throw 'The pre-update database backup file is missing or empty. The update was not started.'
    }
    Write-Host "Pre-update backup created on the configured external drive: $containerBackup"

    & docker compose up -d --build
    if ($LASTEXITCODE -ne 0) {
        throw "The update failed. Keep the pre-update backup for recovery: $containerBackup"
    }
    Write-Host 'Chemist Shop update completed.'
}
finally {
    Pop-Location
}
