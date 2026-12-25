param(
    [Parameter(Mandatory = $true)]
    [string] $OutputDirectory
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
$game = Split-Path -Parent $PSScriptRoot
$stage = Join-Path $game 'mania\gamestage'
if (-not (Test-Path -LiteralPath $OutputDirectory -PathType Container)) {
    throw "Output directory does not exist: $OutputDirectory"
}
$runDirectory = Join-Path $OutputDirectory ("kozu-m1-" + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $runDirectory | Out-Null
$fixture = Join-Path $runDirectory 'M1Regression.kt'
$settingsStub = Join-Path $runDirectory 'M1SettingsStub.kt'
$testJar = Join-Path $runDirectory 'm1-tests.jar'
try {
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'M1Regression.kt.txt') -Destination $fixture
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'M1SettingsStub.kt.txt') -Destination $settingsStub
    & java -cp "$compiler;$stdlib;$reflect;$coroutines;$annotations" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler `
        -no-stdlib -no-reflect -classpath "$stdlib;$annotations" -d $testJar `
        (Join-Path $stage 'mods\GameMods.kt') `
        (Join-Path $stage 'chart\ManiaChart.kt') `
        (Join-Path $stage 'chart\ManiaChartParser.kt') `
        (Join-Path $stage 'engine\InputScheduler.kt') `
        (Join-Path $stage 'engine\JudgementEngine.kt') `
        (Join-Path $stage 'engine\GameClock.kt') `
        (Join-Path $stage 'engine\GameCore.kt') `
        (Join-Path $stage 'engine\NoteScroll.kt') `
        (Join-Path $stage 'scoring\Judgement.kt') `
        (Join-Path $stage 'scoring\ScoreTracker.kt') `
        (Join-Path $game 'mania\skin\ManiaSkinConfig.kt') `
        (Join-Path $stage 'ui\TouchInputRouter.kt') $fixture $settingsStub
    if ($LASTEXITCODE -ne 0) { throw "Kotlin compilation failed: $LASTEXITCODE" }
    & java -cp "$testJar;$stdlib" vn.kozu.game.mania.gamestage.ui.M1RegressionKt
    if ($LASTEXITCODE -ne 0) { throw "Regression checks failed: $LASTEXITCODE" }
} finally {
    if (Test-Path -LiteralPath $fixture) { Remove-Item -LiteralPath $fixture }
    if (Test-Path -LiteralPath $settingsStub) { Remove-Item -LiteralPath $settingsStub }
    if (Test-Path -LiteralPath $testJar) { Remove-Item -LiteralPath $testJar }
    Remove-Item -LiteralPath $runDirectory
}
