#!/bin/sh
# Usage: ./run-client.sh [host] [port] [name]
cd "$(dirname "$0")"
java -jar dist/client.jar "$@"
