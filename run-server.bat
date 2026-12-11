@echo off
rem Usage: run-server.bat [port]
cd /d "%~dp0"
java -jar dist\server.jar %*
