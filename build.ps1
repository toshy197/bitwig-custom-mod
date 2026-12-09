$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $root

$asmJar = Join-Path $root "tools\asm.jar"
$jarExe = "C:\Program Files\Java\jdk-17\bin\jar.exe"

Remove-Item "build" -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force "build\loader","mods" | Out-Null

Write-Host "1. Building multi-mod loader (build\modloader.jar)..."
$loaderSrc = (Get-ChildItem "loader\src\modloader" -Recurse -Filter "*.java").FullName
javac --release 17 -cp $asmJar -d "build\loader" $loaderSrc
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Push-Location "build\loader"
& $jarExe xf $asmJar org
Pop-Location
& $jarExe cf "build\modloader.jar" -C "build\loader" .
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Write-Host "2. Building mods into mods\*.jar..."
Get-ChildItem "mods-src" -Directory | ForEach-Object {
    $modName = $_.Name
    $modSrcDir = Join-Path $_.FullName "src"
    $modResDir = Join-Path $_.FullName "resources"
    $outClasses = Join-Path $root "build\mods\$modName"
    New-Item -ItemType Directory -Force $outClasses | Out-Null

    $javaFiles = (Get-ChildItem $modSrcDir -Recurse -Filter "*.java").FullName
    Write-Host "   - $modName"
    javac --release 17 -cp "build\modloader.jar" -d $outClasses $javaFiles
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

    if (Test-Path $modResDir) {
        Copy-Item "$modResDir\*" $outClasses -Recurse -Force
    }
    $outJar = Join-Path $root "mods\$modName.jar"
    & $jarExe cf $outJar -C $outClasses .
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}

Write-Host "Done:"
Get-Item "build\modloader.jar","mods\*.jar" | Select-Object Name,Length
