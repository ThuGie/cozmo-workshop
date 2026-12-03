[CmdletBinding()]
param(
    [ValidateRange(0, 100)] [int]$Volume = 90,
    [string]$Serial,
    [string]$AndroidSdk,
    [string]$PreviewPath,
    [switch]$SkipBuild,
    [switch]$CheckCubes
)

$ErrorActionPreference = 'Stop'
if (-not $AndroidSdk) { $AndroidSdk = $env:ANDROID_HOME }
if (-not $AndroidSdk) { $AndroidSdk = Join-Path $env:LOCALAPPDATA 'Android/Sdk' }
$adb = Join-Path $AndroidSdk 'platform-tools/adb.exe'
if (-not (Test-Path -LiteralPath $adb)) { throw "ADB not found under $AndroidSdk." }

if (-not $Serial) {
    $online = @(& $adb devices | ForEach-Object {
        if ($_ -match '^(\S+)\s+device$') { $Matches[1] }
    })
    if ($online.Count -ne 1) { throw 'Connect one Android device, or select one with -Serial.' }
    $Serial = $online[0]
}

if ($PreviewPath) { $PreviewPath = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($PreviewPath) }
$relay = $null
$originalAndroidHome = $env:ANDROID_HOME
Push-Location (Split-Path -Parent $PSScriptRoot)
try {
    if (-not $SkipBuild) {
        $env:ANDROID_HOME = $AndroidSdk
        & .\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest
        if ($LASTEXITCODE -ne 0) { throw 'Android build failed.' }
    }

    $isEmulator = $Serial -like 'emulator-*'
    if ($isEmulator -and -not $PreviewPath) {
        $link = Get-NetIPAddress -AddressFamily IPv4 | Where-Object {
            $_.IPAddress -like '172.31.1.*' -and $_.IPAddress -ne '172.31.1.1'
        } | Select-Object -First 1
        if (-not $link) { throw 'Join the Cozmo Wi-Fi network on this PC before running the emulator test.' }
        $relay = Start-Job -ArgumentList $link.IPAddress -ScriptBlock {
            param($RobotNetworkAddress)
            $loop = [Net.IPAddress]::Loopback
            $robotNetwork = [Net.IPAddress]::Parse($RobotNetworkAddress)
            $front = [Net.Sockets.UdpClient]::new([Net.IPEndPoint]::new($loop, 15551))
            $robot = [Net.Sockets.UdpClient]::new([Net.IPEndPoint]::new($robotNetwork, 0))
            $robot.Connect('172.31.1.1', 5551)
            $client = [Net.IPEndPoint]::new($loop, 0)
            $sender = [Net.IPEndPoint]::new([Net.IPAddress]::Any, 0)
            try {
                'Ready'
                while ($true) {
                    $forwarded = $false
                    for ($count = 0; $count -lt 32 -and $front.Available -gt 0; $count++) {
                        $forwarded = $true
                        $inputBytes = $front.Receive([ref]$client)
                        [void]$robot.Send($inputBytes, $inputBytes.Length)
                    }
                    for ($count = 0; $count -lt 32 -and $robot.Available -gt 0; $count++) {
                        $forwarded = $true
                        $outputBytes = $robot.Receive([ref]$sender)
                        if ($client.Port -ne 0) { [void]$front.Send($outputBytes, $outputBytes.Length, $client) }
                    }
                    if (-not $forwarded) { [Threading.Thread]::Sleep(1) }
                }
            } finally { $front.Dispose(); $robot.Dispose() }
        }
        $ready = $false
        for ($i = 0; $i -lt 50; $i++) {
            if ((Receive-Job $relay -ErrorAction Stop) -contains 'Ready') { $ready = $true; break }
            if ($relay.State -eq 'Failed') { break }
            Start-Sleep -Milliseconds 100
        }
        if (-not $ready) { throw 'Could not start the emulator Wi-Fi relay.' }
    }

    & $adb -s $Serial install -r 'app/build/outputs/apk/debug/app-debug.apk'
    if ($LASTEXITCODE -ne 0) { throw 'Cannot install Workshop. Check the existing APK signing key.' }
    & $adb -s $Serial install -r 'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk'
    if ($LASTEXITCODE -ne 0) { throw 'Cannot install the chirp test APK.' }

    if ($PreviewPath) {
        $summary = @(& $adb -s $Serial shell am instrument -w -e preview true workshop.cozmo.arcade.test/workshop.cozmo.arcade.TransportInstrumentation)
        if ($LASTEXITCODE -ne 0 -or ($summary -join [Environment]::NewLine) -notmatch 'Chirp preview saved') {
            throw 'The preview could not be generated.'
        }
        $bytes = & $adb -s $Serial shell run-as workshop.cozmo.arcade base64 cache/chirp-preview.wav
        if ($LASTEXITCODE -ne 0) { throw 'Unable to read the generated preview.' }
        [IO.File]::WriteAllBytes($PreviewPath, [Convert]::FromBase64String(($bytes -join '')))
        Write-Output "WAV preview saved to $PreviewPath"
        return
    }

    $relayArgument = $isEmulator.ToString().ToLowerInvariant()
    if ($CheckCubes) {
        $summary = @(& $adb -s $Serial shell am instrument -w -e hardware true -e cubes true -e relay $relayArgument workshop.cozmo.arcade.test/workshop.cozmo.arcade.TransportInstrumentation)
        $summary
        if ($LASTEXITCODE -ne 0 -or ($summary -join [Environment]::NewLine) -notmatch 'Cube check:') {
            throw 'Cozmo did not finish the cube check.'
        }
        return
    }

    $output = @(& $adb -s $Serial shell am instrument -w -e hardware true -e chirps true -e volume $Volume -e relay $relayArgument workshop.cozmo.arcade.test/workshop.cozmo.arcade.TransportInstrumentation)
    $output
    if ($LASTEXITCODE -ne 0 -or ($output -join [Environment]::NewLine) -notmatch 'Chirp sequence complete') {
        throw 'Cozmo did not finish playing the chirp sequence.'
    }
} finally {
    if ($relay) {
        Stop-Job $relay -ErrorAction SilentlyContinue
        Remove-Job $relay -ErrorAction SilentlyContinue
    }
    $env:ANDROID_HOME = $originalAndroidHome
    Pop-Location
}
