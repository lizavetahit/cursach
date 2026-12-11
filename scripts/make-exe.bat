@echo off
rem (comment)
rem (comment)
setlocal
cd /d "%~dp0.."
call scripts\build.bat || exit /b 1

rem (comment)
if exist dist\Shell (
  mkdir "%TEMP%\shell_empty" 2>nul
  robocopy "%TEMP%\shell_empty" dist\Shell /MIR /NFL /NDL /NJH /NJS >nul
  rmdir /s /q dist\Shell
)
if exist dist\input rmdir /s /q dist\input

rem (comment)
mkdir dist\input
copy /y dist\Shell.jar dist\input\Shell.jar >nul

jpackage --type app-image --name Shell --input dist\input --main-jar Shell.jar --main-class ua.kpi.shell.Launcher --dest dist --java-options "-Dfile.encoding=UTF-8" --add-modules java.base,java.desktop,java.logging,jdk.crypto.ec --jlink-options "--strip-debug --no-man-pages --no-header-files --compress=2" --app-version 1.0 --vendor "KPI IA-42" --description "Shell - dvopanelnyi failovyi menedzher" || exit /b 1
rmdir /s /q dist\input
echo.
echo Gotovo: dist\Shell\Shell.exe (papku dist\Shell mozhna kopiyuvaty cilkom, Java vstanovlyuvaty ne potribno)
