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
    # This branch always produces the offline preview, including when called with -Personal.
    $tasks = @('testDebugUnitTest', 'lintDebug', '-Ppersonal=false', 'assemblePersonal')
    & .\gradlew.bat @tasks
    if ($LASTEXITCODE -ne 0) { throw 'Error al probar o compilar Gym Tracker Astryx.' }
    $result = Get-Content 'app/build/outputs/apk/personal/output-metadata.json' -Raw | ConvertFrom-Json
    if ($result.applicationId -ne 'pa.gimnasio.astryx') { throw 'La APK no corresponde a Astryx.' }
    Copy-Item -LiteralPath app/build/outputs/apk/personal/app-personal.apk -Destination 'gym-tracker-astryx.apk'
} finally {
    Pop-Location
}
