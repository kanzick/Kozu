param(
    [Parameter(Mandatory = $true)]
    [string] $OutputDirectory,
    [switch] $M5Only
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
$m2Fixture = Join-Path $runDirectory 'M2Regression.kt'
$m3Fixture = Join-Path $runDirectory 'M3Regression.kt'
$m4Fixture = Join-Path $runDirectory 'M4Regression.kt'
$m5ProjectionFixture = Join-Path $runDirectory 'M5ProjectionRegression.kt'
$m5FrameFixture = Join-Path $runDirectory 'M5FrameRegression.kt'
$m5SkinFixture = Join-Path $runDirectory 'M5SkinRegression.kt'
$m5PlannerFixture = Join-Path $runDirectory 'M5PlannerRegression.kt'
$settingsStub = Join-Path $runDirectory 'M1SettingsStub.kt'
$testJar = Join-Path $runDirectory 'm1-tests.jar'
$settingsJar = Join-Path $runDirectory 'm2-settings-tests.jar'
$settingsFiles = @('M2PlayTypeStub', 'M2ResourceStub', 'M2StringsStub', 'M2SettingsRegression')
$focusJar = Join-Path $runDirectory 'm2-focus-tests.jar'
$focusFiles = @('M2FocusContextStub', 'M2FocusLooperStub', 'M2FocusMediaStub', 'M2FocusRegression')
try {
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'M1Regression.kt.txt') -Destination $fixture
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'M2Regression.kt.txt') -Destination $m2Fixture
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'M3Regression.kt.txt') -Destination $m3Fixture
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'M4Regression.kt.txt') -Destination $m4Fixture
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'M5ProjectionRegression.kt.txt') -Destination $m5ProjectionFixture
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'M5FrameRegression.kt.txt') -Destination $m5FrameFixture
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'M5SkinRegression.kt.txt') -Destination $m5SkinFixture
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'M5PlannerRegression.kt.txt') -Destination $m5PlannerFixture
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
        (Join-Path $stage 'render\RenderSnapshot.kt') `
        (Join-Path $stage 'render\perspective\PerspectiveProjection.kt') `
        (Join-Path $stage 'render\perspective\PerspectiveTouchLayout.kt') `
        (Join-Path $stage 'render\perspective\PerspectiveQuadGeometry.kt') `
        (Join-Path $stage 'render\perspective\PerspectiveFrameExchange.kt') `
        (Join-Path $stage 'render\perspective\PerspectiveFrameBridge.kt') `
        (Join-Path $stage 'render\perspective\PerspectivePlanner.kt') `
        (Join-Path $stage 'render\perspective\PerspectiveVisibility.kt') `
        (Join-Path $stage 'render\perspective\PerspectiveRibbon.kt') `
        (Join-Path $stage 'render\perspective\PerspectiveHoldGeometry.kt') `
        (Join-Path $stage 'render\perspective\PerspectiveSkinTable.kt') `
        (Join-Path $stage 'render\perspective\PerspectiveVisibilityBounds.kt') `
        (Join-Path $game 'mania\skin\SkinRenderDescriptor.kt') `
        (Join-Path $game 'mania\skin\SkinAtlasLayout.kt') `
        (Join-Path $stage 'playtype\HoldGeometry.kt') `
        (Join-Path $stage 'scoring\Judgement.kt') `
        (Join-Path $stage 'scoring\ScoreTracker.kt') `
        (Join-Path $stage 'scoring\ManiaHealth.kt') `
        (Join-Path $game 'mania\skin\ManiaSkinConfig.kt') `
        (Join-Path $stage 'ui\TouchInputRouter.kt') $fixture $m2Fixture $m3Fixture $m4Fixture $m5ProjectionFixture $m5FrameFixture $m5SkinFixture $m5PlannerFixture $settingsStub
    if ($LASTEXITCODE -ne 0) { throw "Kotlin compilation failed: $LASTEXITCODE" }
    if (-not $M5Only) {
        & java -cp "$testJar;$stdlib" vn.kozu.game.mania.gamestage.ui.M1RegressionKt
        if ($LASTEXITCODE -ne 0) { throw "Regression checks failed: $LASTEXITCODE" }
        & java -cp "$testJar;$stdlib" vn.kozu.game.mania.gamestage.render.M4RegressionKt
        if ($LASTEXITCODE -ne 0) { throw "M4 render regression failed: $LASTEXITCODE" }
    }
    & java -cp "$testJar;$stdlib" vn.kozu.game.mania.gamestage.render.perspective.M5ProjectionRegressionKt
    if ($LASTEXITCODE -ne 0) { throw "M5 projection regression failed: $LASTEXITCODE" }
    & java -cp "$testJar;$stdlib" vn.kozu.game.mania.gamestage.render.perspective.M5FrameRegressionKt
    if ($LASTEXITCODE -ne 0) { throw "M5 frame regression failed: $LASTEXITCODE" }
    & java -cp "$testJar;$stdlib" vn.kozu.game.mania.skin.M5SkinRegressionKt
    if ($LASTEXITCODE -ne 0) { throw "M5.4 skin regression failed: $LASTEXITCODE" }
    & java -cp "$testJar;$stdlib" vn.kozu.game.mania.gamestage.render.perspective.M5PlannerRegressionKt
    if ($LASTEXITCODE -ne 0) { throw "M5.5 planner regression failed: $LASTEXITCODE" }
    if ($M5Only) { return }
    foreach ($name in $settingsFiles) {
        Copy-Item -LiteralPath (Join-Path $PSScriptRoot "$name.kt.txt") -Destination (Join-Path $runDirectory "$name.kt")
    }
    $settingsSources = @($settingsFiles | ForEach-Object { Join-Path $runDirectory "$_.kt" })
    & java -cp "$compiler;$stdlib;$reflect;$coroutines;$annotations" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler `
        -no-stdlib -no-reflect -classpath "$stdlib;$annotations" -d $settingsJar `
        (Join-Path $stage 'engine\NoteScroll.kt') `
        (Join-Path $stage 'settings\GameSettings.kt') $settingsSources
    if ($LASTEXITCODE -ne 0) { throw "Settings compilation failed: $LASTEXITCODE" }
    & java -cp "$settingsJar;$stdlib" vn.kozu.game.mania.gamestage.ui.M2SettingsRegressionKt $runDirectory
    if ($LASTEXITCODE -ne 0) { throw "Settings regression failed: $LASTEXITCODE" }
    foreach ($name in $focusFiles) {
        Copy-Item -LiteralPath (Join-Path $PSScriptRoot "$name.kt.txt") -Destination (Join-Path $runDirectory "$name.kt")
    }
    $focusSources = @($focusFiles | ForEach-Object { Join-Path $runDirectory "$_.kt" })
    & java -cp "$compiler;$stdlib;$reflect;$coroutines;$annotations" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler `
        -no-stdlib -no-reflect -classpath "$stdlib;$annotations" -d $focusJar `
        (Join-Path $stage 'audio\GameAudioFocus.kt') $focusSources
    if ($LASTEXITCODE -ne 0) { throw "Audio focus compilation failed: $LASTEXITCODE" }
    & java -cp "$focusJar;$stdlib" vn.kozu.game.mania.gamestage.audio.M2FocusRegressionKt
    if ($LASTEXITCODE -ne 0) { throw "Audio focus regression failed: $LASTEXITCODE" }
} finally {
    if (Test-Path -LiteralPath $fixture) { Remove-Item -LiteralPath $fixture }
    if (Test-Path -LiteralPath $m2Fixture) { Remove-Item -LiteralPath $m2Fixture }
    if (Test-Path -LiteralPath $m3Fixture) { Remove-Item -LiteralPath $m3Fixture }
    if (Test-Path -LiteralPath $m4Fixture) { Remove-Item -LiteralPath $m4Fixture }
    if (Test-Path -LiteralPath $m5ProjectionFixture) { Remove-Item -LiteralPath $m5ProjectionFixture }
    if (Test-Path -LiteralPath $m5FrameFixture) { Remove-Item -LiteralPath $m5FrameFixture }
    if (Test-Path -LiteralPath $m5SkinFixture) { Remove-Item -LiteralPath $m5SkinFixture }
    if (Test-Path -LiteralPath $m5PlannerFixture) { Remove-Item -LiteralPath $m5PlannerFixture }
    if (Test-Path -LiteralPath $settingsStub) { Remove-Item -LiteralPath $settingsStub }
    if (Test-Path -LiteralPath $testJar) { Remove-Item -LiteralPath $testJar }
    if (Test-Path -LiteralPath $settingsJar) { Remove-Item -LiteralPath $settingsJar }
    if (Test-Path -LiteralPath $focusJar) { Remove-Item -LiteralPath $focusJar }
    foreach ($name in ($settingsFiles + $focusFiles)) {
        $file = Join-Path $runDirectory "$name.kt"
        if (Test-Path -LiteralPath $file) { Remove-Item -LiteralPath $file }
    }
    Remove-Item -LiteralPath $runDirectory -Recurse -Force
}
