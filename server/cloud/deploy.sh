#!/bin/sh
# Build the server and (re)start it on the cloud machine.
set -e
cd "$(dirname "$0")/.."
PROJECT=flip-rush-68d93e
ZONE=europe-west3-b
VM=flip-rush-server

rm -rf out/cloud
mkdir -p out/cloud/classes
javac --release 21 -d out/cloud/classes src/*.java
jar cfe out/cloud/flip-rush.jar GameServer -C out/cloud/classes .

gcloud compute scp out/cloud/flip-rush.jar cloud/flip-rush.service "$VM:/tmp/" --project=$PROJECT --zone=$ZONE --quiet
gcloud compute ssh $VM --project=$PROJECT --zone=$ZONE --quiet --command='
  set -e
  command -v java >/dev/null || { sudo apt-get update -qq; sudo apt-get install -y -qq openjdk-21-jre-headless >/dev/null; }
  sudo install -D -m 644 /tmp/flip-rush.jar /opt/flip-rush/flip-rush.jar
  sudo install -m 644 /tmp/flip-rush.service /etc/systemd/system/flip-rush.service
  sudo systemctl daemon-reload
  sudo systemctl enable -q flip-rush
  sudo systemctl restart flip-rush
  sleep 2
  systemctl is-active flip-rush
  journalctl -u flip-rush -n 5 --no-pager -o cat 2>/dev/null || sudo journalctl -u flip-rush -n 5 --no-pager -o cat
'
