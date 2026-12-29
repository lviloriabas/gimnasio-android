param([switch]$Personal)
$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    if (Test-Path -LiteralPath local.properties) {
        $sdk = Get-Content local.properties | Where-Object { $_ -like 'sdk.dir=*' } | Select-Object -First 1
        if ($sdk) {
            $tools = Split-Path ($sdk.Substring(8).Replace('\\','\').Replace('\:',':'))
            $jdk = Join-Path $tools 'jdk21.0.13_1'
            if (Test-Path -LiteralPath (Join-Path $jdk 'bin/java.exe')) {
                $env:JAVA_HOME = $jdk
                $env:GRADLE_USER_HOME = Join-Path $tools 'cache'
            }
        }
    }
    $tasks = @('testDebugUnitTest', 'lintDebug')
    if ($Personal) {
        if (!(Test-Path -LiteralPath 'app/src/private/assets/spreadsheet.json') -or
            !(Test-Path -LiteralPath 'app/src/private/assets/template.xlsx')) {
            throw 'Se necesitan los dos archivos privados para generar la APK personal.'
        }
        $tasks += @('-Ppersonal=true','assemblePersonal')
    } else {
        $tasks += 'assembleDebug'
    }
    & .\gradlew.bat @tasks
    if ($LASTEXITCODE -ne 0) { throw 'Error al probar o compilar Gym Tracker.' }
    if ($Personal) {
        Copy-Item -LiteralPath app/build/outputs/apk/personal/app-personal.apk -Destination 'gym-tracker.apk'
    }
} finally {
    Pop-Location
}
