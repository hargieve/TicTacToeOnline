@echo off
rem Usage: run-tests.bat [quick]
cd /d "%~dp0"
java -cp out;out-test tictactoe.test.AllTests %*
