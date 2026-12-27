#requires -Version 7.2
[CmdletBinding()]
param(
    [switch]$Initialize,
    [string]$Jdk = $env:JAVA_HOME,
    [string]$Sdk = $env:ANDROID_HOME
)
$ErrorActionPreference = 'Stop'
if (!$IsWindows) { throw 'This signer uses Windows user protection.' }
if (!$Sdk) { $Sdk = $env:ANDROID_SDK_ROOT }
if (!$Jdk -or !$Sdk) { throw 'Set JAVA_HOME and ANDROID_HOME or pass -Jdk and -Sdk.' }
$java = Join-Path $Jdk 'bin/java.exe'
$keytool = Join-Path $Jdk 'bin/keytool.exe'
$tools = Join-Path $Sdk 'build-tools/36.0.0'
$signer = Join-Path $tools 'lib/apksigner.jar'
$aapt = Join-Path $tools 'aapt.exe'
foreach ($file in @($java, $keytool, $signer, $aapt)) {
    if (!(Test-Path -LiteralPath $file -PathType Leaf)) { throw "Missing tool $file" }
}
$homeDir = Join-Path $HOME '.android/prism-raw'
$store = Join-Path $homeDir 'prism.p12'
$lock = Join-Path $homeDir 'prism.dpapi'
$aliasName = 'prism-raw'
function Invoke-PrismSigner([string]$Tool, [string[]]$Parameters, [securestring]$Protection) {
    $info = [Diagnostics.ProcessStartInfo]::new($Tool)
    $info.UseShellExecute = $false
    $info.CreateNoWindow = $true
    foreach ($item in $Parameters) { $info.ArgumentList.Add($item) }
    $info.Environment['PRISM_STORE'] = [Net.NetworkCredential]::new('', $Protection).Password
    $proc = [Diagnostics.Process]::Start($info)
    $null = $info.Environment.Remove('PRISM_STORE')
    try {
        $proc.WaitForExit()
        if ($proc.ExitCode -ne 0) { throw "Signing tool failed ($($proc.ExitCode))" }
    } finally { $proc.Dispose() }
}
if ($Initialize) {
    if (Test-Path -LiteralPath $homeDir) { throw 'Prism identity directory already exists. Refusing to replace it.' }
    $null = New-Item -ItemType Directory -Path $homeDir
    $protection = ConvertTo-SecureString ([Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(48))) -AsPlainText -Force
    try {
        ConvertFrom-SecureString $protection | Set-Content -LiteralPath $lock -NoNewline
        Invoke-PrismSigner $keytool @('-genkeypair','-keystore',$store,'-storetype','PKCS12',
            '-storepass:env','PRISM_STORE','-alias',$aliasName,'-keyalg','RSA','-keysize','4096',
            '-validity','15000','-dname','CN=Prism RAW, O=PredatorWoah') $protection
    } finally { $protection.Dispose() }
    Write-Output 'Created the local Prism RAW signing identity.'
    return
}
if (!(Test-Path -LiteralPath $store) -or !(Test-Path -LiteralPath $lock)) {
    throw 'Prism identity missing. Restore the original identity for updates. Initialize only for a new app.'
}
$root = Split-Path $PSScriptRoot -Parent
$unsigned = Join-Path $root 'app/build/outputs/apk/prism/app-prism-unsigned.apk'
if (!(Test-Path -LiteralPath $unsigned)) { throw 'Run gradlew.bat :app:assemblePrism first.' }
$badging = & $aapt dump badging $unsigned
if ($LASTEXITCODE -ne 0 -or !($badging -match "^package: name='com\.rawr\.camera\.prism'")) {
    throw 'Unexpected package. Refusing to sign.'
}
$folder = Join-Path $root 'app/build/outputs/signed-prism'
$null = [IO.Directory]::CreateDirectory($folder)
$output = Join-Path $folder ("Prism-RAW-" + (Get-Date -Format 'yyyyMMdd-HHmmssfff') + '.apk')
if (Test-Path -LiteralPath $output) { throw 'Output already exists.' }
$protection = ConvertTo-SecureString (Get-Content -LiteralPath $lock -Raw)
try {
    Invoke-PrismSigner $java @('-jar',$signer,'sign','--ks',$store,'--ks-key-alias',$aliasName,
        '--ks-pass','env:PRISM_STORE','--v4-signing-enabled','false','--out',$output,$unsigned) $protection
} finally { $protection.Dispose() }
& $java -jar $signer verify --verbose --print-certs $output
if ($LASTEXITCODE -ne 0) { throw 'APK signature verification failed.' }
Write-Output $output
