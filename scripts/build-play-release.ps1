#Requires -Version 5.1
<#
.SYNOPSIS
    建置並驗證 Google Play 上架用 Release AAB 與 APK。
.DESCRIPTION
    自動執行單元測試、Lint Vital、R8 混淆 Release 建置，並驗證 AAB 內含
    proguard.map、16 KB 分頁對齊及正式簽章。
.PARAMETER AllowUnsigned
    允許在尚未設定 keystore.properties / SIGNING_* 時以未簽章模式驗證建置產物。
#>
[CmdletBinding()]
param(
    [switch]$AllowUnsigned
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

function Resolve-JavaHome {
    if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME "bin\java.exe"))) {
        return $env:JAVA_HOME
    }
    foreach ($candidate in @(
        "C:\Program Files\Android\openjdk\jdk-21.0.8",
        "C:\Program Files\Android\Android Studio\jbr"
    )) {
        if (Test-Path (Join-Path $candidate "bin\java.exe")) {
            return $candidate
        }
    }
    throw "找不到可用的 JDK（請設定 JAVA_HOME）。"
}

function Resolve-AndroidHome {
    param([string]$AndroidDir)
    if ($env:ANDROID_HOME -and (Test-Path $env:ANDROID_HOME)) {
        return $env:ANDROID_HOME
    }
    $localProps = Join-Path $AndroidDir "local.properties"
    if (Test-Path $localProps) {
        $line = Get-Content $localProps | Where-Object { $_ -match '^sdk\.dir=' } | Select-Object -First 1
        if ($line) {
            $raw = ($line -replace '^sdk\.dir=', '').Trim()
            $unescaped = $raw -replace '\\\\', '\' -replace '\\:', ':'
            if (Test-Path $unescaped) {
                return $unescaped
            }
        }
    }
    foreach ($candidate in @(
        "C:\Program Files (x86)\Android\android-sdk",
        (Join-Path $env:LOCALAPPDATA "Android\Sdk")
    )) {
        if ($candidate -and (Test-Path $candidate)) {
            return $candidate
        }
    }
    throw "找不到 Android SDK（請設定 ANDROID_HOME 或 android/local.properties）。"
}

function Test-HasSigningConfig {
    param([string]$AndroidDir)
    $propsFile = Join-Path $AndroidDir "keystore.properties"
    if (Test-Path $propsFile) {
        $map = @{}
        foreach ($line in Get-Content $propsFile) {
            if ($line -match '^\s*#' -or $line -notmatch '=') { continue }
            $idx = $line.IndexOf('=')
            $k = $line.Substring(0, $idx).Trim()
            $v = $line.Substring($idx + 1).Trim()
            $map[$k] = $v
        }
        if ($map["storeFile"] -and $map["storePassword"] -and $map["keyAlias"] -and $map["keyPassword"]) {
            return $true
        }
    }
    return [bool]($env:SIGNING_STORE_FILE -and $env:SIGNING_STORE_PASSWORD -and $env:SIGNING_KEY_ALIAS -and $env:SIGNING_KEY_PASSWORD)
}

function Verify-AabQuality {
    param([Parameter(Mandatory = $true)][string]$AabPath)
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $zip = [System.IO.Compression.ZipFile]::OpenRead($AabPath)
    try {
        $mapEntry = $zip.GetEntry("BUNDLE-METADATA/com.android.tools.build.obfuscation/proguard.map")
        if (-not $mapEntry) {
            throw "AAB 缺少 R8 mapping 檔 (BUNDLE-METADATA/com.android.tools.build.obfuscation/proguard.map)。"
        }
        Write-Host ("[OK] AAB 內含 R8 proguard.map ({0:N0} bytes)" -f $mapEntry.Length) -ForegroundColor Green

        $so64Entries = @($zip.Entries | Where-Object { $_.FullName -match '^base/lib/(arm64-v8a|x86_64)/.+\.so$' })
        if ($so64Entries.Count -eq 0) {
            Write-Host "[OK] AAB 不含 64-bit 原生 .so 函式庫，免除 16 KB ELF 對齊風險" -ForegroundColor Green
        } else {
            foreach ($entry in $so64Entries) {
                $ms = New-Object System.IO.MemoryStream
                $stream = $entry.Open()
                try { $stream.CopyTo($ms) } finally { $stream.Dispose() }
                $bytes = $ms.ToArray()
                $ms.Dispose()
                if ($bytes.Length -lt 64 -or $bytes[0] -ne 0x7F -or $bytes[1] -ne 0x45 -or $bytes[2] -ne 0x4C -or $bytes[3] -ne 0x46 -or $bytes[4] -ne 2) {
                    throw "$($entry.FullName) 不是有效的 64-bit ELF 檔案。"
                }
                $phoff = [BitConverter]::ToUInt64($bytes, 0x20)
                $phentsize = [BitConverter]::ToUInt16($bytes, 0x36)
                $phnum = [BitConverter]::ToUInt16($bytes, 0x38)
                $loads = @()
                for ($i = 0; $i -lt $phnum; $i++) {
                    $off = [int]($phoff + $i * $phentsize)
                    $pType = [BitConverter]::ToUInt32($bytes, $off)
                    if ($pType -eq 1) {
                        $pAlign = [BitConverter]::ToUInt64($bytes, $off + 48)
                        $loads += $pAlign
                        if ($pAlign -lt 0x4000 -or ($pAlign % 0x4000) -ne 0) {
                            throw "$($entry.FullName) PT_LOAD p_align=0x$($pAlign.ToString('X')) 未符合 16 KB (0x4000) 對齊！"
                        }
                    }
                }
                $alignText = ($loads | ForEach-Object { "0x{0:X}" -f $_ }) -join ", "
                Write-Host "[OK] 16 KB 對齊通過：$($entry.FullName) (PT_LOAD=$alignText)" -ForegroundColor Green
            }
        }
    } finally {
        $zip.Dispose()
    }
}

$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$AndroidDir = Join-Path $RepoRoot "android"
$env:JAVA_HOME = Resolve-JavaHome
$env:ANDROID_HOME = Resolve-AndroidHome -AndroidDir $AndroidDir

$HasSigning = Test-HasSigningConfig -AndroidDir $AndroidDir
if (-not $HasSigning -and -not $AllowUnsigned) {
    Write-Host "尚未偵測到 Release 簽章設定（android/keystore.properties 或 SIGNING_* 環境變數）。" -ForegroundColor Yellow
    Write-Host "請先執行：.\scripts\setup-play-upload-key.ps1" -ForegroundColor Cyan
    Write-Host "若僅需先驗證未簽章建置與 16 KB 對齊，可加上參數：.\scripts\build-play-release.ps1 -AllowUnsigned" -ForegroundColor DarkGray
    exit 1
}

Write-Host "=== Google Play Release 建置與檢查 ===" -ForegroundColor Cyan
Write-Host "JAVA_HOME    = $env:JAVA_HOME"
Write-Host "ANDROID_HOME = $env:ANDROID_HOME"
Write-Host "Signing Mode = $(if ($HasSigning) { 'Signed (正式簽章)' } else { 'Unsigned (未簽章測試)' })"
Write-Host ""

Push-Location $AndroidDir
try {
    & .\gradlew.bat testDebugUnitTest lintVitalRelease bundleRelease assembleRelease --no-daemon
    if ($LASTEXITCODE -ne 0) {
        throw "Gradle 建置或測試失敗（exit code $LASTEXITCODE）。"
    }
} finally {
    Pop-Location
}

$AabPath = Join-Path $AndroidDir "app\build\outputs\bundle\release\app-release.aab"
if (-not (Test-Path $AabPath)) {
    throw "找不到輸出的 AAB 檔案：$AabPath"
}

Write-Host ""
Verify-AabQuality -AabPath $AabPath

$SignedApk = Join-Path $AndroidDir "app\build\outputs\apk\release\app-release.apk"
$UnsignedApk = Join-Path $AndroidDir "app\build\outputs\apk\release\app-release-unsigned.apk"
$ApkPath = if ($HasSigning -and (Test-Path $SignedApk)) { $SignedApk } elseif (Test-Path $UnsignedApk) { $UnsignedApk } else { $null }

if ($HasSigning) {
    $Jarsigner = Join-Path $env:JAVA_HOME "bin\jarsigner.exe"
    if (-not (Test-Path $Jarsigner)) {
        throw "找不到 jarsigner.exe：$Jarsigner"
    }
    $jarOutput = & $Jarsigner -verify -verbose -certs $AabPath
    if ($LASTEXITCODE -ne 0 -or -not ($jarOutput -match 'jar verified\.')) {
        throw "AAB 簽章驗證失敗：$AabPath"
    }
    Write-Host "[OK] AAB 簽章驗證通過 (jarsigner verified)" -ForegroundColor Green

    if ($ApkPath) {
        $Apksigner = Join-Path $env:ANDROID_HOME "build-tools\36.1.0\apksigner.bat"
        if (-not (Test-Path $Apksigner)) {
            $Apksigner = Get-ChildItem (Join-Path $env:ANDROID_HOME "build-tools") -Filter "apksigner.bat" -Recurse -ErrorAction SilentlyContinue |
                Sort-Object FullName -Descending | Select-Object -First 1 -ExpandProperty FullName
        }
        if ($Apksigner -and (Test-Path $Apksigner)) {
            & $Apksigner verify --verbose $ApkPath | Out-Null
            if ($LASTEXITCODE -ne 0) {
                throw "Release APK apksigner 驗證失敗：$ApkPath"
            }
            Write-Host "[OK] Release APK 簽章驗證通過 (apksigner verified)" -ForegroundColor Green
        }
    }
} else {
    Write-Host "[INFO] 本次為 -AllowUnsigned 模式，略過 AAB/APK 簽章驗證；上傳 Google Play 前請先完成簽章。" -ForegroundColor Yellow
}

Write-Host ""
Write-Host "=== 最終產物摘要 ===" -ForegroundColor Cyan
foreach ($artifact in @($AabPath, $ApkPath)) {
    if ($artifact -and (Test-Path $artifact)) {
        $item = Get-Item $artifact
        $hash = (Get-FileHash $artifact -Algorithm SHA256).Hash
        Write-Host ("- {0}" -f $item.FullName)
        Write-Host ("  Size: {0:N2} MB ({1:N0} bytes) | SHA-256: {2}" -f ($item.Length / 1MB), $item.Length, $hash)
    }
}
