#!/usr/bin/env python3
"""
Deckard's interface sounds, synthesized from scratch (no samples): nine packs,
each with the same five events. Writes app/src/main/res/raw/ui_<pack>_<event>.ogg.

    python3 tools/make_sounds.py            # all packs; needs ffmpeg with libvorbis
    python3 tools/make_sounds.py fairy      # just the packs named

Packs: classic, futuristic, robotic, arcade, noir (a Blade Runner-inspired
synth sound: detuned brass swells, long echoes, rain), fairy (tiny bells and
sparkle dust), princess (music box, harp, a gentle fanfare), flowers (kalimba,
breathy flute, a breeze), frog (ribbits, little peepers, water drops, a splash).
Events: move (D-pad), select (A), back (B), menu (menu button), launch (a game starts).
"""
import math
import os
import random
import struct
import subprocess
import tempfile
import wave

SR = 44100
OUT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res", "raw")
TAU = 2 * math.pi


# ---- building blocks ----

def silence(sec):
    return [0.0] * int(sec * SR)


def mix(*tracks):
    n = max(len(t) for t in tracks)
    out = [0.0] * n
    for t in tracks:
        for i, v in enumerate(t):
            out[i] += v
    return out


def at(sec, track):
    """[track] starting [sec] in."""
    return silence(sec) + track


def gain(track, g):
    return [v * g for v in track]


def env(n, a=0.005, d=0.1, s=0.0, r=0.05, hold=0.0):
    """ADSR over n samples: attack, decay to sustain level, hold, release."""
    a, d, r, hold = int(a * SR), int(d * SR), int(r * SR), int(hold * SR)
    e = []
    for i in range(n):
        if i < a:
            v = i / max(a, 1)
        elif i < a + d:
            v = 1 - (1 - s) * (i - a) / max(d, 1)
        elif i < a + d + hold:
            v = s
        else:
            k = i - a - d - hold
            v = s * max(0.0, 1 - k / max(r, 1)) if s > 0 else 0.0
        e.append(v)
    return e


def expdecay(n, tau):
    return [math.exp(-i / (tau * SR)) for i in range(n)]


def osc(sec, freq, shape="sine", duty=0.5, phase=0.0):
    """[freq] is a number or a function of time (seconds)."""
    n = int(sec * SR)
    out = []
    ph = phase
    for i in range(n):
        f = freq(i / SR) if callable(freq) else freq
        ph = (ph + f / SR) % 1.0
        if shape == "sine":
            v = math.sin(TAU * ph)
        elif shape == "square":
            v = 1.0 if ph < duty else -1.0
        elif shape == "saw":
            v = 2 * ph - 1
        elif shape == "tri":
            v = 4 * abs(ph - 0.5) - 1
        else:
            raise ValueError(shape)
        out.append(v)
    return out


def fm(sec, carrier, ratio, index, idecay=0.05):
    """A bell or glass tone: a sine whose phase is pushed by another, fading index."""
    n = int(sec * SR)
    out = []
    for i in range(n):
        t = i / SR
        k = index * math.exp(-t / idecay)
        out.append(math.sin(TAU * carrier * t + k * math.sin(TAU * carrier * ratio * t)))
    return out


def noise(sec, seed=1):
    r = random.Random(seed)
    return [r.uniform(-1, 1) for _ in range(int(sec * SR))]


def lowpass(track, cutoff):
    """One-pole lowpass; [cutoff] in Hz, or a function of time."""
    y = 0.0
    out = []
    for i, x in enumerate(track):
        c = cutoff(i / SR) if callable(cutoff) else cutoff
        a = 1 - math.exp(-TAU * c / SR)
        y += a * (x - y)
        out.append(y)
    return out


def highpass(track, cutoff):
    lp = lowpass(track, cutoff)
    return [x - l for x, l in zip(track, lp)]


def shape(track, e):
    return [v * e[i] if i < len(e) else 0.0 for i, v in enumerate(track)]


def echo(track, delay, feedback, taps=6, tone=3000):
    """Repeats [delay] seconds apart, each [feedback] quieter and a little darker."""
    d = int(delay * SR)
    out = track + [0.0] * (d * taps)
    tap = track
    for k in range(1, taps + 1):
        tap = lowpass(tap, tone)
        g = feedback ** k
        base = d * k
        for i, v in enumerate(tap):
            out[base + i] += v * g
    return out


def crush(track, bits=4, hold=4):
    """Fewer levels and a lower sample rate: the robot's voice."""
    levels = 2 ** (bits - 1)
    out = []
    last = 0.0
    for i, v in enumerate(track):
        if i % hold == 0:
            last = round(v * levels) / levels
        out.append(last)
    return out


def note(n):
    """MIDI note → Hz."""
    return 440.0 * 2 ** ((n - 69) / 12)


def fade_out(track, sec=0.01):
    n = int(sec * SR)
    for i in range(min(n, len(track))):
        track[len(track) - 1 - i] *= i / n
    return track


def normalize(track, peak):
    m = max(abs(v) for v in track) or 1.0
    return [v * peak / m for v in track]


def trim(track, floor=0.0005):
    i = len(track)
    while i > 1 and abs(track[i - 1]) < floor:
        i -= 1
    return track[:i]


# ---- the packs ----

def classic():
    def tick(f, sec=0.05):
        t = mix(gain(osc(sec, f), 1.0), gain(osc(sec, f * 2), 0.25))
        return shape(t, expdecay(len(t), 0.012))

    def two(f1, f2):
        a = shape(osc(0.09, f1), env(int(0.09 * SR), 0.003, 0.08))
        b = shape(osc(0.14, f2), env(int(0.14 * SR), 0.003, 0.13))
        return mix(a, at(0.055, b))

    chord = [note(72), note(76), note(79)]
    menu = mix(*[shape(osc(0.35, f), env(int(0.35 * SR), 0.03, 0.3)) for f in chord])
    arp = [note(n) for n in (72, 76, 79, 84)]
    launch = mix(*[at(i * 0.07, shape(mix(osc(0.4, f), gain(osc(0.4, f * 2), 0.2)), env(int(0.4 * SR), 0.004, 0.38))) for i, f in enumerate(arp)])
    return {
        "move": (tick(1500), 0.32),
        "select": (two(note(76), note(83)), 0.5),
        "back": (two(note(83), note(76)), 0.45),
        "menu": (menu, 0.45),
        "launch": (launch, 0.55),
    }


def futuristic():
    def blip(f, sec=0.06):
        return shape(fm(sec, f, 1.41, 2.5, 0.015), expdecay(int(sec * SR), 0.018))

    def sweep(f0, f1, sec):
        t = osc(sec, lambda x: f0 * (f1 / f0) ** (x / sec))
        shimmer = fm(sec, f1, 2.76, 1.5, 0.04)
        return shape(mix(t, gain(shimmer, 0.3)), env(int(sec * SR), 0.004, sec - 0.004))

    whoosh = shape(lowpass(highpass(noise(0.45, 7), 600), lambda t: 800 + 5000 * (t / 0.45)), env(int(0.45 * SR), 0.3, 0.15))
    menu = mix(gain(whoosh, 0.6), at(0.28, gain(blip(1760, 0.25), 0.8)))
    riser = shape(osc(0.8, lambda t: 300 * 8 ** (t / 0.8), "tri"), env(int(0.8 * SR), 0.6, 0.2))
    bells = mix(*[at(0.55 + i * 0.09, gain(shape(fm(0.6, f, 3.5, 3.0, 0.08), expdecay(int(0.6 * SR), 0.15)), 0.5))
                  for i, f in enumerate((note(88), note(93), note(95)))])
    launch = echo(mix(gain(riser, 0.5), bells), 0.11, 0.35, 4, 5000)
    return {
        "move": (blip(2600), 0.3),
        "select": (echo(sweep(700, 2400, 0.09), 0.07, 0.3, 2, 6000), 0.5),
        "back": (echo(sweep(2400, 700, 0.09), 0.07, 0.3, 2, 6000), 0.45),
        "menu": (menu, 0.5),
        "launch": (launch, 0.6),
    }


def robotic():
    def beep(f, sec, duty=0.5):
        return shape(osc(sec, f, "square", duty), env(int(sec * SR), 0.001, 0.0, 1.0, 0.004, sec - 0.006))

    def chirp(sec=0.035):
        t = osc(sec, lambda x: 380 + 900 * x / sec + 60 * math.sin(TAU * 70 * x), "square", 0.3)
        return crush(shape(t, expdecay(len(t), 0.015)), 4, 6)

    r = random.Random(3)
    data = []
    for _ in range(9):
        data += beep(r.choice((620, 830, 990, 1240, 1480)), 0.028, 0.25) + silence(0.006)
    servo = osc(0.55, lambda t: 180 + 1100 * (t / 0.55) ** 1.6, "saw")
    servo = shape(lowpass(servo, 2500), env(len(servo), 0.05, 0.45, 0.0))
    launch = mix(crush(servo, 5, 3), at(0.5, beep(990, 0.06)), at(0.58, beep(1320, 0.06)), at(0.66, beep(1980, 0.14)))
    return {
        "move": (chirp(), 0.18),
        "select": (crush(beep(660, 0.05) + silence(0.02) + beep(990, 0.07), 5, 4), 0.2),
        "back": (crush(beep(990, 0.05) + silence(0.02) + beep(560, 0.07), 5, 4), 0.19),
        "menu": (crush(data, 5, 3), 0.18),
        "launch": (launch, 0.24),
    }


def arcade():
    def pulse(n, sec, duty=0.25, dec=0.06):
        t = osc(sec, note(n), "square", duty)
        return shape(t, mix(env(len(t), 0.001, sec, 0.0), [0] * len(t)))

    def tick():
        t = osc(0.03, note(96), "square", 0.125)
        return shape(t, expdecay(len(t), 0.008))

    coin = pulse(83, 0.06, 0.25) + pulse(88, 0.22, 0.25)
    back = pulse(79, 0.05, 0.5) + pulse(72, 0.12, 0.5)
    menu = pulse(76, 0.07, 0.125) + pulse(79, 0.07, 0.125) + pulse(84, 0.07, 0.125) + pulse(79, 0.14, 0.125)
    up = []
    for n in (60, 64, 67, 72, 76, 79, 84):
        up += pulse(n, 0.05, 0.25)
    up += pulse(88, 0.3, 0.25)
    hit = shape(lowpass(noise(0.12, 5), 3000), expdecay(int(0.12 * SR), 0.03))
    return {
        "move": (tick(), 0.2),
        "select": (coin, 0.26),
        "back": (back, 0.24),
        "menu": (menu, 0.24),
        "launch": (mix(up, gain(hit, 0.5)), 0.3),
    }


def noir():
    """
    Neon noir, Blade Runner-inspired: two slightly detuned sawtooths per note
    (the big polyphonic synths of the era), a filter that opens with the swell,
    long dark echoes, and rain under the launch.
    """
    def brass(n, sec, attack, cutoff_peak, detune=0.006):
        f = note(n)
        t = mix(osc(sec, f * (1 - detune), "saw"), osc(sec, f * (1 + detune), "saw", phase=0.37), gain(osc(sec, f / 2, "sine"), 0.5))
        # Swell in, settle, and fade out by the end of the note (no click).
        e = env(len(t), attack, sec * 0.3, 0.55, max(0.05, sec - attack - sec * 0.3), 0.0)
        t = lowpass(t, lambda x: 250 + cutoff_peak * min(1.0, x / max(attack, 1e-3)) * math.exp(-max(0, x - attack) * 1.5))
        return shape(t, e)

    def chime(n, sec=0.9):
        return shape(fm(sec, note(n), 3.01, 2.2, 0.25), expdecay(int(sec * SR), 0.3))

    move = echo(gain(brass(57, 0.09, 0.006, 1400), 1.0), 0.16, 0.28, 2, 1500)
    select = echo(mix(brass(64, 0.32, 0.04, 2200), brass(71, 0.32, 0.04, 2200)), 0.22, 0.32, 3, 1800)
    back = echo(mix(brass(62, 0.28, 0.03, 1600), at(0.08, brass(57, 0.3, 0.03, 1400))), 0.22, 0.3, 3, 1600)
    pad = mix(brass(45, 1.0, 0.35, 1600), brass(52, 1.0, 0.35, 1600), brass(57, 1.0, 0.35, 1600))
    menu = echo(mix(gain(pad, 0.8), at(0.3, gain(chime(81), 0.35))), 0.3, 0.3, 3, 2000)
    # A minor chord with a ninth, swelling slowly, the root an octave below.
    swell = mix(*[brass(n, 2.4, 0.9, 2400, 0.008) for n in (33, 45, 52, 57, 59, 64)])
    melody = mix(at(1.0, gain(chime(76, 1.2), 0.4)), at(1.45, gain(chime(79, 1.2), 0.35)), at(1.9, gain(chime(83, 1.4), 0.35)))
    rain = shape(lowpass(highpass(noise(3.0, 11), 900), 5000), env(int(3.0 * SR), 0.8, 0.5, 0.6, 1.4, 0.3))
    launch = echo(mix(gain(swell, 0.55), melody), 0.36, 0.38, 5, 1800)
    launch = mix(launch, gain(rain, 0.06))
    return {
        "move": (move, 0.3),
        "select": (select, 0.55),
        "back": (back, 0.5),
        "menu": (menu, 0.5),
        "launch": (launch, 0.55),
    }


def pluck(freq, sec, damping=0.996, bright=0.5, seed=1):
    """A plucked string (Karplus-Strong): harp, kalimba-like when short."""
    r = random.Random(seed)
    period = max(2, int(SR / freq))
    buf = [r.uniform(-1, 1) for _ in range(period)]
    # A softer pluck: smooth the burst a little.
    for _ in range(int((1 - bright) * 3)):
        buf = [(buf[i] + buf[i - 1]) / 2 for i in range(period)]
    out = []
    for i in range(int(sec * SR)):
        v = buf[i % period]
        nxt = buf[(i + 1) % period]
        buf[i % period] = damping * (v + nxt) / 2
        out.append(v)
    return out


def bell(freq, sec, tau=None, ratio=3.5, index=2.0):
    """A small glassy bell: FM with an inharmonic ratio, fading."""
    return shape(fm(sec, freq, ratio, index, sec * 0.3), expdecay(int(sec * SR), tau or sec * 0.35))


def fairy():
    """Fairy dust: tiny high bells, sparkles scattered on a pentatonic scale, glittering echoes."""
    penta = [0, 2, 4, 7, 9]

    def sparkle(n, sec=0.18, g=1.0):
        return gain(bell(note(n), sec, sec * 0.25, 4.2, 1.6), g)

    def dust(start, count, lo, hi, spread, seed):
        r = random.Random(seed)
        notes = [12 * o + p for o in range(lo // 12, hi // 12 + 1) for p in penta]
        notes = [n for n in notes if lo <= n <= hi]
        return mix(*[at(start + r.uniform(0, spread), sparkle(r.choice(notes), 0.14, r.uniform(0.15, 0.4))) for _ in range(count)])

    def run(notes, step, sec=0.22):
        return mix(*[at(i * step, sparkle(n, sec, 0.9 - 0.08 * i)) for i, n in enumerate(notes)])

    move = sparkle(100, 0.09)
    select = echo(mix(run([91, 95, 98, 103], 0.035), dust(0.05, 5, 96, 108, 0.12, 2)), 0.09, 0.35, 3, 9000)
    back = echo(run([103, 98, 95, 91], 0.035), 0.09, 0.3, 3, 8000)
    shimmer = shape(highpass(noise(0.6, 4), 6000), env(int(0.6 * SR), 0.15, 0.45))
    menu = echo(mix(gain(shimmer, 0.12), dust(0.0, 14, 88, 108, 0.45, 5), at(0.1, sparkle(96, 0.5, 0.6))), 0.12, 0.35, 4, 9000)
    climb = [79 + 12 * (i // 5) + penta[i % 5] for i in range(13)]
    launch = mix(run(climb, 0.05, 0.35), dust(0.4, 30, 91, 110, 1.0, 9),
                 at(0.7, mix(sparkle(103, 1.2, 0.6), sparkle(110, 1.2, 0.4), sparkle(98, 1.2, 0.5))))
    launch = echo(mix(launch, gain(shape(highpass(noise(1.6, 6), 7000), env(int(1.6 * SR), 0.5, 1.0)), 0.08)), 0.14, 0.4, 5, 9000)
    return {
        "move": (move, 0.22),
        "select": (select, 0.45),
        "back": (back, 0.4),
        "menu": (menu, 0.45),
        "launch": (launch, 0.5),
    }


def princess():
    """A princess's music box: tinkling comb notes, a harp, and a gentle royal fanfare."""
    def box(n, sec=0.5, g=1.0):
        f = note(n)
        t = mix(osc(sec, f), gain(osc(sec, f * 3.01), 0.25), gain(osc(sec, f * 5.4), 0.08))
        return gain(shape(t, mix(expdecay(int(sec * SR), 0.12), [0] * int(sec * SR))), g)

    def harp(n, sec=0.9, g=1.0, seed=1):
        return gain(lowpass(pluck(note(n), sec, 0.997, 0.3, seed), 4500), g)

    def horn(n, sec, attack=0.06):
        f = note(n)
        t = mix(osc(sec, f * 0.997, "saw"), osc(sec, f * 1.003, "saw", phase=0.4))
        t = lowpass(t, lambda x: 600 + 1800 * min(1.0, x / attack))
        return shape(t, env(len(t), attack, sec * 0.4, 0.6, sec * 0.3, sec * 0.2))

    move = box(91, 0.25)
    select = mix(harp(76, 0.6), at(0.06, harp(79, 0.7, seed=2)), at(0.06, gain(box(91, 0.4), 0.5)))
    back = mix(harp(79, 0.6), at(0.06, harp(74, 0.7, seed=3)))
    menu = echo(mix(*[at(i * 0.09, box(n, 0.6, 0.8)) for i, n in enumerate((84, 88, 91, 96))]), 0.18, 0.25, 3, 6000)
    gliss = mix(*[at(i * 0.03, harp(n, 1.2, 0.5, seed=i + 4)) for i, n in enumerate((60, 62, 64, 67, 69, 72, 74, 76, 79, 81, 84))])
    fanfare = mix(at(0.35, horn(67, 0.18)), at(0.55, horn(67, 0.12)), at(0.7, horn(72, 0.9)),
                  at(0.7, gain(horn(76, 0.9), 0.8)), at(0.7, gain(horn(79, 0.9), 0.7)))
    chimes = mix(at(0.75, box(96, 1.0, 0.6)), at(0.9, box(100, 1.0, 0.5)), at(1.05, box(103, 1.2, 0.5)))
    launch = echo(mix(gliss, gain(fanfare, 0.35), chimes), 0.2, 0.3, 4, 5000)
    return {
        "move": (move, 0.26),
        "select": (select, 0.5),
        "back": (back, 0.45),
        "menu": (menu, 0.45),
        "launch": (launch, 0.55),
    }


def flowers():
    """A flower garden: soft wooden kalimba, a breathy flute, a breeze and a bloom."""
    def kalimba(n, sec=0.5, g=1.0):
        f = note(n)
        t = mix(osc(sec, f), gain(osc(sec, f * 4.95), 0.18))
        knock = shape(lowpass(noise(0.015, n), 2500), expdecay(int(0.015 * SR), 0.003))
        return gain(mix(shape(t, expdecay(int(sec * SR), 0.16)), gain(knock, 0.3)), g)

    def flute(n0, n1, sec, g=1.0):
        f0, f1 = note(n0), note(n1)
        freq = lambda x: f0 * (f1 / f0) ** min(1.0, x / (sec * 0.4)) * (1 + 0.006 * math.sin(TAU * 5 * x))
        tone = mix(osc(sec, freq), gain(osc(sec, lambda x: 2 * freq(x)), 0.12))
        breath = lowpass(highpass(noise(sec, n0), 1500), 5000)
        t = mix(tone, gain(breath, 0.12))
        return gain(shape(t, env(len(t), sec * 0.25, sec * 0.3, 0.5, sec * 0.4, sec * 0.05)), g)

    def breeze(sec, seed=3):
        n = noise(sec, seed)
        return shape(lowpass(highpass(n, 300), lambda x: 600 + 900 * math.sin(math.pi * x / sec)), env(int(sec * SR), sec * 0.45, sec * 0.5))

    move = kalimba(79, 0.22)
    select = mix(kalimba(76, 0.4), at(0.05, kalimba(83, 0.5, 0.8)), at(0.02, gain(flute(83, 88, 0.3), 0.35)))
    back = mix(kalimba(83, 0.4), at(0.06, kalimba(76, 0.5, 0.8)))
    menu = mix(gain(breeze(0.8), 0.5), *[at(0.15 + i * 0.08, kalimba(n, 0.6, 0.7)) for i, n in enumerate((72, 76, 79, 84))])
    bloom = mix(*[at(i * 0.07, kalimba(n, 0.9, 0.8 - 0.04 * i)) for i, n in enumerate((67, 72, 74, 76, 79, 84, 86, 88))])
    melody = mix(at(0.45, flute(79, 84, 0.5, 0.55)), at(0.9, flute(84, 88, 0.9, 0.5)))
    launch = echo(mix(gain(breeze(2.0, 8), 0.45), bloom, melody), 0.17, 0.25, 3, 4500)
    return {
        "move": (move, 0.24),
        "select": (select, 0.45),
        "back": (back, 0.4),
        "menu": (menu, 0.42),
        "launch": (launch, 0.5),
    }


def frog():
    """A pond at dusk: drops of water, ribbits, tiny peepers and a frog that jumps in."""
    def croak(sec, rate, throat, g=1.0):
        """A frog's voice: a train of throat pulses, each ringing in its air sac. [rate] and [throat] are in Hz, (start, end)."""
        n = int(sec * SR)
        out = [0.0] * (n + int(0.05 * SR))
        t = 0.0
        while t < sec:
            x = t / sec
            f = throat[0] * (throat[1] / throat[0]) ** x
            swell = math.sin(math.pi * min(1.0, 0.12 + x * 0.88)) ** 0.6
            start = int(t * SR)
            for i in range(min(int(0.045 * SR), len(out) - start)):
                s = i / SR
                ring = (math.sin(TAU * f * s) * math.exp(-s / 0.009)
                        + 0.55 * math.sin(TAU * f * 2.3 * s) * math.exp(-s / 0.006)
                        + 0.25 * math.sin(TAU * f * 3.9 * s) * math.exp(-s / 0.003))
                out[start + i] += ring * swell
            t += 1 / (rate[0] + (rate[1] - rate[0]) * x)
        return gain(normalize(out, 1.0), g)

    def ribbit(size=1.0, g=1.0):
        """Two syllables: a short low "rib", then a longer "bit" that rises. A bigger [size] is a deeper frog."""
        rib = croak(0.085, (95 / size, 110 / size), (520 / size, 640 / size), 0.8)
        bit = croak(0.13, (105 / size, 150 / size), (640 / size, 1050 / size))
        return gain(mix(rib, at(0.115, bit)), g)

    def drop(f0, f1, sec=0.11, g=1.0):
        """A drop of water: a bubble's note, rising as it closes."""
        t = osc(sec, lambda x: f0 * (f1 / f0) ** min(1.0, (x / sec) ** 1.4))
        return gain(shape(t, env(len(t), 0.002, sec * 0.95)), g)

    def peeper(n, g=1.0, sec=0.09):
        """A spring peeper: one tiny whistled note, sliding up."""
        f = note(n)
        t = osc(sec, lambda x: f * (1 + 0.09 * x / sec))
        return gain(shape(t, env(len(t), 0.012, sec * 0.8)), g)

    def splash(sec, seed=5):
        n = lowpass(highpass(noise(sec, seed), 500), lambda x: 5500 * math.exp(-x / (sec * 0.4)) + 500)
        return shape(n, env(len(n), 0.006, sec * 0.95))

    move = drop(620, 1250, 0.07)
    select = mix(ribbit(0.85), at(0.1, drop(700, 1500, 0.09, 0.2)))
    back = croak(0.17, (85, 48), (620, 380))
    menu = mix(drop(480, 1100, 0.12, 0.7), *[at(0.1 + i * 0.1, peeper(n, 0.5)) for i, n in enumerate((91, 94, 98))],
               at(0.14, ribbit(1.25, 0.75)))
    chorus = mix(*[at(t, peeper(n, g)) for t, n, g in
                   ((0.0, 98, 0.16), (0.22, 95, 0.12), (0.5, 98, 0.16), (0.78, 96, 0.13), (1.35, 98, 0.13), (1.6, 95, 0.1))])
    calls = mix(at(0.05, ribbit(1.5, 0.85)), at(0.42, ribbit(1.0, 0.8)), at(0.74, ribbit(0.8, 0.75)))
    jump = mix(at(1.02, drop(260, 900, 0.2, 0.9)), at(1.07, gain(splash(0.6), 0.7)),
               *[at(1.3 + i * 0.11, drop(f, f * 2.1, 0.09, 0.35 - 0.07 * i)) for i, f in enumerate((760, 980, 690, 1120))])
    launch = echo(mix(chorus, calls, jump), 0.19, 0.2, 3, 3500)
    return {
        "move": (move, 0.28),
        "select": (select, 0.45),
        "back": (back, 0.42),
        "menu": (menu, 0.45),
        "launch": (launch, 0.55),
    }


PACKS = {"classic": classic, "futuristic": futuristic, "robotic": robotic, "arcade": arcade, "noir": noir,
         "fairy": fairy, "princess": princess, "flowers": flowers, "frog": frog}


def write(name, track, peak):
    track = fade_out(trim(normalize(track, peak)), 0.01)
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as f:
        tmp = f.name
    with wave.open(tmp, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(b"".join(struct.pack("<h", int(max(-1, min(1, v)) * 32767)) for v in track))
    dest = os.path.join(OUT, f"ui_{name}.ogg")
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", tmp, "-c:a", "libvorbis", "-q:a", "5", dest], check=True)
    os.unlink(tmp)
    print(f"{dest}: {len(track) / SR:.2f} s")


if __name__ == "__main__":
    import sys
    os.makedirs(OUT, exist_ok=True)
    wanted = sys.argv[1:] or list(PACKS)   # e.g. make_sounds.py fairy princess
    for pack, make in PACKS.items():
        if pack not in wanted:
            continue
        for event, (track, peak) in make().items():
            write(f"{pack}_{event}", track, peak)
