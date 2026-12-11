@echo off
rem Usage: run-client.bat [host] [port] [name]
cd /d "%~dp0"
start "" javaw -jar dist\client.jar %*
