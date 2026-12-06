[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$script:ProjectRoot = Split-Path -Parent $PSScriptRoot
$script:KeycloakBaseUrl = $null
$script:Realm = 'chemist-shop'
$script:BootstrapUsernamePrefix = 'chemist-shop-owner-setup-'
$script:BootstrapAdminUsername = $script:BootstrapUsernamePrefix + [guid]::NewGuid().ToString('N')
$script:BootstrapAdminPassword = $null
$script:AccessToken = $null
$script:AccessTokenExpiresAt = [DateTime]::MinValue
$script:BootstrapAdminId = $null
$script:CreatedOwnerId = $null
$script:OwnerProvisioned = $false
$script:BootstrapWasAttempted = $false
$ownerPassword = $null
$passwordCredential = $null
$script:InitialKeycloakWasRunning = $false
$script:PreviousBootstrapPassword = [Environment]::GetEnvironmentVariable(
    'KC_BOOTSTRAP_ADMIN_PASSWORD',
    'Process')
$script:HadPreviousBootstrapPassword = $null -ne $script:PreviousBootstrapPassword

function Invoke-Compose {
    param([string[]]$Arguments)

    Push-Location $script:ProjectRoot
    try {
        & docker compose @Arguments
        if ($LASTEXITCODE -ne 0) {
            throw 'Docker Compose reported an error.'
        }
    } finally {
        Pop-Location
    }
}

function Get-LocalConfiguration {
    $envFile = Join-Path $script:ProjectRoot '.env'
    if (-not (Test-Path -LiteralPath $envFile)) {
        throw 'The local .env file is missing. Copy .env.example to .env and set APP_SHOP_ID first.'
    }

    $settings = @{}
    $settingCounts = @{}
    foreach ($line in Get-Content -LiteralPath $envFile) {
        if ($line -match '^\s*(APP_SHOP_ID|KEYCLOAK_ISSUER_URI)\s*=\s*(.*?)\s*$') {
            $settingCounts[$Matches[1]] = 1 + [int]$settingCounts[$Matches[1]]
            $settings[$Matches[1]] = $Matches[2].Trim('"').Trim("'").Trim()
        }
    }
    if ($settingCounts['APP_SHOP_ID'] -gt 1 -or $settingCounts['KEYCLOAK_ISSUER_URI'] -gt 1) {
        throw 'The local .env file has duplicate APP_SHOP_ID or KEYCLOAK_ISSUER_URI entries. Keep only one of each.'
    }

    $shopId = $settings['APP_SHOP_ID']
    if (-not [string]::IsNullOrWhiteSpace($shopId) -and
        $shopId -notmatch '^(replace|your|example|todo|change-me)' -and
        $shopId.Length -gt 128) {
        throw 'APP_SHOP_ID in .env cannot be longer than 128 characters.'
    }
    if ($shopId -match '^(replace|your|example|todo|change-me)') {
        $shopId = $null
    }

    $issuerUriText = $settings['KEYCLOAK_ISSUER_URI']
    if ([string]::IsNullOrWhiteSpace($issuerUriText)) {
        $issuerUriText = 'http://127.0.0.1:8081/realms/chemist-shop'
    }
    $issuerUri = $null
    if (-not [uri]::TryCreate($issuerUriText, [UriKind]::Absolute, [ref]$issuerUri) -or
        $issuerUri.Scheme -ne 'http' -or
        -not $issuerUri.IsLoopback -or
        $issuerUri.AbsolutePath.TrimEnd('/') -ne '/realms/chemist-shop') {
        throw 'KEYCLOAK_ISSUER_URI must point to the local chemist-shop realm over loopback HTTP.'
    }

    return @{
        ShopId = $shopId
        KeycloakBaseUrl = $issuerUri.GetLeftPart([UriPartial]::Authority)
    }
}

function Initialize-ShopId {
    param([string]$ConfiguredShopId)

    if ($ConfiguredShopId) {
        return $ConfiguredShopId
    }

    $envFile = Join-Path $script:ProjectRoot '.env'
    $lines = @(Get-Content -LiteralPath $envFile)
    $matchingLines = @()
    for ($index = 0; $index -lt $lines.Count; $index++) {
        if ($lines[$index] -match '^\s*APP_SHOP_ID\s*=') {
            $matchingLines += $index
        }
    }
    if ($matchingLines.Count -gt 1) {
        throw 'The local .env file has duplicate APP_SHOP_ID entries. Keep only one.'
    }

    $newShopId = [guid]::NewGuid().ToString()
    if ($matchingLines.Count -eq 1) {
        $lines[$matchingLines[0]] = "APP_SHOP_ID=$newShopId"
    } else {
        $lines += "APP_SHOP_ID=$newShopId"
    }
    [IO.File]::WriteAllLines($envFile, $lines, (New-Object Text.UTF8Encoding($false)))
    return $newShopId
}

function Read-ConfirmedOwnerPassword {
    while ($true) {
        $firstSecure = Read-Host 'Owner password (minimum 8 characters; input is hidden)' -AsSecureString
        $secondSecure = Read-Host 'Re-enter the owner password to confirm (input is hidden)' -AsSecureString

        if ($firstSecure.Length -lt 8) {
            $firstSecure.Dispose()
            $secondSecure.Dispose()
            Write-Host 'That password is shorter than 8 characters. Please try again.'
            continue
        }

        $firstPointer = [IntPtr]::Zero
        $secondPointer = [IntPtr]::Zero
        $firstPlain = $null
        $secondPlain = $null
        try {
            $firstPointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($firstSecure)
            $secondPointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secondSecure)
            $firstPlain = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($firstPointer)
            $secondPlain = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($secondPointer)
            if ([string]::Equals($firstPlain, $secondPlain, [StringComparison]::Ordinal)) {
                return $firstPlain
            }
        } finally {
            if ($firstPointer -ne [IntPtr]::Zero) {
                [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($firstPointer)
            }
            if ($secondPointer -ne [IntPtr]::Zero) {
                [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($secondPointer)
            }
            $secondPlain = $null
            $firstSecure.Dispose()
            $secondSecure.Dispose()
        }

        $firstPlain = $null
        Write-Host 'The passwords did not match. Please try again.'
    }
}

function Wait-ForKeycloak {
    $metadataUrl = "$script:KeycloakBaseUrl/realms/$script:Realm/.well-known/openid-configuration"
    for ($attempt = 0; $attempt -lt 60; $attempt++) {
        try {
            $null = Invoke-RestMethod -Uri $metadataUrl -Method Get -TimeoutSec 2
            return
        } catch {
            Start-Sleep -Seconds 2
        }
    }
    throw 'Keycloak did not become ready. Check `docker compose ps` and `docker compose logs keycloak`, then rerun setup.'
}

function Get-AdminAccessToken {
    $tokenUrl = "$script:KeycloakBaseUrl/realms/master/protocol/openid-connect/token"
    $form = @{
        grant_type = 'password'
        client_id  = 'admin-cli'
        username   = $script:BootstrapAdminUsername
        password   = $script:BootstrapAdminPassword
    }
    try {
        $response = Invoke-RestMethod -Uri $tokenUrl -Method Post `
            -ContentType 'application/x-www-form-urlencoded' -Body $form
        $script:AccessTokenExpiresAt = (Get-Date).AddSeconds([double]$response.expires_in)
        return $response.access_token
    } catch {
        throw 'Could not authenticate the one-time setup administrator. No account credentials were displayed.'
    } finally {
        $form.password = $null
    }
}

function Invoke-KeycloakAdmin {
    param(
        [Parameter(Mandatory = $true)][ValidateSet('Get', 'Post', 'Put', 'Delete')][string]$Method,
        [Parameter(Mandatory = $true)][string]$Path,
        [object]$Body
    )

    if (-not $script:AccessToken -or $script:AccessTokenExpiresAt -le (Get-Date).AddSeconds(15)) {
        $script:AccessToken = Get-AdminAccessToken
    }

    $request = @{
        Uri     = "$script:KeycloakBaseUrl$Path"
        Method  = $Method
        Headers = @{ Authorization = "Bearer $script:AccessToken" }
        TimeoutSec = 20
    }
    if ($PSBoundParameters.ContainsKey('Body')) {
        $request.ContentType = 'application/json'
        $request.Body = ConvertTo-Json -InputObject $Body -Depth 12 -Compress
    }
    try {
        $response = Invoke-RestMethod @request
        return $response
    } catch {
        throw "Keycloak setup request failed ($Method $Path). Credentials were not displayed."
    } finally {
        if ($request.ContainsKey('Body')) {
            $request.Body = $null
        }
    }
}

function Get-TemporaryAdminUsers {
    $users = @()
    $first = 0
    $pageSize = 100
    do {
        $page = @(Invoke-KeycloakAdmin -Method Get `
            -Path "/admin/realms/master/users?first=$first&max=$pageSize")
        $users += $page
        $first += $pageSize
    } while ($page.Count -eq $pageSize)
    return $users | Where-Object {
        $_.username -like "$script:BootstrapUsernamePrefix*" -and
        $_.username -ne $script:BootstrapAdminUsername
    }
}

function Remove-TemporaryAdmin {
    if (-not $script:AccessToken) {
        $script:AccessToken = Get-AdminAccessToken
    }
    if (-not $script:BootstrapAdminId) {
        $bootstrapUsers = @(Invoke-KeycloakAdmin -Method Get `
            -Path "/admin/realms/master/users?username=$([uri]::EscapeDataString($script:BootstrapAdminUsername))&exact=true")
        if ($bootstrapUsers.Count -gt 0) {
            $script:BootstrapAdminId = $bootstrapUsers[0].id
        }
    }
    if ($script:BootstrapAdminId) {
        Invoke-KeycloakAdmin -Method Delete `
            -Path "/admin/realms/master/users/$($script:BootstrapAdminId)"
        $script:BootstrapAdminId = $null
    }
}

try {
    Push-Location $script:ProjectRoot
    try {
        if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
            throw 'Docker Desktop with Docker Compose is required.'
        }

        $configuration = Get-LocalConfiguration
        $shopId = $configuration.ShopId
        $script:KeycloakBaseUrl = $configuration.KeycloakBaseUrl
        $runningServices = @(docker compose ps --status running --services)
        if ($LASTEXITCODE -ne 0 -or $runningServices -notcontains 'keycloak' -or
            $runningServices -notcontains 'keycloak-db') {
            throw 'Start Keycloak and its database first with `docker compose up -d keycloak-db keycloak`.'
        }

        Wait-ForKeycloak
        Write-Host 'This setup briefly stops Keycloak, creates an automatically generated temporary admin account,'
        Write-Host 'creates the first OWNER account if none exists, then removes that temporary admin account.'
        Write-Host 'It does not change an existing owner. The Keycloak login page will be briefly unavailable.'
        $confirmation = Read-Host 'Continue? Type Y to continue'
        if ($confirmation -cne 'Y') {
            Write-Host 'Setup cancelled. No account was created.'
            return
        }

        $randomBytes = New-Object byte[] 32
        $randomGenerator = [Security.Cryptography.RandomNumberGenerator]::Create()
        try {
            $randomGenerator.GetBytes($randomBytes)
            $script:BootstrapAdminPassword = [Convert]::ToBase64String($randomBytes).TrimEnd('=').Replace('+', '-').Replace('/', '_')
        } finally {
            [Array]::Clear($randomBytes, 0, $randomBytes.Length)
            $randomGenerator.Dispose()
        }
        $env:KC_BOOTSTRAP_ADMIN_PASSWORD = $script:BootstrapAdminPassword

        $script:InitialKeycloakWasRunning = $true
        Invoke-Compose -Arguments @('stop', 'keycloak')
        $script:BootstrapWasAttempted = $true
        Invoke-Compose -Arguments @(
            'run', '--rm', '--no-deps', '-e', 'KC_BOOTSTRAP_ADMIN_PASSWORD',
            'keycloak', 'bootstrap-admin', 'user',
            '--username', $script:BootstrapAdminUsername,
            '--password:env', 'KC_BOOTSTRAP_ADMIN_PASSWORD'
        )
        Invoke-Compose -Arguments @('up', '-d', 'keycloak')
        Wait-ForKeycloak
        $script:AccessToken = Get-AdminAccessToken

        foreach ($staleAdmin in @(Get-TemporaryAdminUsers)) {
            Invoke-KeycloakAdmin -Method Delete `
                -Path "/admin/realms/master/users/$($staleAdmin.id)"
        }

        $ownerRole = Invoke-KeycloakAdmin -Method Get `
            -Path "/admin/realms/$script:Realm/roles/OWNER"
        if (-not $ownerRole.id) {
            throw 'The OWNER realm role is missing. Re-import or repair the project realm configuration first.'
        }

        $owners = @(Invoke-KeycloakAdmin -Method Get `
            -Path "/admin/realms/$script:Realm/roles/OWNER/users?first=0&max=2")
        if ($owners.Count -gt 0) {
            Write-Host 'An OWNER account already exists. No new owner was created.'
            return
        }

        $shopId = Initialize-ShopId -ConfiguredShopId $shopId
        $username = (Read-Host 'Choose the first owner username (used on the Keycloak sign-in page)').Trim()
        if ([string]::IsNullOrWhiteSpace($username) -or $username.Length -gt 255) {
            throw 'The username must contain between 1 and 255 characters.'
        }

        $existingUsers = @(Invoke-KeycloakAdmin -Method Get `
            -Path "/admin/realms/$script:Realm/users?username=$([uri]::EscapeDataString($username))&exact=true")
        if ($existingUsers.Count -gt 0) {
            throw 'That username already exists in the realm. No account was changed; choose another username or ask for help.'
        }

        $ownerPassword = Read-ConfirmedOwnerPassword
        $newOwner = @{
            username  = $username
            enabled   = $false
            attributes = @{ shop_id = @($shopId) }
        }
        Invoke-KeycloakAdmin -Method Post -Path "/admin/realms/$script:Realm/users" -Body $newOwner
        $createdUsers = @(Invoke-KeycloakAdmin -Method Get `
            -Path "/admin/realms/$script:Realm/users?username=$([uri]::EscapeDataString($username))&exact=true")
        if ($createdUsers.Count -ne 1) {
            throw 'Keycloak did not return exactly one newly created owner account.'
        }
        $script:CreatedOwnerId = $createdUsers[0].id

        $passwordCredential = @{
            type      = 'password'
            value     = $ownerPassword
            temporary = $false
        }
        Invoke-KeycloakAdmin -Method Put `
            -Path "/admin/realms/$script:Realm/users/$($script:CreatedOwnerId)/reset-password" `
            -Body $passwordCredential
        $ownerRoleMapping = @{
            id          = $ownerRole.id
            name        = $ownerRole.name
            composite   = $ownerRole.composite
            clientRole  = $ownerRole.clientRole
            containerId = $ownerRole.containerId
        }
        Invoke-KeycloakAdmin -Method Post `
            -Path "/admin/realms/$script:Realm/users/$($script:CreatedOwnerId)/role-mappings/realm" `
            -Body @($ownerRoleMapping)

        $ownerRepresentation = Invoke-KeycloakAdmin -Method Get `
            -Path "/admin/realms/$script:Realm/users/$($script:CreatedOwnerId)"
        $ownerRepresentation.enabled = $true
        Invoke-KeycloakAdmin -Method Put `
            -Path "/admin/realms/$script:Realm/users/$($script:CreatedOwnerId)" `
            -Body $ownerRepresentation

        $verifiedOwner = Invoke-KeycloakAdmin -Method Get `
            -Path "/admin/realms/$script:Realm/users/$($script:CreatedOwnerId)"
        $verifiedRoles = @(Invoke-KeycloakAdmin -Method Get `
            -Path "/admin/realms/$script:Realm/users/$($script:CreatedOwnerId)/role-mappings/realm")
        if (-not $verifiedOwner.enabled -or
            @($verifiedOwner.attributes.shop_id) -notcontains $shopId -or
            @($verifiedRoles | ForEach-Object { $_.name }) -notcontains 'OWNER') {
            throw 'Owner setup did not pass its final role, shop ID, and enabled-account checks.'
        }

        $script:OwnerProvisioned = $true
        $ownerPassword = $null
        $passwordCredential.value = $null
        Write-Host 'First owner created and verified. The password was not displayed or saved.'
        Write-Host "Sign in at http://127.0.0.1:5173/ with username '$username' and the password you entered."
    } finally {
        Pop-Location
    }
} catch {
    Write-Error $_.Exception.Message
    throw
} finally {
    if ($script:BootstrapAdminPassword) {
        if ($script:InitialKeycloakWasRunning -and $script:BootstrapWasAttempted) {
            try {
                $services = @(docker compose ps --status running --services)
                if ($LASTEXITCODE -eq 0 -and $services -notcontains 'keycloak') {
                    Invoke-Compose -Arguments @('up', '-d', 'keycloak')
                }
                Wait-ForKeycloak
                if (-not $script:AccessToken) {
                    $script:AccessToken = Get-AdminAccessToken
                }
            } catch {
                Write-Warning "Temporary setup-admin cleanup could not be confirmed. Keep Keycloak local and running; rerun this script to clean up setup accounts. Diagnostic: $($_.Exception.Message)"
            }
        }
    }

    if ($script:CreatedOwnerId -and -not $script:OwnerProvisioned -and $script:AccessToken) {
        try {
            Invoke-KeycloakAdmin -Method Delete `
                -Path "/admin/realms/$script:Realm/users/$($script:CreatedOwnerId)"
            Write-Warning 'Incomplete owner setup was rolled back; no partial owner account was left enabled.'
        } catch {
            Write-Warning 'Could not remove the incomplete owner account. It remains disabled; rerun setup or ask for help.'
        }
    }

    if ($script:BootstrapAdminPassword -and
        $script:InitialKeycloakWasRunning -and
        $script:BootstrapWasAttempted) {
        try {
            Remove-TemporaryAdmin
        } catch {
            Write-Warning "Temporary setup-admin cleanup could not be confirmed. Keep Keycloak local and running; rerun this script to clean up setup accounts. Diagnostic: $($_.Exception.Message)"
        }
    }

    if ($script:HadPreviousBootstrapPassword) {
        $env:KC_BOOTSTRAP_ADMIN_PASSWORD = $script:PreviousBootstrapPassword
    } else {
        Remove-Item Env:\KC_BOOTSTRAP_ADMIN_PASSWORD -ErrorAction SilentlyContinue
    }
    $script:BootstrapAdminPassword = $null
    $script:AccessToken = $null
    $script:AccessTokenExpiresAt = [DateTime]::MinValue
    $script:PreviousBootstrapPassword = $null
    $ownerPassword = $null
    if ($passwordCredential) {
        $passwordCredential.value = $null
    }
}
