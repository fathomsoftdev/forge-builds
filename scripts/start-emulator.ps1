param([string]$AvdHome = '', [ValidateRange(512,8192)][int]$MemoryMb = 2048, [switch]$LowRam, [switch]$Foreground)

$ErrorActionPreference='Stop'
$projectRoot=Split-Path -Parent $PSScriptRoot
$env:ANDROID_SDK_ROOT=Join-Path $projectRoot '.tools\sdk'
$env:ANDROID_HOME=$env:ANDROID_SDK_ROOT
if (-not $AvdHome) { $AvdHome=Join-Path $projectRoot '.tools\avd' }
$AvdHome=[IO.Path]::GetFullPath($AvdHome)
$avdDirectory=Join-Path $AvdHome 'forge-test.avd'
New-Item -ItemType Directory -Path $avdDirectory -Force | Out-Null
$configPath=Join-Path $avdDirectory 'config.ini'
if (-not (Test-Path -LiteralPath $configPath)) {
    Copy-Item -LiteralPath (Join-Path $projectRoot '.tools\avd\forge-test.avd\config.ini') -Destination $configPath
}
Set-Content -LiteralPath (Join-Path $AvdHome 'forge-test.ini') -Value "avd.ini.encoding=UTF-8`npath=$avdDirectory`ntarget=android-31"
$env:ANDROID_AVD_HOME=$AvdHome
$env:ANDROID_USER_HOME=Join-Path $projectRoot '.tools\android-user'
$env:ANDROID_EMULATOR_HOME=$env:ANDROID_USER_HOME
$env:ANDROID_PREFS_ROOT=$env:ANDROID_USER_HOME
$env:ANDROID_I_WANT_MY_TCG='yes'
$taskProfileDir=Join-Path $projectRoot '.tools\test-profile'
$env:ANDROID_SDK_HOME=$taskProfileDir
New-Item -ItemType Directory -Path (Join-Path $taskProfileDir '.android') -Force | Out-Null
New-Item -ItemType Directory -Path $env:ANDROID_USER_HOME -Force | Out-Null
$binary=Join-Path $env:ANDROID_SDK_ROOT 'emulator\emulator.exe'
$arguments=@('-avd','forge-test','-port','5580','-memory',"$MemoryMb",'-no-window','-no-audio','-no-boot-anim','-no-snapshot','-no-metrics','-gpu','swiftshader_indirect','-accel','off')
if ($LowRam) { $arguments+=@('-lowram','-cores','1','-skin','720x1280') }
$env:USERPROFILE=$taskProfileDir
if ($Foreground) {
    Write-Output ('Test emulator arguments: '+($arguments -join ' '))
    & $binary @arguments *> (Join-Path $projectRoot 'build\emulator-foreground.log')
    Write-Output ('Test emulator exit code: '+$LASTEXITCODE)
    exit $LASTEXITCODE
}
$process=Start-Process -FilePath $binary -ArgumentList $arguments -PassThru -WindowStyle Hidden -RedirectStandardOutput (Join-Path $projectRoot 'build\emulator-run2.log') -RedirectStandardError (Join-Path $projectRoot 'build\emulator-run2-error.log')
Set-Content -LiteralPath (Join-Path $projectRoot 'build\emulator-pid.txt') -Value $process.Id
Write-Output ('Started project test emulator PID '+$process.Id+'; device serial emulator-5580')
