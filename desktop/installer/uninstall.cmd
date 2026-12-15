@echo off
rem Removes the program, its shortcuts and its Windows entry. The library in %APPDATA%\TachiRedo stays.
setlocal
set "DEST=%LOCALAPPDATA%\Programs\TachiRedo"
powershell -NoProfile -ExecutionPolicy Bypass -Command "foreach($p in @(([Environment]::GetFolderPath('Programs')+'\TachiRedo.lnk'),([Environment]::GetFolderPath('Desktop')+'\TachiRedo.lnk'))){Remove-Item -LiteralPath $p -ErrorAction SilentlyContinue}"
reg delete "HKCU\Software\Microsoft\Windows\CurrentVersion\Uninstall\TachiRedo" /f >nul 2>&1
rem This file lives in the folder being removed, so the removal runs after it has ended
start "" /b cmd /c "ping -n 3 127.0.0.1 >nul & rmdir /s /q "%DEST%""
