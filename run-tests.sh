#!/bin/sh
# Usage: ./run-tests.sh [quick]
cd "$(dirname "$0")"
java -cp out:out-test tictactoe.test.AllTests "$@"
