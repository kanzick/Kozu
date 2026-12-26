param(
    [Parameter(Mandatory = $true)]
    [string] $OutputDirectory,
    [Parameter(Mandatory = $true)]
    [string] $Serial,
    [switch] $IncludeAudio,
    [switch] $IncludeDatabase,
    [switch] $IncludeGl,
    [switch] $GlOnly,
    [switch] $M54Only,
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
$m2Fixture = Join-Path $runDirectory 'M2Regression.kt'
$m2AudioFixture = Join-Path $runDirectory 'M2AndroidAudio.kt'
$m3DatabaseFixture = Join-Path $runDirectory 'M3AndroidDatabase.kt'
$m3DatabaseStub = Join-Path $runDirectory 'M3DatabaseTransactionStub.kt'
$m4HoldFixture = Join-Path $runDirectory 'M4HoldAndroidRegression.kt'
$m5GlFixture = Join-Path $runDirectory 'M5GlSmoke.kt'
$m5GlEntryFixture = Join-Path $runDirectory 'M5GlAndroidRegression.kt'
$m54GlFixture = Join-Path $runDirectory 'M5SkinGlRegression.kt'
$settingsStub = Join-Path $runDirectory 'M1SettingsStub.kt'
$classJar = Join-Path $runDirectory 'test-classes.jar'
$dex = Join-Path $runDirectory 'classes.dex'
$archive = Join-Path $runDirectory 'test.zip'
$remoteDirectory = "kozu-m1-$id"
$remoteCreated = $false
try {
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'M1AndroidRegression.kt.txt') -Destination $fixture
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'M2Regression.kt.txt') -Destination $m2Fixture
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'M2AndroidAudio.kt.txt') -Destination $m2AudioFixture
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'M3AndroidDatabase.kt.txt') -Destination $m3DatabaseFixture
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'M3DatabaseTransactionStub.kt.txt') -Destination $m3DatabaseStub
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'M4HoldAndroidRegression.kt.txt') -Destination $m4HoldFixture
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'M5GlSmoke.kt.txt') -Destination $m5GlFixture
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'M5GlAndroidRegression.kt.txt') -Destination $m5GlEntryFixture
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'M5SkinGlRegression.kt.txt') -Destination $m54GlFixture
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'M1SettingsStub.kt.txt') -Destination $settingsStub
    if ($M54Only) {
        $sources = @(
            (Join-Path $game 'mania\skin\SkinRenderDescriptor.kt')
            (Join-Path $game 'mania\skin\SkinAtlasLayout.kt')
            (Join-Path $game 'mania\skin\SkinBitmapAtlas.kt')
            (Join-Path $game 'mania\skin\GlesSkinAtlas.kt')
            $m54GlFixture
        )
    } elseif ($GlOnly) {
        $sources = @(
            (Join-Path $stage 'ui\TouchInputRouter.kt')
            (Join-Path $stage 'mods\GameMods.kt')
            (Join-Path $stage 'chart\ManiaChart.kt')
            (Join-Path $stage 'chart\ManiaChartParser.kt')
            (Join-Path $stage 'engine\JudgementEngine.kt')
            (Join-Path $stage 'scoring\Judgement.kt')
            (Join-Path $stage 'scoring\ScoreTracker.kt')
            (Join-Path $stage 'render\RenderSnapshot.kt')
            (Join-Path $stage 'render\perspective\PerspectiveFrameExchange.kt')
            (Join-Path $stage 'render\perspective\PerspectiveFrameBridge.kt')
            (Join-Path $stage 'render\perspective\PerspectivePlanner.kt')
            (Join-Path $stage 'render\perspective\GlesSpriteBatch.kt')
            (Join-Path $stage 'render\perspective\GlesNoteLayer.kt')
            (Join-Path $stage 'render\perspective\PerspectiveVisibility.kt')
            (Join-Path $stage 'render\perspective\PerspectiveSkinTable.kt')
            (Join-Path $stage 'render\perspective\PerspectiveVisibilityBounds.kt')
            (Join-Path $stage 'render\perspective\PerspectiveNotePass.kt')
            (Join-Path $stage 'render\perspective\PerspectiveFieldPass.kt')
            (Join-Path $stage 'render\perspective\PerspectiveCommandRenderer.kt')
            (Join-Path $stage 'render\perspective\PerspectiveScene.kt')
            (Join-Path $stage 'render\perspective\PerspectiveSurfaceRenderer.kt')
            (Join-Path $stage 'render\perspective\PerspectiveSurfaceHost.kt')
            (Join-Path $stage 'render\perspective\PerspectiveProjection.kt')
            (Join-Path $stage 'render\perspective\PerspectiveTouchLayout.kt')
            (Join-Path $stage 'render\perspective\PerspectiveQuadGeometry.kt')
            (Join-Path $stage 'render\perspective\PerspectiveRibbon.kt')
            (Join-Path $stage 'render\perspective\PerspectiveHoldGeometry.kt')
            (Join-Path $game 'mania\skin\SkinRenderDescriptor.kt')
            (Join-Path $game 'mania\skin\SkinAtlasLayout.kt')
            (Join-Path $game 'mania\skin\SkinBitmapAtlas.kt')
            (Join-Path $game 'mania\skin\GlesSkinAtlas.kt')
            (Join-Path $game 'mania\skin\ManiaSkinConfig.kt')
            (Join-Path $game 'mania\skin\ManiaSkin.kt')
            (Join-Path $game 'mania\skin\PerspectiveSkinAssets.kt')
            $m5GlFixture
            $m5GlEntryFixture
        )
    } else {
        $sources = @(
            (Join-Path $stage 'ui\TouchInputRouter.kt')
            (Join-Path $stage 'ui\MotionEventRouter.kt')
            (Join-Path $stage 'audio\GameAudio.kt')
            (Join-Path $stage 'mods\GameMods.kt')
            (Join-Path $stage 'chart\ManiaChart.kt')
            (Join-Path $stage 'chart\ManiaChartParser.kt')
            (Join-Path $stage 'engine\InputScheduler.kt')
            (Join-Path $stage 'engine\JudgementEngine.kt')
            (Join-Path $stage 'engine\GameClock.kt')
            (Join-Path $stage 'engine\GameCore.kt')
            (Join-Path $stage 'engine\NoteScroll.kt')
            (Join-Path $stage 'playtype\HoldGeometry.kt')
            (Join-Path $stage 'playtype\HoldPainter.kt')
            (Join-Path $stage 'render\perspective\GlesSpriteBatch.kt')
            (Join-Path $stage 'render\perspective\GlesNoteLayer.kt')
            (Join-Path $stage 'render\perspective\PerspectiveVisibility.kt')
            (Join-Path $stage 'render\RenderSnapshot.kt')
            (Join-Path $stage 'render\perspective\PerspectiveFrameExchange.kt')
            (Join-Path $stage 'render\perspective\PerspectiveFrameBridge.kt')
            (Join-Path $stage 'render\perspective\PerspectivePlanner.kt')
            (Join-Path $stage 'render\perspective\PerspectiveSkinTable.kt')
            (Join-Path $stage 'render\perspective\PerspectiveVisibilityBounds.kt')
            (Join-Path $stage 'render\perspective\PerspectiveNotePass.kt')
            (Join-Path $stage 'render\perspective\PerspectiveFieldPass.kt')
            (Join-Path $stage 'render\perspective\PerspectiveCommandRenderer.kt')
            (Join-Path $stage 'render\perspective\PerspectiveScene.kt')
            (Join-Path $stage 'render\perspective\PerspectiveSurfaceRenderer.kt')
            (Join-Path $stage 'render\perspective\PerspectiveSurfaceHost.kt')
            (Join-Path $stage 'render\perspective\PerspectiveProjection.kt')
            (Join-Path $stage 'render\perspective\PerspectiveTouchLayout.kt')
            (Join-Path $stage 'render\perspective\PerspectiveQuadGeometry.kt')
            (Join-Path $stage 'render\perspective\PerspectiveRibbon.kt')
            (Join-Path $stage 'render\perspective\PerspectiveHoldGeometry.kt')
            (Join-Path $game 'mania\skin\SkinRenderDescriptor.kt')
            (Join-Path $game 'mania\skin\SkinAtlasLayout.kt')
            (Join-Path $game 'mania\skin\SkinBitmapAtlas.kt')
            (Join-Path $game 'mania\skin\GlesSkinAtlas.kt')
            (Join-Path $game 'mania\skin\ManiaSkinConfig.kt')
            (Join-Path $game 'mania\skin\ManiaSkin.kt')
            (Join-Path $game 'mania\skin\PerspectiveSkinAssets.kt')
            (Join-Path $stage 'scoring\Judgement.kt')
            (Join-Path $stage 'scoring\ScoreTracker.kt')
            $fixture
            $m2Fixture
            $m2AudioFixture
            $settingsStub
            (Join-Path $game 'mania\previewstage\model\Models.kt')
            (Join-Path $game 'mania\previewstage\storage\ScoreDatabase.kt')
            $m3DatabaseFixture
            $m3DatabaseStub
            $m4HoldFixture
            $m5GlFixture
        )
    }
    & java -cp "$compiler;$stdlib;$reflect;$coroutines;$annotations" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler `
        -no-stdlib -no-reflect -classpath "$stdlib;$annotations;$androidJar" -d $classJar $sources
    if ($LASTEXITCODE -ne 0) { throw "Kotlin compilation failed: $LASTEXITCODE" }
    & $d8 --min-api 28 --lib $androidJar --output $runDirectory $classJar $stdlib
    if ($LASTEXITCODE -ne 0) { throw "D8 failed: $LASTEXITCODE" }
    Compress-Archive -LiteralPath $dex -DestinationPath $archive
    & $adb -s $Serial shell ('cd "$TMPDIR" && mkdir ' + $remoteDirectory)
    if ($LASTEXITCODE -ne 0) { throw "Remote test directory already exists or is inaccessible: $remoteDirectory" }
    $remoteCreated = $true
    [Convert]::ToBase64String([IO.File]::ReadAllBytes($archive)) |
        & $adb -s $Serial shell ('cd "$TMPDIR" && cd ' + $remoteDirectory + ' && base64 -d > test.jar')
    if ($LASTEXITCODE -ne 0) { throw "Could not transfer test archive: $LASTEXITCODE" }
    $argsSuffix = if ($IncludeAudio) { ' audio' } else { '' }
    if ($IncludeDatabase) { $argsSuffix += ' database' }
    if ($IncludeGl) { $argsSuffix += ' gl' }
    if ($GlOnly) { $argsSuffix += ' gl-only' }
    $entryClass =
        if ($M54Only) { 'vn.kozu.game.mania.skin.M5SkinGlRegression' }
        elseif ($GlOnly) { 'vn.kozu.game.mania.gamestage.render.perspective.M5GlAndroidRegression' }
        else { 'vn.kozu.game.mania.gamestage.ui.M1AndroidRegression' }
    & $adb -s $Serial shell ('cd "$TMPDIR" && cd ' + $remoteDirectory +
        ' && KOZU_TEST_DIR="$PWD" CLASSPATH=test.jar app_process . ' + $entryClass + $argsSuffix)
    if ($LASTEXITCODE -ne 0) { throw "Android regression failed: $LASTEXITCODE" }
} finally {
    if ($remoteCreated) {
        & $adb -s $Serial shell ('cd "$TMPDIR" && cd ' + $remoteDirectory +
            ' && rm -f test.jar audio.wav m3-scores.db m3-scores.db-journal m3-scores.db-wal m3-scores.db-shm && cd .. && rmdir ' + $remoteDirectory)
        if ($LASTEXITCODE -ne 0) { Write-Warning "Could not remove temporary device directory: $remoteDirectory" }
    }
    foreach ($path in @($fixture, $m2Fixture, $m2AudioFixture, $m3DatabaseFixture, $m3DatabaseStub, $m4HoldFixture, $m5GlFixture, $m5GlEntryFixture, $m54GlFixture, $settingsStub, $classJar, $dex, $archive)) {
        if (Test-Path -LiteralPath $path) { Remove-Item -LiteralPath $path }
    }
    Remove-Item -LiteralPath $runDirectory -Recurse -Force
}
