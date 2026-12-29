# Sends the local signing key and its properties to the secrets of this repository's `release` environment.
# Create that environment first, see CONTRIBUTING.md. Run it yourself: it needs `gh auth login` and prints no secret.
$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot)

foreach ($file in 'meel-release.jks', 'keystore.properties') {
    if (-not (Test-Path $file)) { throw "$file is missing" }
}

[Convert]::ToBase64String([IO.File]::ReadAllBytes("$PWD\meel-release.jks")) | gh secret set KEYSTORE_BASE64 --env release
if ($LASTEXITCODE) { throw 'KEYSTORE_BASE64 was not set' }

# cmd redirects the bytes as they are; a PowerShell pipe can change them.
cmd /c 'gh secret set KEYSTORE_PROPERTIES --env release < keystore.properties'
if ($LASTEXITCODE) { throw 'KEYSTORE_PROPERTIES was not set' }

gh secret list --env release
