# Builds TachiRedo-Setup.exe. Run after `gradlew -p desktop createDistributable`. Needs nothing beyond Windows itself.
param([string]$Version = "0.0.11-beta.1", [string]$Out = "$PSScriptRoot\..\build\TachiRedo-Setup.exe")
$ErrorActionPreference = 'Stop'
$work = Join-Path ([IO.Path]::GetTempPath()) "tachiredo-setup"
Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue
New-Item $work -ItemType Directory | Out-Null
Compress-Archive -Path "$PSScriptRoot\..\build\compose\binaries\main\app\TachiRedo" -DestinationPath "$work\app.zip"
(Get-Content "$PSScriptRoot\Setup.cs" -Raw).Replace('VERSION', $Version) | Set-Content "$work\Setup.cs" -Encoding UTF8
$target = [IO.Path]::GetFullPath($Out)
$csc = "$env:WINDIR\Microsoft.NET\Framework64\v4.0.30319\csc.exe"
& $csc /nologo /target:winexe /optimize "/win32icon:$PSScriptRoot\..\src\main\resources\icon.ico" "/out:$target" "/resource:$work\app.zip,app.zip" "/resource:$PSScriptRoot\uninstall.cmd,uninstall.cmd" `
    /r:System.Windows.Forms.dll /r:System.IO.Compression.dll /r:System.IO.Compression.FileSystem.dll /r:Microsoft.CSharp.dll /r:System.Core.dll "$work\Setup.cs"
if ($LASTEXITCODE -ne 0) { throw "csc failed" }
Get-Item $target | Select-Object FullName, Length
