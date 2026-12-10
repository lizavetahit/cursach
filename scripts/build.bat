@echo off
rem Збірка Shell.jar за допомогою JDK 21 (потрібен лише JDK, без Gradle/Maven).
setlocal
cd /d "%~dp0.."
if exist out rmdir /s /q out
mkdir out
dir /s /b src\main\java\*.java > out\sources.txt
javac -encoding UTF-8 -d out @out\sources.txt || goto :error
if not exist dist mkdir dist
jar --create --file dist\Shell.jar --main-class ua.kpi.shell.Launcher -C out . || goto :error
echo.
echo Готово: dist\Shell.jar
exit /b 0
:error
echo Помилка збірки
exit /b 1
