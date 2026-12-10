@echo off
rem Build Shell.jar with JDK 21 (no Gradle/Maven needed).
setlocal
cd /d "%~dp0.."
if exist out rmdir /s /q out
mkdir out
dir /s /b src\main\java\*.java > out\sources.txt
javac -encoding UTF-8 -d out @out\sources.txt || goto :error
if not exist dist mkdir dist
jar --create --file dist\Shell.jar --main-class ua.kpi.shell.Launcher -C out . || goto :error
echo.
echo Done: dist\Shell.jar
exit /b 0
:error
echo Build failed
exit /b 1
