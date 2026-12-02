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


def save(name, sig, peak=0.9, folder=None):
    sig = sig / max(1e-9, np.max(np.abs(sig))) * peak
    data = (sig * 32767).astype("<i2").tobytes()
    path = os.path.join(folder or OUT, name + ".wav")
    with wave.open(path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(data)
    print("wrote", os.path.normpath(path), "%.2fs" % (len(sig) / RATE))


# -------------------------------------------------------------------- music
# Every track is a seamless loop: sound that rings past the end of the loop is
# wrapped around to the start (loop_place), so there is no click at the seam.

def loop_place(track, sig, at_sec, gain=1.0):
    start = int(at_sec * RATE) % len(track)
    first = min(len(sig), len(track) - start)
    track[start:start + first] += sig[:first] * gain
    rest = sig[first:]
    if len(rest):
        track[:len(rest)] += rest[:len(track)] * gain


def loop_lowpass(track, strength):
    """Low-pass for a loop: the filter starts with the sound from the end of
    the loop, so the start and the end still join without a jump."""
    warm = min(len(track), RATE)
    return lowpass(np.concatenate([track[-warm:], track]), strength)[warm:]


def level(track, rms=0.17, peak=0.95):
    """Make all tracks about equally loud."""
    gain = min(rms / np.sqrt(np.mean(track ** 2)), peak / np.max(np.abs(track)))
    return track * gain


def kick(sec=0.25):
    t = t_axis(sec)
    return np.sin(2 * np.pi * (50 + 90 * np.exp(-t * 30)) * t) * np.exp(-t * 14)


def hat(sec=0.05):
    return env(np.diff(noise(sec), prepend=0), 0.001, 0.01, decay=60)


def music_arcade():
    """'Arcade': 120 BPM, C - Am - F - G. Bass, plucky arpeggio, bell melody."""
    beat = 60 / 120
    track = np.zeros(int(32 * beat * RATE))
    chords = [["C3", "E4", "G4", "C5"], ["A2", "C4", "E4", "A4"],
              ["F2", "A3", "C4", "F4"], ["G2", "B3", "D4", "G4"]] * 2
    for bar, chord in enumerate(chords):
        bar_start = bar * 4 * beat
        root = note(chord[0])
        for e in range(8):  # bass: eighth notes, root / octave
            f = root if e % 2 == 0 else root * 2
            loop_place(track, env(triangle(f, beat / 2 * 0.9), 0.005, 0.03), bar_start + e * beat / 2, 0.35)
        tones = [note(n) for n in chord[1:]] + [note(chord[2]) * 2]
        for s16 in range(16):  # arpeggio: sixteenth notes
            f = tones[[0, 1, 2, 3, 2, 1, 0, 1][s16 % 8]]
            loop_place(track, env(soft_square(f, beat / 4, 3), 0.002, 0.02, decay=18), bar_start + s16 * beat / 4, 0.10)
        for b in range(4):  # kick on 1 and 3, hat on off-beats
            if b % 2 == 0:
                loop_place(track, kick(), bar_start + b * beat, 0.45)
            loop_place(track, hat(), bar_start + b * beat + beat / 2, 0.06)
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
        loop_place(track, bell(note(n), length * beat + 0.3), start * beat, 0.22)
    return loop_lowpass(track, 0.35)


def electric_piano(f, sec):
    """Soft electric piano: sine + a little 2nd harmonic, slow tremolo."""
    t = t_axis(sec)
    tone = np.sin(2 * np.pi * f * t) + 0.25 * np.sin(2 * np.pi * 2 * f * t) * np.exp(-t * 3)
    return env(tone * (1 + 0.15 * np.sin(2 * np.pi * 4.5 * t)), 0.01, 0.3, decay=1.2)


def music_lofi():
    """'Lo-fi': 84 BPM, Fmaj7 - Em7 - Dm7 - Cmaj7. Mellow piano chords,
    round bass, soft drums and a little vinyl crackle. The calmest beat."""
    beat = 60 / 84
    track = np.zeros(int(32 * beat * RATE))
    chords = [["F2", "A3", "C4", "E4"], ["E2", "G3", "B3", "D4"],
              ["D2", "F3", "A3", "C4"], ["C2", "E3", "G3", "B3"]] * 2
    for bar, chord in enumerate(chords):
        bar_start = bar * 4 * beat
        for hit, length in [(0, 1.5), (1.5, 2.5)]:  # chord on 1 and on the "and" of 2
            for n in chord[1:]:
                loop_place(track, electric_piano(note(n), length * beat + 0.4), bar_start + hit * beat, 0.16)
        root = note(chord[0])
        for hit, length in [(0, 1.5), (2.5, 1.5)]:
            t = t_axis(length * beat)
            loop_place(track, env(np.sin(2 * np.pi * root * t), 0.01, 0.1), bar_start + hit * beat, 0.45)
        loop_place(track, kick(), bar_start, 0.35)
        loop_place(track, kick(), bar_start + 2.5 * beat, 0.25)
        for b in (1, 3):  # soft snare
            loop_place(track, lowpass(noise(0.15), 0.5) * np.exp(-t_axis(0.15) * 22), bar_start + b * beat, 0.18)
        for e in range(8):
            loop_place(track, hat(0.03), bar_start + e * beat / 2, 0.025 if e % 2 else 0.04)
    crackle = noise(len(track) / RATE) * (rng.uniform(0, 1, len(track)) > 0.9985)
    track += crackle * 0.08
    melody = [(4, "E5", 2), (6, "D5", 2), (12, "C5", 1), (13, "D5", 1), (14, "E5", 2),
              (20, "G5", 2), (22, "E5", 2), (28, "D5", 1), (29, "C5", 3)]
    for start, n, length in melody:
        loop_place(track, bell(note(n), length * beat + 0.5), start * beat, 0.10)
    return loop_lowpass(track, 0.55)


def marimba(f, sec):
    t = t_axis(sec)
    return (np.sin(2 * np.pi * f * t) + 0.2 * np.sin(2 * np.pi * 3.9 * f * t) * np.exp(-t * 30)) * np.exp(-t * 9)


def music_marimba():
    """'Marimba': 100 BPM, C - G - Am - F. Wooden marimba patterns and a
    light shaker. Playful like a puzzle game, without drums."""
    beat = 60 / 100
    track = np.zeros(int(32 * beat * RATE))
    chords = [["C3", "C4", "E4", "G4"], ["G2", "B3", "D4", "G4"],
              ["A2", "A3", "C4", "E4"], ["F2", "A3", "C4", "F4"]] * 2
    pattern = [0, 1, 2, 1, 3, 2, 1, 2]
    for bar, chord in enumerate(chords):
        bar_start = bar * 4 * beat
        tones = [note(n) for n in chord[1:]] + [note(chord[1]) * 2]
        for e in range(8):
            loop_place(track, marimba(tones[pattern[e]], 0.6), bar_start + e * beat / 2, 0.22)
        for b in (0, 2):
            loop_place(track, marimba(note(chord[0]), 1.0), bar_start + b * beat, 0.4)
        for e in range(8):  # shaker
            sh = np.diff(noise(0.06), prepend=0) * np.exp(-t_axis(0.06) * 50)
            loop_place(track, sh, bar_start + e * beat / 2 + beat / 4, 0.04)
    melody = [(0, "G5", 1), (1, "E5", 1), (2, "C6", 2), (4, "D6", 1), (5, "B5", 1), (6, "G5", 2),
              (8, "A5", 1), (9, "C6", 1), (10, "E6", 2), (12, "C6", 1), (13, "A5", 1), (14, "F5", 2),
              (16, "G5", 0.5), (16.5, "A5", 0.5), (17, "G5", 1), (18, "E5", 2),
              (20, "D5", 1), (21, "G5", 1), (22, "B5", 2), (24, "C6", 1), (25, "A5", 1), (26, "E5", 2),
              (28, "F5", 1), (29, "A5", 1), (30, "C6", 2)]
    for start, n, _ in melody:
        loop_place(track, marimba(note(n), 0.8), start * beat, 0.25)
    return loop_lowpass(track, 0.3)


def pad(freqs, sec):
    """Warm pad: three slightly detuned sines per note, slow fade in and out."""
    t = t_axis(sec)
    out = np.zeros_like(t)
    for f in freqs:
        for d in (0.997, 1.0, 1.003):
            out += np.sin(2 * np.pi * f * d * t)
    return env(out / len(freqs), 1.2, 1.5)


def music_ambient():
    """'Ambient': 70 BPM, Am - F - C - G, two bars each. Slow warm pads and a
    few soft bells. No beat at all, the most relaxing one."""
    beat = 60 / 70
    track = np.zeros(int(32 * beat * RATE))
    chords = [["A2", "E3", "A3", "C4", "E4"], ["F2", "C3", "F3", "A3", "C4"],
              ["C3", "G3", "C4", "E4", "G4"], ["G2", "D3", "G3", "B3", "D4"]]
    for i, chord in enumerate(chords):
        loop_place(track, pad([note(n) for n in chord], 8 * beat + 1.5), i * 8 * beat, 0.35)
    bells = [(1, "E5"), (5, "A5"), (10, "C6"), (14, "A5"), (17, "G5"), (21, "E5"), (26, "D5"), (30, "B4")]
    for start, n in bells:
        loop_place(track, bell(note(n), 2.5), start * beat, 0.18)
    return loop_lowpass(track, 0.5)


TRACKS = {
    "arcade": music_arcade,
    "lofi": music_lofi,
    "marimba": music_marimba,
    "ambient": music_ambient,
}
CHOSEN = "arcade"  # the track that goes into the app as music.wav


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
    """Wrong pair: two soft, low wooden knocks going down."""
    out = np.zeros(int(0.4 * RATE))
    place(out, marimba(note("E4"), 0.25), 0.0, 0.5)
    place(out, marimba(note("B3"), 0.3), 0.12, 0.5)
    save("sfx_wrong", lowpass(out, 0.4), 0.45)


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


def sfx_rival_match():
    """A rival found a pair: one low, short, muted bell. Clearly darker than
    our own bright two-note match chime."""
    t = t_axis(0.45)
    dong = (np.sin(2 * np.pi * note("G4") * t) + 0.3 * np.sin(2 * np.pi * note("G4") * 2.4 * t) * np.exp(-t * 12)) * np.exp(-t * 7)
    save("sfx_rival_match", lowpass(dong, 0.6), 0.55)


def sfx_stolen():
    """A pair was stolen from us: the coin sound going down."""
    out = np.zeros(int(0.6 * RATE))
    for i, n in enumerate(["E6", "B5", "G5"]):
        place(out, env(soft_square(note(n), 0.16, 4), 0.002, 0.05, decay=10), i * 0.09, 0.5 - 0.1 * i)
    save("sfx_stolen", lowpass(out, 0.3), 0.6)


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    previews = os.path.join(os.path.dirname(__file__), "music_previews")
    os.makedirs(previews, exist_ok=True)
    for name, make in TRACKS.items():
        track = level(make())
        peak = np.max(np.abs(track))
        save(name, track, peak, folder=previews)
        if name == CHOSEN:
            save("music", track, peak)
    sfx_flip()
    sfx_match()
    sfx_wrong()
    sfx_taken()
    sfx_start()
    sfx_end()
    sfx_peek()
    sfx_freeze()
    sfx_steal()
    sfx_rival_match()
    sfx_stolen()
