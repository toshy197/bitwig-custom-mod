@echo off
setlocal
set "HERE=%~dp0"
set "BITWIG_EXE=F:\DAW2\Bitwig Studio.exe"
set "JAVA_EXE=F:\DAW2\jre\bin\javaw.exe"

if not exist "%HERE%build\modloader.jar" (
  echo build\modloader.jar not found. Run build.ps1 first.
  pause
  exit /b 1
)

start "" "%JAVA_EXE%" -cp "%HERE%build\modloader.jar" modloader.ModLauncher "%HERE%." "%BITWIG_EXE%"
endlocal
