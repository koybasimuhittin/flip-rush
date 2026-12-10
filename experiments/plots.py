"""Draws the experiment charts from the CSV files in this folder."""
import csv
import os
from collections import defaultdict

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt

HERE = os.path.dirname(os.path.abspath(__file__))

# Validated categorical slots (fixed order) + text inks.
BLUE, ORANGE, AQUA = "#2a78d6", "#eb6834", "#1baf7a"
INK, MUTED, GRID, SURFACE = "#1f1f1d", "#6b6a63", "#e6e4dd", "#ffffff"

plt.rcParams.update({
    "font.size": 13, "axes.titlesize": 15, "axes.titleweight": "bold",
    "axes.edgecolor": MUTED, "axes.labelcolor": INK, "xtick.color": MUTED, "ytick.color": MUTED,
    "text.color": INK, "axes.spines.top": False, "axes.spines.right": False,
    "axes.grid": True, "grid.color": GRID, "grid.linewidth": 0.8, "axes.axisbelow": True,
    "figure.facecolor": SURFACE, "axes.facecolor": SURFACE, "legend.frameon": False,
})


def read(name):
    path = os.path.join(HERE, name)
    if not os.path.exists(path):
        return []
    with open(path) as f:
        return list(csv.DictReader(f))


def save(fig, name):
    fig.tight_layout()
    fig.savefig(os.path.join(HERE, name), dpi=200)
    plt.close(fig)
    print("wrote", name)


def mode_label(mode, window):
    return "Safe (one lock)" if mode == "safe" else f"Unsafe, {window} ms window"


# ---------------------------------------------------------------- E2 / E3
def e2():
    rows = read("e2_contention.csv")
    if not rows:
        return
    groups = defaultdict(lambda: [0, 0, 0])  # rounds, one, multi
    for r in rows:
        key = (r["mode"], int(r["race_window_ms"]))
        g = groups[key]
        g[0] += int(r["rounds"])
        g[1] += int(r["one_winner"])
        g[2] += int(r["multi_winner"])
    keys = sorted(groups, key=lambda k: (k[0] != "safe", k[1]))
    labels = [mode_label(*k) for k in keys]
    one = [100 * groups[k][1] / groups[k][0] for k in keys]
    multi = [100 * groups[k][2] / groups[k][0] for k in keys]

    fig, ax = plt.subplots(figsize=(9, 3.8))
    y = range(len(keys))
    ax.barh(y, one, color=BLUE, height=0.55, label="Exactly one player got the card", edgecolor=SURFACE, linewidth=2)
    ax.barh(y, multi, left=one, color=ORANGE, height=0.55, label="Two or more players got the card",
            edgecolor=SURFACE, linewidth=2)
    for i, k in enumerate(keys):
        ax.text(101, i, f"{multi[i]:.1f}% broken  ({groups[k][2]:,} / {groups[k][0]:,} rounds)",
                va="center", fontsize=12, color=INK)
    ax.set_yticks(list(y), labels)
    ax.invert_yaxis()
    ax.set_xlim(0, 100)
    ax.set_xlabel("% of rounds (4 bots tap the same card at the same moment)")
    ax.set_title("Who gets the card when everyone taps it at once?", loc="left")
    ax.grid(axis="y", visible=False)
    ax.legend(loc="upper center", bbox_to_anchor=(0.5, -0.32), ncol=2)
    save(fig, "e2_contention.png")


# ---------------------------------------------------------------- E1 / E3
def e1():
    rows = read("e1_correctness.csv")
    if not rows:
        return
    agg = defaultdict(lambda: [0, 0, 0])  # matches, doubles, view mismatch
    for r in rows:
        key = (r["mode"], int(r["race_window_ms"]), int(r["rooms"]))
        agg[key][0] += int(r["matches"])
        agg[key][1] += int(r["double_collected"])
        agg[key][2] += int(r["view_mismatch"])
    modes = sorted({(k[0], k[1]) for k in agg}, key=lambda k: (k[0] != "safe", k[1]))
    rooms = sorted({k[2] for k in agg})
    colors = [BLUE, ORANGE, AQUA]
    fig, ax = plt.subplots(figsize=(9, 4.4))
    width = 0.26
    for mi, m in enumerate(modes):
        xs, vals = [], []
        for ri, rc in enumerate(rooms):
            a = agg[(m[0], m[1], rc)]
            xs.append(ri + (mi - (len(modes) - 1) / 2) * width)
            vals.append(a[1] / a[0] if a[0] else 0)
        ax.bar(xs, vals, width=width - 0.03, color=colors[mi], label=mode_label(*m))
        for x, v in zip(xs, vals):
            ax.text(x, v, f"{v:.2f}", ha="center", va="bottom", fontsize=11, color=INK)
    ax.set_xticks(range(len(rooms)), [f"{r} room{'s' if r > 1 else ''}\n({4 * r} bots)" for r in rooms])
    ax.set_ylabel("cards collected twice\nper match (average)")
    ax.set_title("Is any pair ever collected twice?", loc="left")
    top = max((agg[k][1] / agg[k][0]) for k in agg if agg[k][0]) or 1
    ax.set_ylim(0, top * 1.45)
    ax.legend(loc="upper center", ncol=3, fontsize=11)
    ax.grid(axis="x", visible=False)
    save(fig, "e1_double_collected.png")


# ---------------------------------------------------------------------- E4
def e4():
    rows = read("e4_latency.csv")
    if not rows:
        return
    clients = [int(r["clients"]) for r in rows]
    p50 = [float(r["p50_ms"]) for r in rows]
    p95 = [float(r["p95_ms"]) for r in rows]
    fps = [float(r["flips_per_sec"]) for r in rows]

    fig, ax = plt.subplots(figsize=(9, 4.2))
    ax.plot(clients, p50, color=BLUE, linewidth=2, marker="o", markersize=8, label="median (p50)")
    ax.plot(clients, p95, color=ORANGE, linewidth=2, marker="o", markersize=8, label="p95")
    for x, a, b in zip(clients, p50, p95):
        ax.annotate(f"{b:.1f}", (x, b), textcoords="offset points", xytext=(0, 9), ha="center", fontsize=11)
        ax.annotate(f"{a:.1f}", (x, a), textcoords="offset points", xytext=(0, -18), ha="center", fontsize=11)
    ax.set_xscale("log")
    ax.set_xticks(clients, [str(c) for c in clients])
    ax.minorticks_off()
    ax.set_ylim(0, max(p95) * 1.15)
    ax.set_xlabel("connected bots (4 per room)")
    ax.set_ylabel("FLIP → answer (ms)")
    ax.set_title("Response time as the server gets busier", loc="left")
    ax.legend(loc="upper left")
    save(fig, "e4_latency.png")

    fig, ax = plt.subplots(figsize=(9, 3.6))
    ax.bar([str(c) for c in clients], fps, color=BLUE, width=0.5)
    for i, v in enumerate(fps):
        ax.text(i, v, f"{v:,.0f}", ha="center", va="bottom", fontsize=11)
    ax.set_xlabel("connected bots (4 per room)")
    ax.set_ylabel("card flips per second")
    ax.set_title("Flips handled per second", loc="left")
    ax.grid(axis="x", visible=False)
    save(fig, "e4_throughput.png")


# ---------------------------------------------------------------------- E5
def e5():
    rows = read("e5_slow_client.csv")
    if not rows:
        return
    by = defaultdict(list)
    for r in rows:
        by[r["mode"]].append(r)
    names = {"outbox": "Outbox + writer thread\n(used in Flip Rush)", "direct": "Write inside the room lock"}
    modes = [m for m in ("outbox", "direct") if m in by]
    stall = [sum(int(r["longest_stall_ms"]) for r in by[m]) / len(by[m]) / 1000 for m in modes]
    seconds = int(by[modes[0]][0]["seconds"])
    notes = {"outbox": "the room keeps going", "direct": "the whole room is stuck"}

    fig, ax = plt.subplots(figsize=(9, 3.6))
    ax.barh([names[m] for m in modes], stall, color=[BLUE, ORANGE][: len(modes)], height=0.5)
    for i, (m, v) in enumerate(zip(modes, stall)):
        ax.text(v + seconds * 0.02, i, f"{v:.1f} s  ({notes[m]})", va="center", fontsize=12)
    ax.invert_yaxis()
    ax.set_xlim(0, seconds * 1.75)
    ax.set_xticks(range(seconds + 1))
    ax.set_xlabel(f"longest time no player could flip a card (seconds, out of a {seconds} s test)")
    ax.set_title("One phone stops reading", loc="left")
    ax.grid(axis="y", visible=False)
    save(fig, "e5_slow_client.png")


if __name__ == "__main__":
    e1()
    e2()
    e4()
    e5()
