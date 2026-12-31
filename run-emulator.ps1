$ErrorActionPreference='Stop'
$apk=Join-Path $PSScriptRoot 'gym-tracker-astryx.apk'
$sdkLine=Get-Content -LiteralPath (Join-Path $PSScriptRoot 'local.properties') |
    Where-Object { $_ -like 'sdk.dir=*' } | Select-Object -First 1
if (!$sdkLine) { throw 'Falta sdk.dir en local.properties.' }
$env:ANDROID_HOME=$sdkLine.Substring(8).Trim().Replace('\:',':').Replace('\\','\')
$env:ANDROID_SDK_ROOT=$env:ANDROID_HOME
$env:ANDROID_AVD_HOME=Join-Path $env:ANDROID_HOME 'avd'
$adb=Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe'
$emulator=Join-Path $env:ANDROID_HOME 'emulator\emulator.exe'
foreach ($file in @($adb,$emulator,$apk,(Join-Path $env:ANDROID_AVD_HOME 'Gym.ini'))) {
    if (!(Test-Path -LiteralPath $file -PathType Leaf)) { throw "No se encuentra $file" }
}
# This port is reserved for the interactive emulator. CI and headless checks use a different port.
$port=5580
$device="emulator-$port"
& $adb start-server
if ($LASTEXITCODE) { throw 'No se pudo iniciar ADB.' }
if (!(& $adb devices | Select-String "^$device\s")) {
    Write-Host 'Iniciando Android en la PC. Espera a que se abra Gym Tracker...'
    $options=@('-avd','Gym','-port',"$port",'-no-snapshot','-read-only','-no-audio','-gpu','swiftshader_indirect')
    $proc=Start-Process -FilePath $emulator -ArgumentList $options -WindowStyle Normal -PassThru
}
$end=(Get-Date).AddMinutes(4)
do {
    if ((Get-Date) -gt $end) { throw 'Android no termino de iniciar. Cierra el emulador y vuelve a intentar.' }
    if ($proc -and $proc.HasExited -and $proc.ExitCode -ne 0) { throw 'No se pudo iniciar el emulador Gym.' }
    Start-Sleep -Seconds 2
    if (!(& $adb devices | Select-String "^$device\s+device$")) { continue }
    $ready=(& $adb -s $device shell getprop sys.boot_completed) -eq '1'
} until ($ready)
if (!(& $adb -s $device emu avd name | Select-String '^Gym$')) { throw 'El puerto esta ocupado por otro emulador.' }
& $adb -s $device shell input keyevent KEYCODE_WAKEUP
& $adb -s $device shell wm dismiss-keyguard
Write-Host 'Actualizando solo el dispositivo virtual...'
& $adb -s $device install -r $apk
if ($LASTEXITCODE) { throw 'Android no pudo actualizar Gym Tracker. No se han borrado los datos.' }
& $adb -s $device shell am start -W -n pa.gimnasio.astryx/pa.gimnasio.MainActivity
if ($LASTEXITCODE) { throw 'No se pudo abrir Gym Tracker.' }

# Bring only this emulator back from the taskbar when the launcher is run again.
$window=Get-Process -Name 'qemu-system-*','emulator' -ErrorAction SilentlyContinue |
    Where-Object { $_.MainWindowHandle -and $_.MainWindowTitle -like "*Gym*$port*" } |
    Select-Object -First 1
if ($window) {
    $shell=New-Object -ComObject WScript.Shell
    [void]$shell.AppActivate($window.Id)
}
