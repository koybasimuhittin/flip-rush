#!/bin/sh
# Compile and start the server. Extra options are passed on, e.g.:
#   ./run.sh --port 5050 --min-players 1
cd "$(dirname "$0")"
mkdir -p out
javac -d out src/*.java && java -cp out GameServer "$@"
