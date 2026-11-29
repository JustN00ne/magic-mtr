param(
    [Parameter(Mandatory = $true)][string]$ProjectDir,
    [string[]]$Versions = @("1.20.1", "1.20.4", "1.19.4", "1.19.2", "1.18.2", "1.17.1", "1.16.5"),
    # Where each version's copy of the project is built. Defaults to <drive of the project>\magic_build\<project
    # folder>: the builds take several GB and C: (where %TEMP% is) is nearly full, and a short path keeps Loom's
    # deep cache paths under Windows' 260-character limit so they can be deleted.
    [string]$WorkDir
)

# Windows port of build_mod.sh: builds each Minecraft version in its own copy of the project
# (parallel/consecutive builds must not share build/ outputs) and collects the jars in dist_builds.
$ErrorActionPreference = "Continue"
$dist = Join-Path $ProjectDir "dist_builds"
$logs = Join-Path $ProjectDir "build_logs"
if (-not $WorkDir) {
    $WorkDir = Join-Path ((Split-Path (Resolve-Path $ProjectDir).Path -Qualifier) + "\") (Join-Path "magic_build" (Split-Path (Resolve-Path $ProjectDir).Path -Leaf))
}
$work = $WorkDir
New-Item -ItemType Directory -Force $dist, $logs, $work | Out-Null

$props = Get-Content (Join-Path $ProjectDir "gradle.properties")
$modVersion = (($props | Where-Object { $_ -match '^mod_version=' }) -split '=', 2)[1]
$summary = @()

# Deletes a build folder, long paths included (Remove-Item fails on paths over 260 characters).
function Remove-BuildDir([string]$path) {
    # Gradle's single-use daemon can still hold files in .gradle for a moment after the build ends, so retry.
    for ($try = 0; $try -lt 10 -and (Test-Path $path); $try++) {
        if ($try -gt 0) { Start-Sleep -Seconds 2 }
        cmd /c rd /s /q "\\?\$path" 2>$null
    }
    if (Test-Path $path) { Write-Host "Could not delete $path (files still in use)" }
}

foreach ($ver in $Versions) {
    $dir = Join-Path $work $ver
    Remove-BuildDir $dir
    New-Item -ItemType Directory -Force $dir | Out-Null
    robocopy $ProjectDir $dir /E /NFL /NDL /NJH /NJS /NP /XD .git .gradle .idea build build_logs dist_builds run Minecraft-Transit-Railway-master Transport-Simulation-Core-master | Out-Null

    $log = Join-Path $logs "build-$ver.log"
    Write-Host "BUILDING $ver"
    Push-Location $dir
    & .\gradlew.bat build "-Pminecraft_version=$ver" --no-daemon --console=plain *> $log
    $code = $LASTEXITCODE
    Pop-Location

    $jar = Get-ChildItem (Join-Path $dir "build\libs") -Filter *.jar -ErrorAction SilentlyContinue | Where-Object { $_.Name -notmatch '-sources' } | Select-Object -First 1
    if ($code -eq 0 -and $jar) {
        $out = Join-Path $dist "MAGIC-$modVersion-$ver.jar"
        Copy-Item $jar.FullName $out -Force
        $summary += "$ver SUCCESS $out"
        Remove-BuildDir $dir
    } else {
        $summary += "$ver FAILED (exit $code) see $log"
    }
    Write-Host $summary[-1]
}

$summary | Set-Content (Join-Path $logs "summary.txt")
$summary
