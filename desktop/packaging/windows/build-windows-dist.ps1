<#
.SYNOPSIS
    Builds standalone Windows x64 Portable ZIP and Inno Setup 6 Installer
    for VÆLITH 1.2.0 «نيون» (Kotlin + Compose Multiplatform Desktop).
#>
param(
    [string]$Version = "1.2.0",
    [switch]$SkipGradleBuild
)

$ErrorActionPreference = "Stop"

$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$repoRoot = (Resolve-Path (Join-Path $scriptDir "..\..\..")).Path
$desktopDir = Join-Path $repoRoot "desktop"
$appImageDir = Join-Path $desktopDir "build\compose\binaries\main\app\Vaelith"
$releaseAssetsDir = Join-Path $desktopDir "build\release-assets"
$portableStageDir = Join-Path $desktopDir "build\portable-stage\Vaelith-v$Version-Neon-Portable"

Push-Location $repoRoot
try {
    if (-not $SkipGradleBuild) {
        Write-Host "=== Building standalone VÆLITH app-image via Gradle + jpackage ==="
        & .\gradlew.bat :desktop:createDistributable --no-daemon
        if ($LASTEXITCODE -ne 0) { throw "Gradle :desktop:createDistributable failed with exit code $LASTEXITCODE" }
    }

    if (-not (Test-Path (Join-Path $appImageDir "Vaelith.exe"))) {
        throw "Expected Vaelith.exe not found in $appImageDir"
    }

    function Resolve-SignTool {
        $cmd = Get-Command signtool.exe -ErrorAction SilentlyContinue
        if ($cmd) { return $cmd.Source }
        $kitsRoot = Join-Path ${env:ProgramFiles(x86)} "Windows Kits\10\bin"
        if (Test-Path $kitsRoot) {
            $found = Get-ChildItem -Path $kitsRoot -Recurse -Filter "signtool.exe" -ErrorAction SilentlyContinue |
                Where-Object { $_.FullName -match '\\x64\\signtool\.exe$' } |
                Sort-Object FullName -Descending |
                Select-Object -First 1
            if ($found) { return $found.FullName }
        }
        return $null
    }

    # Optional Authenticode signing of Vaelith.exe when WIN_SIGNING_CERT_B64 is provided
    $signCertPath = $null
    $signtoolPath = $null
    if ($env:WIN_SIGNING_CERT_B64 -and $env:WIN_SIGNING_CERT_PASSWORD) {
        Write-Host "=== Signing Vaelith.exe with Authenticode ==="
        $signtoolPath = Resolve-SignTool
        if (-not $signtoolPath) {
            throw "WIN_SIGNING_CERT_B64 is configured, but signtool.exe was not found on PATH or under Windows Kits 10."
        }
        $signCertPath = Join-Path $env:TEMP "vaelith-win-sign.pfx"
        [System.IO.File]::WriteAllBytes($signCertPath, [System.Convert]::FromBase64String($env:WIN_SIGNING_CERT_B64))
        & $signtoolPath sign /fd SHA256 /tr http://timestamp.digicert.com /td SHA256 /f $signCertPath /p $env:WIN_SIGNING_CERT_PASSWORD (Join-Path $appImageDir "Vaelith.exe")
        if ($LASTEXITCODE -ne 0) { throw "signtool failed on Vaelith.exe" }
    }

    New-Item -ItemType Directory -Path $releaseAssetsDir -Force | Out-Null

    # 1. Build Portable ZIP with portable.flag + README-Portable.txt
    if (Test-Path $portableStageDir) { Remove-Item $portableStageDir -Recurse -Force }
    New-Item -ItemType Directory -Path $portableStageDir -Force | Out-Null
    Copy-Item (Join-Path $appImageDir "*") $portableStageDir -Recurse -Force

    $utf8NoBom = New-Object System.Text.UTF8Encoding($false)
    [System.IO.File]::WriteAllText(
        (Join-Path $portableStageDir "portable.flag"),
        "VÆLITH $Version Neon Portable Mode — Vault stored in ./VaelithData`n",
        $utf8NoBom
    )
    Copy-Item (Join-Path $scriptDir "README-Portable.txt") (Join-Path $portableStageDir "README-Portable.txt") -Force

    $portableZip = Join-Path $releaseAssetsDir "vaelith-v$Version-windows-x64-portable.zip"
    if (Test-Path $portableZip) { Remove-Item $portableZip -Force }
    Compress-Archive -Path (Join-Path $portableStageDir "*") -DestinationPath $portableZip -Force
    Write-Host "Created Portable ZIP: $portableZip"

    # 2. Compile Brand-New Inno Setup 6 Installer (Vaelith-<Version>-Neon-Setup.exe)
    $isccCmd = Get-Command iscc.exe -ErrorAction SilentlyContinue
    if (-not $isccCmd) {
        $defaultIscc = "C:\Program Files (x86)\Inno Setup 6\ISCC.exe"
        if (Test-Path $defaultIscc) { $isccPath = $defaultIscc } else { $isccPath = $null }
    } else {
        $isccPath = $isccCmd.Source
    }

    if ($isccPath) {
        Write-Host "=== Compiling VÆLITH Inno Setup 6 Installer ==="
        $issFile = Join-Path $scriptDir "vaelith-setup.iss"
        & $isccPath "/DMyAppVersion=$Version" "/DSourceAppDir=$appImageDir" "/DOutputDistDir=$releaseAssetsDir" $issFile
        if ($LASTEXITCODE -ne 0) { throw "ISCC failed with exit code $LASTEXITCODE" }

        $setupExe = Join-Path $releaseAssetsDir "Vaelith-$Version-Neon-Setup.exe"
        if ($signCertPath -and $signtoolPath -and (Test-Path $setupExe)) {
            & $signtoolPath sign /fd SHA256 /tr http://timestamp.digicert.com /td SHA256 /f $signCertPath /p $env:WIN_SIGNING_CERT_PASSWORD $setupExe
            if ($LASTEXITCODE -ne 0) { throw "signtool failed on Setup EXE" }
        }
    } else {
        Write-Warning "Inno Setup 6 (iscc.exe) not installed locally; Portable ZIP built cleanly. CI windows-latest builds Setup EXE automatically."
    }

    # 3. Emit SHA256SUMS.txt for all produced Windows assets
    $sumsLines = @()
    Get-ChildItem -Path $releaseAssetsDir -File | Where-Object { $_.Name -ne "SHA256SUMS.txt" } | ForEach-Object {
        $hash = (Get-FileHash -Algorithm SHA256 $_.FullName).Hash.ToLowerInvariant()
        $sumsLines += "$hash  $($_.Name)"
        Write-Host "$($_.Name) | $($_.Length) bytes | SHA256=$hash"
    }
    [System.IO.File]::WriteAllText((Join-Path $releaseAssetsDir "SHA256SUMS.txt"), ($sumsLines -join "`n") + "`n", $utf8NoBom)
} finally {
    if ($signCertPath -and (Test-Path $signCertPath)) {
        Remove-Item $signCertPath -Force -ErrorAction SilentlyContinue
    }
    Pop-Location
}
