param([switch]$Astryx)
$ErrorActionPreference='Stop'
if ($Astryx) {
    $apk=Join-Path $PSScriptRoot 'gym-tracker-astryx.apk'
    $name='Gym Tracker Astryx'
    $package='pa.gimnasio.astryx'
} else {
    $apk=Join-Path $PSScriptRoot 'gym-tracker.apk'
    $name='Gym Tracker'
    $package='pa.gimnasio'
}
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
# Check the offline preview before touching the emulator. The two apps share an activity class.
if ($Astryx) {
    $config=Get-Content -Raw -LiteralPath (Join-Path $PSScriptRoot 'app\build.gradle.kts')
    $tools=[regex]::Match($config,'buildToolsVersion\s*=\s*"([^"]+)"').Groups[1].Value
    $aapt=Join-Path $env:ANDROID_HOME "build-tools\$tools\aapt2.exe"
    $info=& $aapt dump badging $apk
    if ($LASTEXITCODE -or $info[0] -notmatch "^package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'") {
        throw 'No se pudo verificar la APK de Astryx.'
    }
    if ($Matches[1] -ne $package) { throw "La APK no corresponde a $name." }
    $code=[int]$Matches[2]
    $version=$Matches[3]
    $expected=[int][regex]::Match($config,'versionCode\s*=\s*(\d+)').Groups[1].Value
    if ($code -lt $expected) {
        Write-Warning "Astryx $version es anterior al proyecto. Actualiza gym-tracker-astryx.apk desde design/astryx."
    }
    Write-Host "Astryx $version"
}
# This port is reserved for the interactive emulator. CI and headless checks use a different port.
$port=5580
$proc=$null
$device="emulator-$port"
& $adb start-server
if ($LASTEXITCODE) { throw 'No se pudo iniciar ADB.' }
if (!(& $adb devices | Select-String "^$device\s")) {
    Write-Host "Iniciando Android en la PC. Espera a que se abra $name..."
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
# Request gesture navigation only on a new, disposable Gym instance. Leave an open session alone.
if ($proc -and (& $adb -s $device shell settings get secure navigation_mode) -ne '2') {
    $gestureOverlay='com.android.internal.systemui.navbar.gestural'
    $available=& $adb -s $device shell cmd overlay list
    if ($available -match ('\s'+[regex]::Escape($gestureOverlay)+'$')) {
        & $adb -s $device shell cmd overlay enable-exclusive --category $gestureOverlay
        if ($LASTEXITCODE) { Write-Warning 'Activa la navegacion por gestos desde los ajustes del emulador.' }
    }
}
& $adb -s $device shell input keyevent KEYCODE_WAKEUP
& $adb -s $device shell wm dismiss-keyguard
Write-Host "Actualizando $name solo en el dispositivo virtual..."
& $adb -s $device install -r $apk
if ($LASTEXITCODE) { throw "Android no pudo actualizar $name. No se han borrado los datos." }
$launch=& $adb -s $device shell am start -W -n "$package/pa.gimnasio.MainActivity"
if ($LASTEXITCODE -or !($launch -match '^Status: ok')) {
    $launch | Write-Host
    throw "No se pudo abrir $name."
}
Write-Host "$name abierto en $device."

# Bring only this emulator back from the taskbar when the launcher is run again.
$window=Get-Process -Name 'qemu-system-*','emulator' -ErrorAction SilentlyContinue |
    Where-Object { $_.MainWindowHandle -and $_.MainWindowTitle -like "*Gym*$port*" } |
    Select-Object -First 1
if ($window) {
    $shell=New-Object -ComObject WScript.Shell
    [void]$shell.AppActivate($window.Id)
}
