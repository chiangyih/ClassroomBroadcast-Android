#Requires -Version 5.1
<#
.SYNOPSIS
    互動式建立 Google Play Upload Key（PKCS12 .jks）並產生 android/keystore.properties。
.DESCRIPTION
    密碼僅於本機終端機以 SecureString 讀取並傳遞給 keytool 與寫入受 .gitignore 排除的
    android/keystore.properties，不會顯示於螢幕、紀錄檔或對話中。
#>
[CmdletBinding()]
param()

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

function Unwrap-SecureString {
    param([Parameter(Mandatory = $true)][Security.SecureString]$Secure)
    $bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($Secure)
    try {
        return [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr)
    } finally {
        if ($bstr -ne [IntPtr]::Zero) {
            [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
        }
    }
}

function Read-ConfirmedPassword {
    param([Parameter(Mandatory = $true)][string]$PromptLabel)
    while ($true) {
        $sec1 = Read-Host -Prompt $PromptLabel -AsSecureString
        $p1 = Unwrap-SecureString $sec1
        if ($p1.Length -lt 6) {
            Write-Host "密碼長度至少須為 6 個字元（keytool 規範），請重新輸入。" -ForegroundColor Yellow
            continue
        }
        $sec2 = Read-Host -Prompt "請再次輸入以確認 ($PromptLabel)" -AsSecureString
        $p2 = Unwrap-SecureString $sec2
        if ($p1 -ceq $p2) {
            return $p1
        }
        Write-Host "兩次輸入的密碼不一致，請重新輸入。" -ForegroundColor Yellow
    }
}

function Escape-JavaPropertyValue {
    param([Parameter(Mandatory = $true)][string]$Value)
    return ($Value -replace '\\', '\\' -replace ':', '\:' -replace '=', '\=')
}

function Find-KeytoolPath {
    $candidates = @()
    if ($env:JAVA_HOME) {
        $candidates += (Join-Path $env:JAVA_HOME "bin\keytool.exe")
    }
    $candidates += @(
        "C:\Program Files\Android\openjdk\jdk-21.0.8\bin\keytool.exe",
        "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe"
    )
    foreach ($c in $candidates) {
        if ($c -and (Test-Path $c)) {
            return (Resolve-Path $c).Path
        }
    }
    $cmd = Get-Command "keytool" -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    throw "找不到 keytool.exe。請先設定 JAVA_HOME 或確認已安裝 JDK。"
}

$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$AndroidDir = Join-Path $RepoRoot "android"
$PropsPath = Join-Path $AndroidDir "keystore.properties"
$Keytool = Find-KeytoolPath

Write-Host "=== Google Play Upload Key 設定精靈 ===" -ForegroundColor Cyan
Write-Host "使用 keytool: $Keytool"
Write-Host ""

$DefaultKeystore = Join-Path $env:USERPROFILE ".android-keys\classroom-broadcast-upload.jks"
$InputPath = Read-Host "Keystore 儲存路徑（必須在專案 Git 目錄之外）[預設: $DefaultKeystore]"
$KeystorePath = if ([string]::IsNullOrWhiteSpace($InputPath)) { $DefaultKeystore } else { $InputPath.Trim() }
$FullKeystorePath = [System.IO.Path]::GetFullPath($KeystorePath)

$RepoPrefix = $RepoRoot.TrimEnd('\', '/') + [System.IO.Path]::DirectorySeparatorChar
if ($FullKeystorePath.StartsWith($RepoPrefix, [System.StringComparison]::OrdinalIgnoreCase) -or
    $FullKeystorePath.Equals($RepoRoot, [System.StringComparison]::OrdinalIgnoreCase)) {
    throw "安全檢查失敗：Keystore 不可存放於 Git 專案目錄內 ($RepoRoot)。請改放至專案外的資料夾。"
}

$KeystoreDir = Split-Path -Parent $FullKeystorePath
if (-not (Test-Path $KeystoreDir)) {
    New-Item -ItemType Directory -Path $KeystoreDir -Force | Out-Null
}

$ReuseExisting = $false
if (Test-Path $FullKeystorePath) {
    Write-Host ""
    Write-Host "警告：目標路徑已存在金鑰檔：$FullKeystorePath" -ForegroundColor Red
    Write-Host "若此金鑰曾用於 Google Play 上架，覆寫將會導致無法繼續更新該應用程式！" -ForegroundColor Red
    $mode = Read-Host "請輸入 REUSE 以沿用現有金鑰並寫入 keystore.properties，或輸入 OVERWRITE 以重新產生"
    if ($mode -ceq "REUSE") {
        $ReuseExisting = $true
    } elseif ($mode -ceq "OVERWRITE") {
        Remove-Item -Path $FullKeystorePath -Force
    } else {
        Write-Host "已取消操作，未變更任何檔案。" -ForegroundColor Yellow
        exit 1
    }
}

$AliasInput = Read-Host "Key Alias（金鑰別名）[預設: upload]"
$KeyAlias = if ([string]::IsNullOrWhiteSpace($AliasInput)) { "upload" } else { $AliasInput.Trim() }

$StorePass = ""
$KeyPass = ""
if ($ReuseExisting) {
    $StorePass = Unwrap-SecureString (Read-Host -Prompt "請輸入現有 Keystore 密碼" -AsSecureString)
    $SamePass = Read-Host "Key 密碼是否與 Keystore 密碼相同？(Y/n) [預設: Y]"
    if ([string]::IsNullOrWhiteSpace($SamePass) -or $SamePass -match '^[Yy]') {
        $KeyPass = $StorePass
    } else {
        $KeyPass = Unwrap-SecureString (Read-Host -Prompt "請輸入現有 Key 密碼" -AsSecureString)
    }
} else {
    Write-Host ""
    Write-Host "請輸入憑證識別欄位（Enter 可直接採用預設值）：" -ForegroundColor Cyan
    $cn = Read-Host "  組織／開發者名稱 (CN) [預設: HHVS Classroom Broadcast]"
    if ([string]::IsNullOrWhiteSpace($cn)) { $cn = "HHVS Classroom Broadcast" }
    $ou = Read-Host "  部門單位 (OU)         [預設: Information Dept]"
    if ([string]::IsNullOrWhiteSpace($ou)) { $ou = "Information Dept" }
    $o  = Read-Host "  學校／組織 (O)        [預設: National Hsinhua Industrial Vocational High School]"
    if ([string]::IsNullOrWhiteSpace($o)) { $o = "National Hsinhua Industrial Vocational High School" }
    $l  = Read-Host "  城市 (L)              [預設: Tainan]"
    if ([string]::IsNullOrWhiteSpace($l)) { $l = "Tainan" }
    $st = Read-Host "  州／省 (ST)           [預設: Taiwan]"
    if ([string]::IsNullOrWhiteSpace($st)) { $st = "Taiwan" }
    $c  = Read-Host "  國碼兩碼 (C)          [預設: TW]"
    if ([string]::IsNullOrWhiteSpace($c)) { $c = "TW" }

    $SafeDn = @(
        "CN=$($cn -replace ',', '\,')"
        "OU=$($ou -replace ',', '\,')"
        "O=$($o -replace ',', '\,')"
        "L=$($l -replace ',', '\,')"
        "ST=$($st -replace ',', '\,')"
        "C=$($c -replace ',', '\,')"
    ) -join ", "

    Write-Host ""
    $StorePass = Read-ConfirmedPassword -PromptLabel "Keystore 密碼"
    $SamePass = Read-Host "Key 密碼是否與 Keystore 密碼相同（PKCS12 建議相同）？(Y/n) [預設: Y]"
    if ([string]::IsNullOrWhiteSpace($SamePass) -or $SamePass -match '^[Yy]') {
        $KeyPass = $StorePass
    } else {
        $KeyPass = Read-ConfirmedPassword -PromptLabel "Key 密碼"
    }

    $env:CB_TMP_STOREPASS = $StorePass
    $env:CB_TMP_KEYPASS = $KeyPass
    try {
        Write-Host ""
        Write-Host "正在產生 Upload Key ($FullKeystorePath)..." -ForegroundColor Cyan
        & $Keytool -genkeypair -v `
            -keystore $FullKeystorePath `
            -storetype PKCS12 `
            -keyalg RSA `
            -keysize 2048 `
            -validity 10000 `
            -alias $KeyAlias `
            -dname $SafeDn `
            "-storepass:env" "CB_TMP_STOREPASS" `
            "-keypass:env" "CB_TMP_KEYPASS"
        if ($LASTEXITCODE -ne 0) {
            throw "keytool 產生金鑰失敗（exit code $LASTEXITCODE）。"
        }
    } finally {
        Remove-Item Env:CB_TMP_STOREPASS -ErrorAction SilentlyContinue
        Remove-Item Env:CB_TMP_KEYPASS -ErrorAction SilentlyContinue
    }
}

$StoreFileForProps = $FullKeystorePath -replace '\\', '/'
$PropsContent = @(
    "# Local Play Upload Key signing configuration (ignored by git)"
    "storeFile=$(Escape-JavaPropertyValue $StoreFileForProps)"
    "storePassword=$(Escape-JavaPropertyValue $StorePass)"
    "keyAlias=$(Escape-JavaPropertyValue $KeyAlias)"
    "keyPassword=$(Escape-JavaPropertyValue $KeyPass)"
) -join "`r`n"

$Utf8NoBom = New-Object System.Text.UTF8Encoding($false)
[System.IO.File]::WriteAllText($PropsPath, $PropsContent + "`r`n", $Utf8NoBom)

# 顯示公開憑證指紋（不包含任何密碼或私鑰）
$env:CB_TMP_STOREPASS = $StorePass
try {
    Write-Host ""
    Write-Host "=== 憑證指紋資訊（供 Google Play Console 對照）===" -ForegroundColor Green
    & $Keytool -list -v -keystore $FullKeystorePath -alias $KeyAlias "-storepass:env" "CB_TMP_STOREPASS" |
        Select-String -Pattern "Alias name:|Owner:|Issuer:|Valid from:|SHA1:|SHA256:"
    if ($LASTEXITCODE -ne 0) {
        throw "驗證現有金鑰失敗，請確認密碼與別名是否正確。"
    }
} finally {
    Remove-Item Env:CB_TMP_STOREPASS -ErrorAction SilentlyContinue
    $StorePass = $null
    $KeyPass = $null
}

Push-Location $RepoRoot
try {
    & git check-ignore -q "android/keystore.properties"
    if ($LASTEXITCODE -ne 0) {
        Write-Warning "android/keystore.properties 未被 .gitignore 排除，請勿將其加入版控！"
    } else {
        Write-Host ""
        Write-Host "已寫入 android/keystore.properties（已確認受 .gitignore 排除）。" -ForegroundColor Green
    }
} finally {
    Pop-Location
}

Write-Host ""
Write-Host "重要提醒：" -ForegroundColor Yellow
Write-Host "1. 請立即將 $FullKeystorePath 與密碼妥善備份至離線加密位置。"
Write-Host "2. 下一步請執行：.\scripts\build-play-release.ps1"
