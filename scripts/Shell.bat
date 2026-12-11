@echo off
rem Run without exe (Java 21+ required).
start "" javaw -Dfile.encoding=UTF-8 -jar "%~dp0Shell.jar" %*
