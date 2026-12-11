#!/bin/sh
# Usage: ./run-server.sh [port]
cd "$(dirname "$0")"
java -jar dist/server.jar "$@"
