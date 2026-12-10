@echo off
rem Збірка програми та запуск модульних тестів (Windows). Потрібен лише JDK 21.
setlocal
cd /d "%~dp0.."
call scripts\build.bat || exit /b 1
if exist outtest rmdir /s /q outtest
mkdir outtest
dir /s /b src\test\java\*.java > outtest\sources.txt
javac -encoding UTF-8 -cp "out;lib\*" -d outtest @outtest\sources.txt || exit /b 1
java -Dfile.encoding=UTF-8 -cp "out;outtest;lib\*" ua.kpi.shell.RunTests outtest || exit /b 1
