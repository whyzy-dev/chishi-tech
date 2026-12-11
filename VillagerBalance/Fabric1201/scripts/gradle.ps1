# Run the bundled Gradle Wrapper with an installed JDK 17.
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$tasks = if ($args.Count) { $args } else { @('build') }
$previousJavaHome = $env:JAVA_HOME

try {
    if ($env:JAVA_HOME_17_X64) { $env:JAVA_HOME = $env:JAVA_HOME_17_X64 }

    Push-Location -LiteralPath $projectRoot
    try {
        if ($IsWindows -or $env:OS -eq 'Windows_NT') {
            & (Join-Path $projectRoot 'gradlew.bat') --console=plain @tasks
        } else {
            & bash (Join-Path $projectRoot 'gradlew') --console=plain @tasks
        }
        $exitCode = $LASTEXITCODE
    } finally {
        Pop-Location
    }
} finally {
    $env:JAVA_HOME = $previousJavaHome
}
exit $exitCode
