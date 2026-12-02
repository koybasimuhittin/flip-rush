#!/bin/sh
# Runs all experiments (PLAN.md section 7) and draws the charts.
# Takes about 30 minutes. Results: experiments/*.csv and experiments/*.png
set -e
cd "$(dirname "$0")"
OUT=$(pwd)
cd ../bots
mkdir -p out
javac -d out ../server/src/*.java src/*.java
rm -f "$OUT"/e1_correctness.csv "$OUT"/e2_contention.csv "$OUT"/e4_latency.csv "$OUT"/e5_slow_client.csv

# E2 + E3: same card at the same time, 10 x 1000 rounds per mode
for mode in safe unsafe0 unsafe2; do
  for run in 1 2 3 4 5 6 7 8 9 10; do
    java -cp out Experiments e2 $mode --out "$OUT"
  done
done

# E4: latency with 1, 10, 50, 100 rooms
java -cp out Experiments e4 --out "$OUT"

# E5: one slow phone, Outbox design vs writing inside the room lock
for run in 1 2 3; do
  java -cp out Experiments e5 outbox --out "$OUT"
  java -cp out Experiments e5 direct --out "$OUT"
done

# E1 + E3: full matches under load, 10 runs x (1, 10, 50 rooms) per mode
for mode in safe unsafe0 unsafe1; do
  java -cp out Experiments e1 $mode --out "$OUT"
done

python3 "$OUT/plots.py"
