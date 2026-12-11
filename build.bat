@echo off
rem Compiles everything and builds server.jar and client.jar (needs JDK 17+).
cd /d "%~dp0"
if exist out rmdir /s /q out
if exist out-test rmdir /s /q out-test
if exist dist rmdir /s /q dist
mkdir out out-test dist
dir /s /b src\*.java > sources.txt
dir /s /b test\*.java > tests.txt
javac --release 17 -encoding UTF-8 -d out @sources.txt || goto :error
javac --release 17 -encoding UTF-8 -cp out -d out-test @tests.txt || goto :error
del sources.txt tests.txt
jar --create --file dist\server.jar --main-class tictactoe.server.TicTacToeServer -C out tictactoe/common -C out tictactoe/server || goto :error
jar --create --file dist\client.jar --main-class tictactoe.client.ClientMain -C out tictactoe/common -C out tictactoe/client || goto :error
echo Built dist\server.jar and dist\client.jar
goto :eof
:error
echo BUILD FAILED
exit /b 1
