#!/bin/sh
# Compiles everything and builds server.jar and client.jar (needs JDK 17+).
set -e
cd "$(dirname "$0")"
rm -rf out out-test dist
mkdir -p out out-test dist
javac --release 17 -encoding UTF-8 -d out $(find src -name '*.java')
javac --release 17 -encoding UTF-8 -cp out -d out-test $(find test -name '*.java')
jar --create --file dist/server.jar --main-class tictactoe.server.TicTacToeServer -C out tictactoe/common -C out tictactoe/server
jar --create --file dist/client.jar --main-class tictactoe.client.ClientMain -C out tictactoe/common -C out tictactoe/client
echo "Built dist/server.jar and dist/client.jar"
