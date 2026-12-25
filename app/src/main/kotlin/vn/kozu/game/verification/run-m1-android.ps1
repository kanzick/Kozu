param(
    [Parameter(Mandatory = $true)]
    [string] $OutputDirectory,
    [Parameter(Mandatory = $true)]
    [string] $Serial,
    [string] $SdkRoot = "$env:LOCALAPPDATA\Android\Sdk"
)

$ErrorActionPreference = 'Stop'
$cacheRoot = if ($env:GRADLE_USER_HOME) {
    Join-Path $env:GRADLE_USER_HOME 'caches\modules-2\files-2.1'
} else {
    Join-Path $HOME '.gradle\caches\modules-2\files-2.1'
}
function Find-Jar([string] $directory, [string] $file) {
    $jar = Get-ChildItem -LiteralPath (Join-Path $cacheRoot $directory) -Recurse -Filter $file |
        Select-Object -First 1 -ExpandProperty FullName
    if (-not $jar) { throw "Missing cached jar: $directory\$file" }
    return $jar
}

$compiler = Find-Jar 'org.jetbrains.kotlin\kotlin-compiler-embeddable\2.5.0' 'kotlin-compiler-embeddable-2.5.0.jar'
$stdlib = Find-Jar 'org.jetbrains.kotlin\kotlin-stdlib\2.5.0' 'kotlin-stdlib-2.5.0.jar'
$reflect = Find-Jar 'org.jetbrains.kotlin\kotlin-reflect\2.4.21' 'kotlin-reflect-2.4.21.jar'
$coroutines = Find-Jar 'org.jetbrains.kotlinx\kotlinx-coroutines-core-jvm\1.10.2' 'kotlinx-coroutines-core-jvm-1.10.2.jar'
$annotations = Find-Jar 'org.jetbrains\annotations\23.0.0' 'annotations-23.0.0.jar'
$androidJar = Join-Path $SdkRoot 'platforms\android-37.2\android.jar'
$d8 = Join-Path $SdkRoot 'build-tools\37.0.0\d8.bat'
$adb = Join-Path $SdkRoot 'platform-tools\adb.exe'
$game = Split-Path -Parent $PSScriptRoot
$stage = Join-Path $game 'mania\gamestage'
if (-not (Test-Path -LiteralPath $OutputDirectory -PathType Container)) {
    throw "Output directory does not exist: $OutputDirectory"
}
$id = [guid]::NewGuid().ToString('N')
$runDirectory = Join-Path $OutputDirectory "kozu-m1-android-$id"
New-Item -ItemType Directory -Path $runDirectory | Out-Null
$fixture = Join-Path $runDirectory 'M1AndroidRegression.kt'
$classJar = Join-Path $runDirectory 'test-classes.jar'
$dex = Join-Path $runDirectory 'classes.dex'
$archive = Join-Path $runDirectory 'test.zip'
$remoteName = "kozu-m1-$id.jar"
$remoteCreated = $false
try {
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'M1AndroidRegression.kt.txt') -Destination $fixture
    & java -cp "$compiler;$stdlib;$reflect;$coroutines;$annotations" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler `
        -no-stdlib -no-reflect -classpath "$stdlib;$annotations;$androidJar" -d $classJar `
        (Join-Path $stage 'ui\TouchInputRouter.kt') `
        (Join-Path $stage 'ui\MotionEventRouter.kt') $fixture
    if ($LASTEXITCODE -ne 0) { throw "Kotlin compilation failed: $LASTEXITCODE" }
    & $d8 --min-api 28 --lib $androidJar --output $runDirectory $classJar $stdlib
    if ($LASTEXITCODE -ne 0) { throw "D8 failed: $LASTEXITCODE" }
    Compress-Archive -LiteralPath $dex -DestinationPath $archive
    & $adb -s $Serial shell ('cd "$TMPDIR" && test ! -e ' + $remoteName)
    if ($LASTEXITCODE -ne 0) { throw "Remote test path already exists or is inaccessible: $remoteName" }
    $remoteCreated = $true
    [Convert]::ToBase64String([IO.File]::ReadAllBytes($archive)) |
        & $adb -s $Serial shell ('cd "$TMPDIR" && base64 -d > ' + $remoteName)
    if ($LASTEXITCODE -ne 0) { throw "Could not transfer test archive: $LASTEXITCODE" }
    & $adb -s $Serial shell ('cd "$TMPDIR" && CLASSPATH=' + $remoteName +
        ' app_process . vn.kozu.game.mania.gamestage.ui.M1AndroidRegression')
    if ($LASTEXITCODE -ne 0) { throw "Android regression failed: $LASTEXITCODE" }
} finally {
    if ($remoteCreated) {
        & $adb -s $Serial shell ('cd "$TMPDIR" && rm ' + $remoteName)
        if ($LASTEXITCODE -ne 0) { Write-Warning "Could not remove temporary device file: $remoteName" }
    }
    foreach ($path in @($fixture, $classJar, $dex, $archive)) {
        if (Test-Path -LiteralPath $path) { Remove-Item -LiteralPath $path }
    }
    Remove-Item -LiteralPath $runDirectory
}
