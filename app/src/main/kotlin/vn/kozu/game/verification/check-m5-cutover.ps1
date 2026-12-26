$ErrorActionPreference = 'Stop'

$game = Split-Path -Parent $PSScriptRoot
$stage = Join-Path $game 'mania\gamestage'
$kotlinRoot = Split-Path -Parent (Split-Path -Parent (Split-Path -Parent $game))
$sources = @(Get-ChildItem -LiteralPath $kotlinRoot -Recurse -Filter '*.kt' -File)
if ($sources.Count -eq 0) { throw 'No app Kotlin sources found' }

$legacy = '\b(LandscapeProjection|drawPerspectivePlayfield|drawPerspectiveNote|drawPerspectiveHold|perspectiveHoldQuad|drawPerspectiveSkin)\b'
$matches = @($sources | Select-String -Pattern $legacy)
if ($matches.Count -gt 0) {
    Write-Output 'Legacy 3D symbols still present:'
    $matches | ForEach-Object { Write-Output "$($_.Path):$($_.LineNumber): $($_.Line.Trim())" }
}

$screen = Get-Content -LiteralPath (Join-Path $stage 'ui\PlayScreen.kt') -Raw
$playType = Get-Content -LiteralPath (Join-Path $stage 'playtype\Landscape3DPerspective.kt') -Raw
$failures = [System.Collections.Generic.List[string]]::new()
if ($matches.Count -gt 0) { $failures.Add('Legacy 3D symbols remain') }
if ($screen -notmatch '\bPerspectiveSurfaceHost\b') { $failures.Add('Perspective GLES host is missing') }
if ($screen -notmatch 'Landscape3DPerspective\s*->\s*Unit') { $failures.Add('Perspective Canvas branch is not empty') }
if ($screen -notmatch '\bdrawPortraitPlayfield\b' -or $screen -notmatch '\bdrawLandscapeVerticalScrolling\b') {
    $failures.Add('A flat 2D rendering route is missing')
}
if ($playType -notmatch 'object\s+Landscape3DPerspective\b' -or
    $playType -notmatch 'storageKey\s*=\s*"LANDSCAPE_3D_PERSPECTIVE"') {
    $failures.Add('Stable 3D mode facade or storage key is missing')
}
if ($failures.Count -gt 0) { throw ($failures -join '; ') }
Write-Output 'Static M5 cutover checks passed; runtime and device gates require separate evidence.'
