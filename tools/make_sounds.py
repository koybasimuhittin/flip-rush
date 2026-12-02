"""Generates Flip Rush's background music and sound effects from scratch.

Everything is synthesized with plain math (sine / triangle / soft square waves,
noise and envelopes), so the sounds are our own and need no license.

    python3 tools/make_sounds.py

Writes 16-bit mono WAV files to android/app/src/main/res/raw/.
"""
import os
import wave

import numpy as np

RATE = 22050
OUT = os.path.join(os.path.dirname(__file__), "..", "android", "app", "src", "main", "res", "raw")
rng = np.random.default_rng(436)


# ------------------------------------------------------------------ helpers

def t_axis(seconds):
    return np.arange(int(RATE * seconds)) / RATE


def note(name):
    """'A4' -> frequency in Hz."""
    names = {"C": -9, "C#": -8, "D": -7, "D#": -6, "E": -5, "F": -4, "F#": -3,
             "G": -2, "G#": -1, "A": 0, "A#": 1, "B": 2}
    pitch, octave = name[:-1], int(name[-1])
    return 440.0 * 2 ** ((names[pitch] + 12 * (octave - 4)) / 12)


def sine(f, sec, phase=0.0):
    return np.sin(2 * np.pi * f * t_axis(sec) + phase)


def triangle(f, sec):
    x = (f * t_axis(sec)) % 1.0
    return 4 * np.abs(x - 0.5) - 1


def soft_square(f, sec, harmonics=5):
    """Square wave built from a few odd harmonics: rounder than a real square."""
    t = t_axis(sec)
    out = np.zeros_like(t)
    for k in range(1, 2 * harmonics, 2):
        out += np.sin(2 * np.pi * f * k * t) / k
    return out * (4 / np.pi) * 0.8


def bell(f, sec):
    """Bell / chime: a few partials that fade at different speeds."""
    t = t_axis(sec)
    return (np.sin(2 * np.pi * f * t) * np.exp(-t * 4)
            + 0.5 * np.sin(2 * np.pi * f * 2.0 * t) * np.exp(-t * 7)
            + 0.25 * np.sin(2 * np.pi * f * 3.01 * t) * np.exp(-t * 10))


def env(sig, attack=0.005, release=0.05, decay=None):
    """Attack/release envelope, optional exponential decay."""
    n = len(sig)
    e = np.ones(n)
    a = max(1, int(attack * RATE))
    r = max(1, int(release * RATE))
    e[:a] = np.linspace(0, 1, a)
    e[-r:] *= np.linspace(1, 0, r)
    if decay:
        e *= np.exp(-np.arange(n) / RATE * decay)
    return sig * e


def noise(sec):
    return rng.uniform(-1, 1, int(RATE * sec))


def lowpass(sig, strength=0.85):
    """One-pole low-pass filter: higher strength = darker."""
    out = np.empty_like(sig)
    y = 0.0
    for i, x in enumerate(sig):
        y = strength * y + (1 - strength) * x
        out[i] = y
    return out


def place(track, sig, at_sec, gain=1.0):
    start = int(at_sec * RATE)
    end = min(len(track), start + len(sig))
    track[start:end] += sig[: end - start] * gain


def save(name, sig, peak=0.9):
    sig = sig / max(1e-9, np.max(np.abs(sig))) * peak
    data = (sig * 32767).astype("<i2").tobytes()
    path = os.path.join(OUT, name + ".wav")
    with wave.open(path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(data)
    print("wrote", os.path.normpath(path), "%.2fs" % (len(sig) / RATE))


# -------------------------------------------------------------------- music

def music():
    """16 second loop, 120 BPM, chords C - Am - F - G twice.
    Soft kick + hats, triangle bass, plucky arpeggio, simple bell melody."""
    bpm = 120
    beat = 60 / bpm
    bars = 8
    total = bars * 4 * beat
    track = np.zeros(int(total * RATE))

    chords = [["C3", "E4", "G4", "C5"], ["A2", "C4", "E4", "A4"],
              ["F2", "A3", "C4", "F4"], ["G2", "B3", "D4", "G4"]] * 2

    for bar, chord in enumerate(chords):
        bar_start = bar * 4 * beat
        root = note(chord[0])
        # bass: eighth notes, root / octave
        for e in range(8):
            f = root if e % 2 == 0 else root * 2
            place(track, env(triangle(f, beat / 2 * 0.9), 0.005, 0.03), bar_start + e * beat / 2, 0.35)
        # arpeggio: sixteenth notes over the upper chord tones
        tones = [note(n) for n in chord[1:]] + [note(chord[2]) * 2]
        for s in range(16):
            f = tones[[0, 1, 2, 3, 2, 1, 0, 1][s % 8]]
            pluck = env(soft_square(f, beat / 4, 3), 0.002, 0.02, decay=18)
            place(track, pluck, bar_start + s * beat / 4, 0.10)
        # drums: kick on 1 and 3, hat on off-beats
        for b in range(4):
            if b % 2 == 0:
                t = t_axis(0.25)
                kick = np.sin(2 * np.pi * (50 + 90 * np.exp(-t * 30)) * t) * np.exp(-t * 14)
                place(track, kick, bar_start + b * beat, 0.45)
            hat = env(np.diff(noise(0.05), prepend=0), 0.001, 0.01, decay=60)
            place(track, hat, bar_start + b * beat + beat / 2, 0.06)

    # melody (beats from loop start, note, length in beats)
    melody = [
        (0, "E5", 1), (1, "G5", 1), (2, "C6", 1.5), (3.5, "B5", 0.5),
        (4, "A5", 1), (5, "G5", 1), (6, "E5", 2),
        (8, "F5", 1), (9, "A5", 1), (10, "C6", 1), (11, "A5", 1),
        (12, "B5", 1), (13, "G5", 1), (14, "D5", 2),
        (16, "E5", 0.5), (16.5, "G5", 0.5), (17, "C6", 1), (18, "D6", 1), (19, "E6", 1),
        (20, "C6", 1), (21, "A5", 1), (22, "E5", 2),
        (24, "F5", 1), (25, "G5", 1), (26, "A5", 1), (27, "C6", 1),
        (28, "B5", 1.5), (29.5, "A5", 0.5), (30, "G5", 2),
    ]
    for start, n, length in melody:
        place(track, bell(note(n), length * beat + 0.3), start * beat, 0.22)

    track = lowpass(track, 0.35)
    # short fades at the seam so the loop does not click
    fade = int(0.01 * RATE)
    track[:fade] *= np.linspace(0, 1, fade)
    track[-fade:] *= np.linspace(1, 0, fade)
    save("music", track, peak=0.8)


# ------------------------------------------------------------ sound effects

def sfx_flip():
    t = t_axis(0.09)
    swoosh = lowpass(noise(0.09), 0.6) * np.exp(-t * 40)
    blip = np.sin(2 * np.pi * (600 + 2500 * t) * t) * np.exp(-t * 45)
    save("sfx_flip", swoosh * 0.6 + blip * 0.5, 0.7)


def sfx_match():
    out = np.zeros(int(0.6 * RATE))
    place(out, bell(note("E6"), 0.5), 0.0, 0.8)
    place(out, bell(note("A6"), 0.5), 0.09, 1.0)
    save("sfx_match", out, 0.8)


def sfx_wrong():
    out = np.zeros(int(0.35 * RATE))
    place(out, env(soft_square(note("A3"), 0.14, 3), 0.005, 0.03), 0.0, 0.6)
    place(out, env(soft_square(note("E3"), 0.2, 3), 0.005, 0.08, decay=6), 0.13, 0.6)
    save("sfx_wrong", lowpass(out, 0.5), 0.6)


def sfx_taken():
    save("sfx_taken", env(triangle(330, 0.08), 0.002, 0.03, decay=25), 0.5)


def sfx_start():
    out = np.zeros(int(0.6 * RATE))
    for i, n in enumerate(["C5", "E5", "G5", "C6"]):
        place(out, env(soft_square(note(n), 0.18, 4), 0.003, 0.05, decay=8), i * 0.08, 0.6)
    save("sfx_start", lowpass(out, 0.3), 0.7)


def sfx_end():
    out = np.zeros(int(1.6 * RATE))
    for i, n in enumerate(["C5", "E5", "G5"]):
        place(out, env(soft_square(note(n), 0.16, 4), 0.003, 0.04), i * 0.14, 0.5)
    for n in ["C5", "E5", "G5", "C6"]:  # final chord
        place(out, env(soft_square(note(n), 1.0, 4), 0.01, 0.4, decay=1.5), 0.45, 0.35)
    place(out, bell(note("C7"), 1.0), 0.45, 0.3)
    save("sfx_end", lowpass(out, 0.3), 0.8)


def sfx_peek():
    """Magic shimmer: fast rising arpeggio of high bells + sparkle."""
    out = np.zeros(int(0.9 * RATE))
    for i, n in enumerate(["C6", "E6", "G6", "B6", "D7", "G7"]):
        place(out, bell(note(n), 0.5), i * 0.05, 0.5)
    t = t_axis(0.9)
    sparkle = np.diff(noise(0.9), prepend=0) * np.exp(-t * 4) * (np.sin(2 * np.pi * 18 * t) > 0.6)
    place(out, sparkle, 0.0, 0.15)
    save("sfx_peek", out, 0.75)


def sfx_freeze():
    """Ice: glassy inharmonic bells sliding down, plus a crackle."""
    out = np.zeros(int(1.0 * RATE))
    for i, f in enumerate([2600, 2100, 1750, 1400]):
        t = t_axis(0.6)
        glass = (np.sin(2 * np.pi * f * t) + 0.6 * np.sin(2 * np.pi * f * 2.76 * t)) * np.exp(-t * 6)
        place(out, glass, i * 0.07, 0.4)
    t = t_axis(0.5)
    crackle = noise(0.5) * (rng.uniform(0, 1, len(t)) > 0.97) * np.exp(-t * 6)
    place(out, crackle, 0.0, 0.8)
    save("sfx_freeze", out, 0.7)


def sfx_steal():
    """Coin: two quick bright notes."""
    out = np.zeros(int(0.5 * RATE))
    place(out, env(soft_square(note("B5"), 0.07, 4), 0.002, 0.01), 0.0, 0.5)
    place(out, env(soft_square(note("E6"), 0.4, 4), 0.002, 0.1, decay=7), 0.07, 0.5)
    save("sfx_steal", lowpass(out, 0.2), 0.7)


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    music()
    sfx_flip()
    sfx_match()
    sfx_wrong()
    sfx_taken()
    sfx_start()
    sfx_end()
    sfx_peek()
    sfx_freeze()
    sfx_steal()
