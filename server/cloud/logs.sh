#!/bin/sh
# Follow the cloud server's log (Ctrl-C to stop).
gcloud compute ssh flip-rush-server --project=flip-rush-68d93e --zone=europe-west3-b --quiet \
  --command='sudo journalctl -u flip-rush -f -n 20 -o cat'
