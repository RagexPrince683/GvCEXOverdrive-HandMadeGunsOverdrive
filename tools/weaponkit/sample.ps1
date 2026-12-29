param([Parameter(Mandatory=$true)][string]$Review, [switch]$References)
$ErrorActionPreference = 'Stop'
$root = Resolve-Path "$PSScriptRoot/../.."
$jdk = (Get-Item "$env:USERPROFILE/.gradle/jdks/*-8-*/bin/javac.exe" | Select-Object -First 1).DirectoryName
$modules = "$env:USERPROFILE/.gradle/caches/modules-2/files-2.1"
$gson = (Get-Item "$modules/com.google.code.gson/gson/2.10.1/*/gson-*.jar" | Select-Object -First 1).FullName
$lwjgl = (Get-Item "$modules/org.lwjgl.lwjgl/lwjgl/2.9.*/*/lwjgl-*.jar" | Select-Object -First 1).FullName
if (!$jdk -or !$gson -or !$lwjgl) { throw 'Missing Gradle Java 8, Gson or LWJGL cache' }
$classes = "$root/HMG/build/classes/java/main"
$classpath = "$classes;$gson;$lwjgl;$Review"
$exporter = Get-Item "$PSScriptRoot/Export.java"
$compiled = Get-Item "$Review/Export.class" -ErrorAction SilentlyContinue
$loader = Get-Item "$classes/handmadeguns/client/modelLoader/blockbench/BlockbenchProject.class"
if (!$compiled -or $compiled.LastWriteTime -lt $exporter.LastWriteTime -or $compiled.LastWriteTime -lt $loader.LastWriteTime) {
    & "$jdk/javac.exe" -cp $classpath -d $Review $exporter.FullName
    if ($LASTEXITCODE) {exit $LASTEXITCODE}
}
if ($References) {
    $pairs = Get-Content -Raw -Encoding UTF8 "$Review/pairs.json" | ConvertFrom-Json
    foreach ($pair in $pairs) {
        & "$jdk/java.exe" '-Djava.awt.headless=true' -cp $classpath Export --geometry $pair.model $pair.texture "$Review/$($pair.reference)"
        if ($LASTEXITCODE) {exit $LASTEXITCODE}
    }
    exit 0
}
& "$jdk/java.exe" '-Djava.awt.headless=true' -cp $classpath Export $Review
exit $LASTEXITCODE
