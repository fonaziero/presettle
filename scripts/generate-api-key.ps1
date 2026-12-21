<#
.SYNOPSIS
Generates a Presettle screening API key and its SHA-256 hash.

.DESCRIPTION
PowerShell equivalent of scripts/generate-api-key.sh.
See docs/adr/0009-screening-api-authentication-with-api-keys.md.

Key format: "pst_" followed by 32 cryptographically random bytes (256 bits)
encoded as base64url without padding (43 characters).
The hash is the SHA-256 of the whole key, including the prefix, in lowercase hex.

Never commit the key, paste it into tickets or chats, or pass it on a command line.
#>
[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'

$bytes = New-Object byte[] 32
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
try {
    $rng.GetBytes($bytes)
} finally {
    $rng.Dispose()
}

$random = [Convert]::ToBase64String($bytes).TrimEnd('=').Replace('+', '-').Replace('/', '_')
$key = "pst_$random"

$sha256 = [System.Security.Cryptography.SHA256]::Create()
try {
    $hashBytes = $sha256.ComputeHash([System.Text.Encoding]::UTF8.GetBytes($key))
} finally {
    $sha256.Dispose()
}
$hash = -join ($hashBytes | ForEach-Object { $_.ToString('x2') })

Write-Output "key   $key"
Write-Output "hash  $hash"
