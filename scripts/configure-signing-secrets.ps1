# Configure the existing SlimBox Pulse signing key as GitHub Actions secrets.
# Run from a trusted Windows machine with Git, PowerShell, and GitHub CLI installed.
# This script never prints the keystore bytes or passwords.

$ErrorActionPreference = "Stop"
$Repository = "SoulShadow007/ShadowLauncher"
$SigningCommit = "2f2ee2b67afc8831a46733ac6b8dae1da24981bc"
$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$KeystorePath = Join-Path $RepoRoot "keystore\pulse.jks"

if (-not (Test-Path -LiteralPath $KeystorePath -PathType Leaf)) {
    throw "Keystore file not found: $KeystorePath"
}
if (-not (Get-Command gh -ErrorAction SilentlyContinue)) {
    throw "GitHub CLI (gh) is required. Install it from https://cli.github.com/ and run 'gh auth login'."
}
if (-not (Get-Command git -ErrorAction SilentlyContinue)) {
    throw "Git is required."
}

gh auth status --hostname github.com
if ($LASTEXITCODE -ne 0) { throw "GitHub CLI is not authenticated." }

$gradleSource = git -C $RepoRoot show "${SigningCommit}:app/build.gradle.kts"
if ($LASTEXITCODE -ne 0) { throw "Could not read the historical signing configuration." }
$gradleText = $gradleSource -join "`n"

$storeMatch = [regex]::Match($gradleText, 'storePassword\s*=\s*"([^"]+)"')
$keyMatch = [regex]::Match($gradleText, 'keyPassword\s*=\s*"([^"]+)"')
$aliasMatch = [regex]::Match($gradleText, 'keyAlias\s*=\s*"([^"]+)"')

if (-not $storeMatch.Success -or -not $keyMatch.Success -or -not $aliasMatch.Success) {
    throw "Could not safely identify the historical signing settings. No secrets were changed."
}

$storePassword = $storeMatch.Groups[1].Value
$keyPassword = $keyMatch.Groups[1].Value
$keyAlias = $aliasMatch.Groups[1].Value
$base64 = [Convert]::ToBase64String([IO.File]::ReadAllBytes($KeystorePath))

try {
    $base64 | gh secret set KEYSTORE_BASE64 --repo $Repository
    if ($LASTEXITCODE -ne 0) { throw "Failed to set KEYSTORE_BASE64." }

    $storePassword | gh secret set KEYSTORE_PASSWORD --repo $Repository
    if ($LASTEXITCODE -ne 0) { throw "Failed to set KEYSTORE_PASSWORD." }

    $keyPassword | gh secret set KEY_PASSWORD --repo $Repository
    if ($LASTEXITCODE -ne 0) { throw "Failed to set KEY_PASSWORD." }

    $keyAlias | gh secret set KEY_ALIAS --repo $Repository
    if ($LASTEXITCODE -ne 0) { throw "Failed to set KEY_ALIAS." }
}
finally {
    $base64 = $null
    $storePassword = $null
    $keyPassword = $null
    $gradleText = $null
    $gradleSource = $null
}

$secretNames = gh secret list --repo $Repository --json name --jq '.[].name'
if ($LASTEXITCODE -ne 0) { throw "Secrets were submitted, but their names could not be verified." }

$required = @("KEYSTORE_BASE64", "KEYSTORE_PASSWORD", "KEY_PASSWORD", "KEY_ALIAS")
$missing = @($required | Where-Object { $_ -notin $secretNames })
if ($missing.Count -gt 0) {
    throw "Missing repository secrets: $($missing -join ', ')"
}

Write-Host "Signing secrets are configured. Secret values were not displayed."
