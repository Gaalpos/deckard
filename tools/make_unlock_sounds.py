#!/usr/bin/env python3
"""
The sounds for an earned achievement, synthesized from scratch (no samples):
app/src/main/res/raw/unlock_<name>.wav, one second or so each.

    python3 tools/make_unlock_sounds.py
"""
import math
import os
import struct
import wave

SR = 32000
OUT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res", "raw")


def tone(track, at, freq, sec, level, partials, decay, attack=0.004, square=False):
    """Adds a note to [track]: [partials] are (times the pitch, level, how much faster it fades)."""
    start = int(at * SR)
    for i in range(int(sec * SR)):
        t = i / SR
        v = 0.0
        for mult, amp, fade in partials:
            s = math.sin(2 * math.pi * freq * mult * t)
            if square:
                s = 0.6 if s > 0 else -0.6
            v += amp * s * math.exp(-t * decay * fade)
        env = min(1.0, t / attack) * min(1.0, (sec - t) / 0.03)
        if start + i < len(track):
            track[start + i] += level * v * env


def save(name, track):
    peak = max(abs(v) for v in track)
    data = b"".join(struct.pack("<h", int(v / peak * 0.8 * 32767)) for v in track)
    with wave.open(os.path.join(OUT, f"unlock_{name}.wav"), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(data)


C5, E5, G5, B5, C6, E6, G6, C7 = 523.25, 659.26, 783.99, 987.77, 1046.5, 1318.5, 1568.0, 2093.0
BELL = [(1, 1.0, 1), (2.76, 0.35, 2.2), (5.4, 0.12, 4)]
SOFT = [(1, 1.0, 1), (2, 0.25, 1.6), (3, 0.08, 2.5)]
BRASS = [(1, 1.0, 1), (2, 0.6, 1.1), (3, 0.4, 1.3), (4, 0.22, 1.6), (5, 0.12, 2)]

t = [0.0] * int(1.2 * SR)
for at, f in ((0, G5), (0.09, C6), (0.18, E6)):
    tone(t, at, f, 1.0, 0.6, SOFT, 5)
save("chime", t)

t = [0.0] * int(1.4 * SR)
for at, f in ((0, C6), (0.07, E6), (0.14, G6), (0.24, C7)):
    tone(t, at, f, 1.1, 0.5, BELL, 4.5)
save("bells", t)

t = [0.0] * int(0.7 * SR)
for at, f, s in ((0, B5, 0.08), (0.08, E6, 0.55)):
    tone(t, at, f, s, 0.5, [(1, 1.0, 1)], 5 if s > 0.1 else 1, square=True)
save("arcade", t)

t = [0.0] * int(1.3 * SR)
for at, f, s in ((0, C5, 0.12), (0.12, C5, 0.1), (0.22, C5, 0.1), (0.33, E5, 0.9), (0.33, G5, 0.9), (0.33, C6, 0.9)):
    tone(t, at, f, s, 0.5, BRASS, 2.2, attack=0.015)
save("fanfare", t)
