#!/usr/bin/env python3
"""CandyOS's own ringtones, in the spirit of CyanogenMod 11's (short, bright,
synthesised loops like Highscore, Rockin and Boxbeat), with candy names.

Everything is synthesised here from scratch (no samples), so the sounds are
CandyOS's own and can ship under CC0.

    python3 scripts/candyos-gen-ringtones.py <out dir> [names...]

Writes <out dir>/{ringtones,notifications,alarms}/<Name>.ogg (44.1 kHz Vorbis;
ringtones and alarms tagged ANDROID_LOOP=true so the phone loops them
seamlessly): 13 ringtones, 8 notifications and 4 alarms (see TONES).
"""
import os
import subprocess
import sys
import tempfile
import wave

import numpy as np

SR = 44100
rng = np.random.default_rng(7)


def hz(note):
    """MIDI note number to frequency."""
    return 440.0 * 2 ** ((note - 69) / 12)


def t_of(seconds):
    return np.arange(int(seconds * SR)) / SR


def adsr(n, a=0.005, d=0.08, s=0.6, r=0.08):
    a, d, r = int(a * SR), int(d * SR), int(r * SR)
    env = np.full(n, s)
    env[:a] = np.linspace(0, 1, a, endpoint=False) if a else 1
    if d:
        env[a:a + d] = np.linspace(1, s, min(d, max(0, n - a)), endpoint=False)[:max(0, min(d, n - a))]
    if r and n > r:
        env[-r:] *= np.linspace(1, 0, r)
    return env


def square(f, t, duty=0.5):
    # band-limited-ish: sum of odd harmonics for 50%, else naive with smoothing
    ph = (f * t) % 1.0
    if duty == 0.5:
        out = np.zeros_like(t)
        k = 1
        while k * f < SR / 2.5 and k < 40:
            out += np.sin(2 * np.pi * k * f * t) / k
            k += 2
        return out * 4 / np.pi
    return np.where(ph < duty, 1.0, -1.0)


def saw(f, t):
    out = np.zeros_like(t)
    k = 1
    while k * f < SR / 2.5 and k < 60:
        out += ((-1) ** (k + 1)) * np.sin(2 * np.pi * k * f * t) / k
        k += 1
    return out * 2 / np.pi


def tri(f, t):
    return 2 * np.abs(2 * ((f * t) % 1.0) - 1) - 1


def fm_bell(f, t, ratio=3.5, index=3.0, decay=1.6):
    idx = index * np.exp(-t * decay * 2)
    return np.sin(2 * np.pi * f * t + idx * np.sin(2 * np.pi * f * ratio * t)) * np.exp(-t * decay)


def lowpass(x, cutoff):
    # one-pole, cutoff may be an array
    a = np.exp(-2 * np.pi * np.broadcast_to(cutoff, x.shape) / SR)
    y = np.empty_like(x)
    prev = 0.0
    for i in range(len(x)):
        prev = (1 - a[i]) * x[i] + a[i] * prev
        y[i] = prev
    return y


def kick(n=0.25):
    t = t_of(n)
    f = 45 + 110 * np.exp(-t * 35)
    ph = 2 * np.pi * np.cumsum(f) / SR
    return np.sin(ph) * np.exp(-t * 12) * 1.0


def snare(n=0.2):
    t = t_of(n)
    noise = rng.uniform(-1, 1, len(t))
    body = np.sin(2 * np.pi * 190 * t) * np.exp(-t * 30)
    return (noise * np.exp(-t * 22) * 0.6 + body * 0.5)


def hat(n=0.05):
    t = t_of(n)
    noise = rng.uniform(-1, 1, len(t))
    noise = noise - np.concatenate([[0], noise[:-1]])  # crude highpass
    return noise * np.exp(-t * 90) * 0.35


def place(buf, sound, at, gain=1.0):
    """Mix sound into buf at time `at`, wrapping around so loops stay seamless."""
    i = int(at * SR) % len(buf)
    n = len(sound)
    end = i + n
    if end <= len(buf):
        buf[i:end] += sound * gain
    else:
        k = len(buf) - i
        buf[i:] += sound[:k] * gain
        buf[:n - k] += sound[k:] * gain


def echo(buf, delay, fb=0.35, mix=0.3, rounds=4):
    out = buf.copy()
    d = int(delay * SR)
    g = mix
    for r in range(1, rounds + 1):
        out += np.roll(buf, d * r) * g
        g *= fb
    return out


def finish(buf, stereo_width=0.0, delay_s=None):
    if delay_s:
        buf = echo(buf, delay_s)
    buf = np.tanh(buf * 1.2)  # gentle glue
    peak = np.max(np.abs(buf))
    buf = buf / peak * 0.89
    left, right = buf, buf
    if stereo_width:
        shift = int(0.011 * SR)
        right = (1 - stereo_width) * buf + stereo_width * np.roll(buf, shift)
        left = (1 - stereo_width) * buf + stereo_width * np.roll(buf, -shift)
    return np.stack([left, right], axis=1)


def note_at(buf, voice, note, start, length, gain=0.3, **env):
    t = t_of(length)
    s = voice(hz(note), t) * adsr(len(t), **env)
    place(buf, s, start, gain)


# --- The five ---------------------------------------------------------------

def gumdrop():
    """Bouncy square-wave chiptune arpeggio, like Highscore: C major bop, 4 s."""
    bpm, bars = 150, 2
    beat = 60 / bpm
    buf = np.zeros(int(bars * 4 * beat * SR))
    # 16th-note arps over I - vi - IV - V
    chords = [[60, 64, 67, 72], [57, 60, 64, 69], [53, 57, 60, 65], [55, 59, 62, 67]]
    step = beat / 4
    for c, chord in enumerate(chords):
        for i in range(8):
            n = chord[[0, 1, 2, 3, 2, 1, 2, 3][i]] + 12
            note_at(buf, lambda f, t: square(f, t, 0.25), n, c * 2 * beat + i * step,
                    step * 0.9, 0.16, a=0.002, d=0.05, s=0.5, r=0.02)
        note_at(buf, tri, chord[0] - 12, c * 2 * beat, beat * 1.8, 0.45, a=0.003, d=0.2, s=0.7, r=0.05)
    # little hook on top
    hook = [(79, 0), (76, 0.5), (79, 1), (84, 1.5), (83, 3.5), (81, 4), (79, 4.5), (77, 6), (79, 7)]
    for n, b in hook:
        note_at(buf, lambda f, t: square(f, t, 0.5), n, b * beat, beat * 0.45, 0.12, a=0.003, d=0.1, s=0.6, r=0.03)
    for b in range(bars * 4):
        place(buf, kick(0.18), b * beat, 0.5)
        place(buf, hat(), b * beat + beat / 2, 0.6)
    return finish(buf, stereo_width=0.25)


def lollipop():
    """Bright FM bells and a soft beat, a sweet singable tune: 8 s."""
    bpm, bars = 120, 4
    beat = 60 / bpm
    buf = np.zeros(int(bars * 4 * beat * SR))
    tune = [(76, 0, 1), (79, 1, 1), (81, 2, .5), (79, 2.5, .5), (76, 3, 1),
            (74, 4, 1), (76, 5, .5), (79, 5.5, .5), (72, 6, 2),
            (76, 8, 1), (79, 9, 1), (84, 10, 1), (83, 11, .5), (81, 11.5, .5),
            (79, 12, 1), (76, 13, 1), (74, 14, 1), (72, 15, 1)]
    for n, b, l in tune:
        t = t_of(max(l * beat * 2.5, 0.8))
        place(buf, fm_bell(hz(n), t, ratio=3.5, index=2.2, decay=2.2), b * beat, 0.32)
        place(buf, fm_bell(hz(n + 12), t, ratio=5.0, index=1.2, decay=4.0), b * beat, 0.08)
    prog = [48, 45, 41, 43]
    for c, root in enumerate(prog):
        for k in range(4):
            note_at(buf, tri, root, c * 4 * beat + k * beat, beat * 0.9, 0.22, a=0.005, d=0.15, s=0.4, r=0.05)
        for n in (root + 24, root + 28, root + 31):
            note_at(buf, lambda f, t: np.sin(2 * np.pi * f * t), n, c * 4 * beat, 4 * beat, 0.05,
                    a=0.3, d=0.3, s=0.8, r=0.4)
    for b in range(bars * 4):
        place(buf, kick(0.2), b * beat, 0.35 if b % 2 == 0 else 0.0)
        place(buf, snare(0.12), b * beat, 0.25 if b % 2 == 1 else 0.0)
        place(buf, hat(), b * beat + beat / 2, 0.4)
    return finish(buf, stereo_width=0.35, delay_s=beat * 0.75)


def taffy():
    """Stretchy gliding synth lead over a funky bass: 8 s."""
    bpm, bars = 108, 4
    beat = 60 / bpm
    total = bars * 4 * beat
    buf = np.zeros(int(total * SR))
    # lead with portamento: a continuous pitch curve
    line = [(69, 0), (72, 0.75), (74, 1.5), (76, 2.5), (74, 3.5), (72, 4), (69, 5), (67, 6),
            (69, 8), (72, 8.75), (76, 9.5), (79, 10.5), (77, 11.5), (76, 12), (74, 13), (72, 14), (69, 15)]
    t = t_of(total)
    pitch = np.zeros_like(t)
    times = [b * beat for _, b in line] + [total]
    notes = [n for n, _ in line] + [line[0][0]]
    for i in range(len(line)):
        a, b = int(times[i] * SR), int(times[i + 1] * SR)
        glide = min(int(0.07 * SR), b - a)
        start_n = notes[i - 1] if i else notes[-1]
        seg = np.full(b - a, float(notes[i]))
        seg[:glide] = np.linspace(start_n, notes[i], glide)
        pitch[a:b] = seg
    f = 440 * 2 ** ((pitch - 69) / 12)
    vib = 1 + 0.004 * np.sin(2 * np.pi * 5.5 * t) * np.clip(t % (beat * 2) / beat, 0, 1)
    ph = 2 * np.pi * np.cumsum(f * vib) / SR
    lead = (np.sin(ph) + 0.5 * np.sin(2 * ph) + 0.25 * np.sin(3 * ph)) * 0.22
    gate = np.zeros_like(t)
    for i in range(len(line)):
        a, b = int(times[i] * SR), int(times[i + 1] * SR)
        gate[a:b] = adsr(b - a, a=0.01, d=0.2, s=0.75, r=0.04)
    buf += lead * gate
    bass = [45, 45, 57, 45, 43, 43, 55, 43, 41, 41, 53, 41, 43, 45, 47, 43]
    for i, n in enumerate(bass):
        sz = beat * (0.45 if i % 4 != 2 else 0.3)
        tt = t_of(sz)
        s = lowpass(saw(hz(n), tt), 300 + 1800 * np.exp(-tt * 18)) * adsr(len(tt), a=0.003, d=0.1, s=0.5, r=0.03)
        place(buf, s, i * beat, 0.5)
    for b in range(bars * 4):
        place(buf, kick(0.2), b * beat, 0.45)
        if b % 2:
            place(buf, snare(0.15), b * beat, 0.3)
        place(buf, hat(), b * beat + beat * 0.5, 0.35)
        place(buf, hat(0.03), b * beat + beat * 0.75, 0.2)
    return finish(buf, stereo_width=0.3, delay_s=beat * 0.5)


def jawbreaker():
    """Punchy electro beat with saw stabs, like Boxbeat: 8 s."""
    bpm, bars = 128, 4
    beat = 60 / bpm
    buf = np.zeros(int(bars * 4 * beat * SR))
    stabs = [[57, 60, 64], [57, 60, 64], [53, 57, 60], [55, 59, 62]]
    rhythm = [0, 0.75, 1.5, 2.5, 3.0]
    for c, chord in enumerate(stabs):
        for r in rhythm:
            for n in chord:
                tt = t_of(beat * 0.35)
                s = lowpass(saw(hz(n + 12), tt) + saw(hz(n + 12) * 1.006, tt),
                            800 + 5000 * np.exp(-tt * 14)) * adsr(len(tt), a=0.002, d=0.12, s=0.3, r=0.03)
                place(buf, s, c * 4 * beat + r * beat, 0.09)
        for k in range(8):
            tt = t_of(beat * 0.45)
            s = lowpass(square(hz(chord[0] - 12), tt, 0.5), 500) * adsr(len(tt), a=0.002, d=0.1, s=0.6, r=0.03)
            place(buf, s, c * 4 * beat + k * beat / 2, 0.35)
    lead = [(81, 12), (84, 12.5), (86, 13), (88, 13.75), (86, 14.5), (84, 15)]
    for n, b in lead:
        note_at(buf, saw, n, b * beat, beat * 0.45, 0.1, a=0.003, d=0.1, s=0.6, r=0.05)
    for b in range(bars * 4):
        place(buf, kick(0.25), b * beat, 0.8)
        if b % 2:
            place(buf, snare(0.2), b * beat, 0.5)
        for h in (0.25, 0.5, 0.75):
            place(buf, hat(), b * beat + h * beat, 0.45 if h == 0.5 else 0.25)
    # last bar: snare roll into the loop
    for k in range(8):
        place(buf, snare(0.1), (15 + k / 8) * beat, 0.15 + k * 0.03)
    return finish(buf, stereo_width=0.2)


def sherbet():
    """Soft airy pad with a sparkly arpeggio: calm and fizzy, 8 s."""
    bpm, bars = 96, 3
    beat = 60 / bpm
    total = bars * 4 * beat
    buf = np.zeros(int(total * SR))
    chords = [[62, 66, 69, 73], [59, 62, 66, 69], [55, 59, 62, 66]]
    for c, chord in enumerate(chords):
        length = 4 * beat
        tt = t_of(length + 0.6)
        for n in chord:
            for det in (0.997, 1.003):
                s = lowpass(saw(hz(n) * det, tt), 1400) * adsr(len(tt), a=0.5, d=0.4, s=0.8, r=0.6)
                place(buf, s, c * length, 0.045)
        arp = chord + [chord[1] + 12, chord[2] + 12, chord[3] + 12, chord[2] + 12]
        for i in range(16):
            n = arp[i % len(arp)] + 12
            t2 = t_of(0.6)
            s = fm_bell(hz(n), t2, ratio=7.0, index=0.8, decay=5.0)
            place(buf, s, c * length + i * beat / 4, 0.09 * (0.7 + 0.3 * (i % 4 == 0)))
        note_at(buf, lambda f, t: np.sin(2 * np.pi * f * t), chord[0] - 24, c * length, length, 0.35,
                a=0.05, d=0.3, s=0.8, r=0.3)
    # fizz: tiny random sparkles
    for k in range(40):
        t2 = t_of(0.12)
        s = np.sin(2 * np.pi * rng.uniform(3000, 6500) * t2) * np.exp(-t2 * 40)
        place(buf, s, rng.uniform(0, total), 0.025)
    return finish(buf, stereo_width=0.45, delay_s=beat * 0.75)



# --- More voices --------------------------------------------------------------

def epiano(f, t):
    """FM electric piano (a Rhodes-like tine)."""
    idx = 1.8 * np.exp(-t * 6)
    return (np.sin(2 * np.pi * f * t + idx * np.sin(2 * np.pi * f * t))
            + 0.15 * np.sin(2 * np.pi * f * 14 * t) * np.exp(-t * 30)) * np.exp(-t * 1.6)


def marimba(f, t):
    return (np.sin(2 * np.pi * f * t) * np.exp(-t * 7)
            + 0.35 * np.sin(2 * np.pi * f * 3.98 * t) * np.exp(-t * 22)
            + 0.1 * np.sin(2 * np.pi * f * 9.2 * t) * np.exp(-t * 60))


def musicbox(f, t):
    return (np.sin(2 * np.pi * f * t) * np.exp(-t * 3.2)
            + 0.4 * np.sin(2 * np.pi * f * 3.0 * t) * np.exp(-t * 7)
            + 0.15 * np.sin(2 * np.pi * f * 5.4 * t) * np.exp(-t * 14))


def pluck(f, t, bright=4000):
    return lowpass(saw(f, t), 200 + bright * np.exp(-t * 9)) * np.exp(-t * 3)


def clap(n=0.18):
    t = t_of(n)
    noise = rng.uniform(-1, 1, len(t))
    env = np.zeros_like(t)
    for k, off in enumerate((0, 0.008, 0.017)):
        i = int(off * SR)
        env[i:] += np.exp(-(t[i:] - off) * (140 if k < 2 else 28))
    hp = noise - np.concatenate([[0], noise[:-1]])
    return hp * env * 0.5


def beat_grid(buf, beat, bars, kick_at=(0, 2), snare_at=(1, 3), hats=(0.5,), kg=0.6, sg=0.4, hg=0.35,
              snare_fn=None):
    snare_fn = snare_fn or (lambda: snare(0.15))
    for bar in range(bars):
        for b in kick_at:
            place(buf, kick(0.22), (bar * 4 + b) * beat, kg)
        for b in snare_at:
            place(buf, snare_fn(), (bar * 4 + b) * beat, sg)
        for q in range(4):
            for h in hats:
                place(buf, hat(), (bar * 4 + q + h) * beat, hg)


def blank(bpm, bars, per_bar=4):
    beat = 60 / bpm
    return np.zeros(int(bars * per_bar * beat * SR)), beat


def play(buf, voice, notes, beat, gain, **env):
    """notes: (midi, beat, length in beats)"""
    for n, b, l in notes:
        note_at(buf, voice, n, b * beat, l * beat, gain, **env)


def struck(buf, voice, notes, beat, gain, ring=1.2):
    """Percussive voices that decay on their own: (midi, beat)."""
    for n, b in notes:
        place(buf, voice(hz(n), t_of(ring)), b * beat, gain)


# --- Eight more ringtones ------------------------------------------------------

def bubblegum():
    """Sugary synth-pop: plucked chords, claps and a squarey hook, 124 bpm."""
    buf, beat = blank(124, 4)
    prog = [[60, 64, 67], [55, 59, 62], [57, 60, 64], [53, 57, 60]]
    for c, ch in enumerate(prog):
        for k in (0, 0.75, 1.5, 2, 2.75, 3.5):
            for n in ch:
                place(buf, pluck(hz(n + 12), t_of(0.4), 3000), (c * 4 + k) * beat, 0.08)
        play(buf, tri, [(ch[0] - 12, c * 4 + k, 0.45) for k in (0, 1, 2, 2.5, 3)], beat, 0.42,
             a=0.003, d=0.1, s=0.6, r=0.03)
    hook = [(76, 0, .5), (76, .5, .5), (79, 1, 1), (76, 2, .5), (74, 2.5, .5), (72, 3, 1),
            (74, 4, .5), (74, 4.5, .5), (76, 5, 1), (79, 6, 1.5),
            (81, 8, .5), (81, 8.5, .5), (79, 9, 1), (76, 10, .5), (74, 10.5, .5), (76, 11, 1),
            (74, 12, .5), (72, 12.5, .5), (74, 13, .5), (76, 13.5, .5), (72, 14, 2)]
    play(buf, lambda f, t: square(f, t, 0.5) * 0.6 + tri(f * 2, t) * 0.2, hook, beat, 0.16,
         a=0.004, d=0.08, s=0.7, r=0.04)
    beat_grid(buf, beat, 4, snare_fn=lambda: clap(), sg=0.55)
    return finish(buf, stereo_width=0.3, delay_s=beat * 0.75)


def butterscotch():
    """Warm electric piano, jazzy chords and a swung brush beat, 96 bpm."""
    buf, beat = blank(96, 4)
    chords = [[62, 65, 69, 72], [55, 59, 62, 65], [60, 64, 67, 71], [57, 61, 64, 67]]  # Dm9 G7 Cmaj7 A7
    for c, ch in enumerate(chords):
        for k in (0, 1.66):
            for n in ch:
                place(buf, epiano(hz(n), t_of(2.0)), (c * 4 + k) * beat, 0.09)
        for k, off in enumerate((0, 1, 2, 3)):
            n = [ch[0] - 24, ch[2] - 24, ch[0] - 12, ch[1] - 24][k]
            note_at(buf, lambda f, t: np.sin(2 * np.pi * f * t) + 0.3 * np.sin(4 * np.pi * f * t), n,
                    (c * 4 + off) * beat, beat * 0.9, 0.4, a=0.01, d=0.2, s=0.5, r=0.05)
    mel = [(76, 0.66), (77, 1), (76, 1.66), (74, 2), (72, 3), (74, 4.66), (76, 5), (77, 5.66), (79, 6),
           (76, 8.66), (74, 9), (72, 9.66), (71, 10), (72, 11), (73, 12.66), (76, 13), (79, 14)]
    struck(buf, epiano, mel, beat, 0.2, ring=1.5)
    for bar in range(4):
        for q in range(4):
            place(buf, hat(0.08), (bar * 4 + q) * beat, 0.25)
            place(buf, hat(0.04), (bar * 4 + q + 0.66) * beat, 0.15)
        place(buf, kick(0.2), bar * 4 * beat, 0.35)
        place(buf, kick(0.2), (bar * 4 + 2.66) * beat, 0.25)
    return finish(buf, stereo_width=0.35)


def caramel():
    """Sunny mallets in a syncopated island groove, 112 bpm."""
    buf, beat = blank(112, 4)
    prog = [[65, 69, 72], [60, 64, 67], [62, 65, 69], [60, 64, 67]]
    rhythm = [0, 0.75, 1.5, 2, 2.75, 3.5]
    for c, ch in enumerate(prog):
        for i, r in enumerate(rhythm):
            struck(buf, marimba, [(ch[i % 3] + 12, c * 4 + r)], beat, 0.22, ring=0.6)
        struck(buf, marimba, [(ch[0] - 12, c * 4), (ch[0] - 12, c * 4 + 1.5), (ch[2] - 12, c * 4 + 2.5)],
               beat, 0.45, ring=0.8)
    mel = [(81, 0), (79, 0.5), (77, 1), (79, 2), (81, 2.5), (84, 3), (81, 4.5), (79, 5), (76, 6),
           (77, 8), (79, 8.5), (81, 9), (84, 10), (86, 10.5), (84, 11), (81, 12.5), (79, 13), (77, 14)]
    struck(buf, lambda f, t: marimba(f, t) + 0.3 * np.sin(2 * np.pi * f * 2 * t) * np.exp(-t * 5), mel, beat, 0.2)
    for bar in range(4):
        for k in (0, 1.5, 2.5):
            place(buf, kick(0.2), (bar * 4 + k) * beat, 0.35)
        for k in (1, 3):
            place(buf, hat(0.1), (bar * 4 + k) * beat, 0.4)
        for k in range(8):
            place(buf, hat(0.03), (bar * 4 + k / 2 + 0.25) * beat, 0.18)
    return finish(buf, stereo_width=0.35)


def licorice():
    """Dark, moody synthwave: minor arps and a driving bass, 100 bpm."""
    buf, beat = blank(100, 4)
    prog = [[57, 60, 64], [53, 57, 60], [48, 52, 55], [55, 59, 62]]  # Am F C G
    for c, ch in enumerate(prog):
        arp = [ch[0], ch[1], ch[2], ch[1] + 12, ch[2] + 12, ch[1] + 12, ch[2], ch[1]]
        for i in range(16):
            tt = t_of(beat / 4 * 0.95)
            s = lowpass(saw(hz(arp[i % 8] + 12), tt), 1500 + 1500 * (i % 4 == 0)) * adsr(len(tt), a=0.002, d=0.05, s=0.5, r=0.02)
            place(buf, s, (c * 4 + i / 4) * beat, 0.09)
        for i in range(8):
            tt = t_of(beat / 2 * 0.9)
            s = lowpass(saw(hz(ch[0] - 12), tt), 400 + 900 * np.exp(-tt * 20)) * adsr(len(tt), a=0.002, d=0.1, s=0.6, r=0.02)
            place(buf, s, (c * 4 + i / 2) * beat, 0.4)
        for n in ch:
            note_at(buf, lambda f, t: lowpass(saw(f, t), 900), n, c * 4 * beat, 4 * beat, 0.04, a=0.4, d=0.5, s=0.8, r=0.3)
    lead = [(76, 0, 1.5), (72, 1.5, .5), (74, 2, 2), (69, 4, 1.5), (72, 5.5, .5), (71, 6, 2),
            (76, 8, 1.5), (79, 9.5, .5), (77, 10, 2), (76, 12, 1), (74, 13, 1), (71, 14, 2)]
    play(buf, lambda f, t: saw(f, t) * 0.5 + square(f, t, 0.5) * 0.3, lead, beat, 0.1, a=0.02, d=0.2, s=0.7, r=0.1)
    beat_grid(buf, beat, 4, kick_at=(0, 1, 2, 3), snare_at=(1, 3), kg=0.55, sg=0.45, hg=0.2)
    return finish(buf, stereo_width=0.4, delay_s=beat * 0.75)


def marshmallow():
    """A soft music-box lullaby in 3/4, 84 bpm."""
    buf, beat = blank(84, 4, per_bar=3)
    mel = [(79, 0), (84, 1), (83, 2), (81, 3), (79, 4), (76, 5), (77, 6), (79, 7), (81, 8), (79, 9), (76, 10), (74, 11),
           (72, 11.5)]
    struck(buf, musicbox, mel, beat, 0.3, ring=2.0)
    bass = [(48, 0), (55, 1), (55, 2), (45, 3), (52, 4), (52, 5), (41, 6), (48, 7), (48, 8), (43, 9), (50, 10), (50, 11)]
    struck(buf, musicbox, [(n + 12, b) for n, b in bass], beat, 0.14, ring=1.2)
    for c, root in enumerate((48, 45, 41, 43)):
        for n in (root + 12, root + 16, root + 19):
            note_at(buf, lambda f, t: np.sin(2 * np.pi * f * t), n, c * 3 * beat, 3 * beat, 0.04, a=0.5, d=0.4, s=0.8, r=0.5)
    return finish(buf, stereo_width=0.4, delay_s=beat * 0.5)


def peppermint():
    """Fast, frosty chiptune with triplet runs and noise drums, 168 bpm."""
    buf, beat = blank(168, 4)
    prog = [[64, 67, 71], [60, 64, 67], [62, 66, 69], [59, 62, 66]]  # Em C D Bm
    for c, ch in enumerate(prog):
        for i in range(12):  # triplets
            n = ch[i % 3] + 12 + (12 if (i // 3) % 2 else 0)
            note_at(buf, lambda f, t: square(f, t, 0.125), n, (c * 4 + i / 3) * beat, beat / 3 * 0.85, 0.08,
                    a=0.001, d=0.04, s=0.5, r=0.01)
        for i in range(8):
            note_at(buf, tri, ch[0] - 12 + (12 if i % 2 else 0), (c * 4 + i / 2) * beat, beat / 2 * 0.9, 0.38,
                    a=0.002, d=0.05, s=0.8, r=0.01)
    lead = [(83, 0, 1), (81, 1, .5), (79, 1.5, .5), (76, 2, 2), (79, 4, 1), (81, 5, 1), (83, 6, 2),
            (86, 8, 1), (83, 9, .5), (81, 9.5, .5), (78, 10, 2), (79, 12, .5), (81, 12.5, .5), (83, 13, 1), (88, 14, 2)]
    play(buf, lambda f, t: square(f, t, 0.5), lead, beat, 0.12, a=0.002, d=0.05, s=0.8, r=0.02)
    for bar in range(4):
        for q in range(4):
            place(buf, kick(0.12), (bar * 4 + q) * beat, 0.45 if q % 2 == 0 else 0)
            place(buf, snare(0.08), (bar * 4 + q) * beat, 0.3 if q % 2 else 0)
            place(buf, hat(0.03), (bar * 4 + q + 0.5) * beat, 0.3)
    return finish(buf, stereo_width=0.25)


def rock_candy():
    """Crunchy power-chord riff and a big rock beat, a nod to Rockin', 140 bpm."""
    buf, beat = blank(140, 4)

    def guitar(f, t):
        raw = saw(f, t) + saw(f * 1.5, t) * 0.8 + saw(f * 2, t) * 0.4   # power chord
        return np.tanh(lowpass(raw, 2600) * 4) * np.exp(-t * 1.5)

    riff = [(40, 0, .5), (40, .5, .5), (43, 1, .5), (45, 1.5, 1), (40, 2.5, .5), (47, 3, .5), (45, 3.5, .5),
            (40, 4, .5), (40, 4.5, .5), (43, 5, .5), (45, 5.5, 1), (48, 6.5, .5), (47, 7, 1),
            (40, 8, .5), (40, 8.5, .5), (43, 9, .5), (45, 9.5, 1), (40, 10.5, .5), (47, 11, .5), (45, 11.5, .5),
            (48, 12, 1), (47, 13, 1), (45, 14, 1), (43, 15, 1)]
    for n, b, l in riff:
        tt = t_of(l * beat * 0.92)
        place(buf, guitar(hz(n + 12), tt) * adsr(len(tt), a=0.003, d=0.1, s=0.8, r=0.03), b * beat, 0.22)
        place(buf, lowpass(saw(hz(n), tt), 500) * adsr(len(tt), a=0.003, d=0.1, s=0.7, r=0.03), b * beat, 0.3)
    beat_grid(buf, beat, 4, kick_at=(0, 1.5, 2), snare_at=(1, 3), hats=(0, 0.5), kg=0.8, sg=0.65, hg=0.2,
              snare_fn=lambda: snare(0.22))
    return finish(buf, stereo_width=0.3)


def toffee():
    """Funky slap bass and brass stabs, 110 bpm."""
    buf, beat = blank(110, 4)
    bass = [(40, 0), (52, .5), (40, .75), (43, 1.5), (45, 2), (40, 2.75), (52, 3.25), (50, 3.5)]
    for bar in range(4):
        shift = [0, 0, 5, 7][bar]
        for n, b in bass:
            tt = t_of(beat * 0.3)
            s = lowpass(saw(hz(n + shift), tt) + square(hz(n + shift), tt, 0.5) * 0.5,
                        300 + 3000 * np.exp(-tt * 30)) * adsr(len(tt), a=0.001, d=0.08, s=0.5, r=0.02)
            place(buf, s, (bar * 4 + b) * beat, 0.5)
        for k in (1, 2.5):
            for n in (64, 67, 71):
                tt = t_of(beat * 0.3)
                s = lowpass(saw(hz(n + shift), tt) + saw(hz(n + shift) * 1.004, tt), 1200 + 3500 * np.exp(-tt * 12))
                place(buf, s * adsr(len(tt), a=0.015, d=0.1, s=0.6, r=0.04), (bar * 4 + k) * beat, 0.07)
        for q in range(8):
            place(buf, pluck(hz(76 + shift), t_of(0.1), 2500), (bar * 4 + q / 2 + 0.25) * beat, 0.04)
    beat_grid(buf, beat, 4, kick_at=(0, 0.75, 2.5), snare_at=(1, 3), hats=(0, 0.25, 0.5, 0.75), kg=0.6, sg=0.5, hg=0.15)
    return finish(buf, stereo_width=0.3)


# --- Notifications (short, not looped) ----------------------------------------

def shot(seconds):
    return np.zeros(int(seconds * SR))


def fizz():
    buf = shot(1.2)
    for i, n in enumerate((84, 88, 91, 96)):
        place(buf, fm_bell(hz(n), t_of(0.8), ratio=7, index=0.9, decay=5), i * 0.05, 0.35)
    for k in range(25):
        tt = t_of(0.06)
        place(buf, np.sin(2 * np.pi * rng.uniform(4000, 8000) * tt) * np.exp(-tt * 60), rng.uniform(0.05, 0.6), 0.08)
    return finish(buf, stereo_width=0.4)


def sprinkle():
    buf = shot(1.3)
    for i, n in enumerate((91, 88, 84)):
        place(buf, musicbox(hz(n), t_of(1.0)), i * 0.11, 0.4)
    return finish(buf, stereo_width=0.3, delay_s=0.16)


def bonbon():
    buf = shot(1.0)
    for i, n in enumerate((72, 79)):
        place(buf, marimba(hz(n), t_of(0.7)), i * 0.16, 0.6)
    return finish(buf)


def crunch():
    buf = shot(0.6)
    place(buf, hat(0.05), 0, 0.9)
    tt = t_of(0.12)
    place(buf, square(hz(84), tt, 0.25) * adsr(len(tt), a=0.001, d=0.05, s=0.4, r=0.03), 0.06, 0.3)
    place(buf, square(hz(91), tt, 0.25) * adsr(len(tt), a=0.001, d=0.05, s=0.4, r=0.03), 0.13, 0.3)
    return finish(buf)


def mint():
    buf = shot(1.6)
    place(buf, fm_bell(hz(88), t_of(1.5), ratio=3.5, index=1.5, decay=2.2), 0, 0.5)
    place(buf, fm_bell(hz(100), t_of(1.0), ratio=2.0, index=0.5, decay=4.0), 0.01, 0.1)
    return finish(buf, stereo_width=0.3)


def drop():
    buf = shot(0.7)
    tt = t_of(0.35)
    f = 600 + 1400 * np.exp(-tt * 25)
    s = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-tt * 12)
    place(buf, s, 0, 0.8)
    tt = t_of(0.25)
    f2 = 900 + 900 * np.exp(-tt * 30)
    place(buf, np.sin(2 * np.pi * np.cumsum(f2) / SR) * np.exp(-tt * 18), 0.16, 0.35)
    return finish(buf)


def truffle():
    buf = shot(1.8)
    for i, n in enumerate((65, 69, 72, 77)):
        place(buf, epiano(hz(n), t_of(1.6)), i * 0.045, 0.3)
    return finish(buf, stereo_width=0.35)


def praline():
    buf = shot(0.8)
    tt = t_of(0.08)
    place(buf, square(hz(83), tt, 0.5) * adsr(len(tt), a=0.001, d=0.02, s=0.8, r=0.01), 0, 0.3)
    tt = t_of(0.5)
    place(buf, square(hz(88), tt, 0.5) * adsr(len(tt), a=0.001, d=0.1, s=0.5, r=0.3), 0.08, 0.3)
    return finish(buf)


# --- Alarms (looped, they need to wake you) -----------------------------------

def sugar_rush():
    """Racing chiptune arps climbing higher each bar, 160 bpm."""
    buf, beat = blank(160, 4)
    for bar in range(4):
        base = 60 + bar * 2
        for i in range(16):
            n = base + [0, 4, 7, 12, 16, 12, 7, 4][i % 8] + 12
            note_at(buf, lambda f, t: square(f, t, 0.25), n, (bar * 4 + i / 4) * beat, beat / 4 * 0.85, 0.14,
                    a=0.001, d=0.03, s=0.7, r=0.01)
        for q in range(4):
            place(buf, kick(0.12), (bar * 4 + q) * beat, 0.5)
            place(buf, snare(0.08), (bar * 4 + q + 0.5) * beat, 0.25)
    return finish(buf, stereo_width=0.2)


def candyfloss():
    """Bright bells ringing a rising pattern, busier each time round, 120 bpm."""
    buf, beat = blank(120, 4)
    pat = [84, 88, 91, 88]
    for bar in range(4):
        steps = 4 * (bar + 1)
        for i in range(steps):
            n = pat[i % 4] + (12 if bar == 3 and i % 2 else 0)
            place(buf, fm_bell(hz(n), t_of(0.9), ratio=3.5, index=1.8, decay=3), (bar * 4 + i * 4 / steps) * beat, 0.25)
        place(buf, fm_bell(hz(60), t_of(2.0), ratio=1.4, index=2, decay=1.2), bar * 4 * beat, 0.3)
    return finish(buf, stereo_width=0.35, delay_s=beat * 0.5)


def honeycomb():
    """Rolling marimba ostinato with a deep pulse, 132 bpm."""
    buf, beat = blank(132, 2)
    ost = [72, 76, 79, 84, 79, 76, 74, 77, 81, 86, 81, 77, 76, 79, 83, 88]
    for rep in range(2):
        for i, n in enumerate(ost):
            place(buf, marimba(hz(n), t_of(0.5)), (rep * 4 + i / 4) * beat, 0.3)
        for q in range(4):
            place(buf, marimba(hz(48), t_of(0.6)), (rep * 4 + q) * beat, 0.5)
            place(buf, kick(0.15), (rep * 4 + q) * beat, 0.35)
    return finish(buf, stereo_width=0.3)


def fudge():
    """The classic beep-beep-beep-beep wake-up, made of candy chords."""
    buf = shot(2.0)
    for k in range(4):
        tt = t_of(0.12)
        s = sum(square(hz(n), tt, 0.5) for n in (84, 88, 91)) / 3
        place(buf, s * adsr(len(tt), a=0.003, d=0.02, s=0.9, r=0.02), k * 0.2, 0.4)
    return finish(buf)


TONES = {
    # ringtones (looped)
    "Gumdrop": ("ringtones", gumdrop), "Lollipop": ("ringtones", lollipop), "Taffy": ("ringtones", taffy),
    "Jawbreaker": ("ringtones", jawbreaker), "Sherbet": ("ringtones", sherbet),
    "Bubblegum": ("ringtones", bubblegum), "Butterscotch": ("ringtones", butterscotch),
    "Caramel": ("ringtones", caramel), "Licorice": ("ringtones", licorice),
    "Marshmallow": ("ringtones", marshmallow), "Peppermint": ("ringtones", peppermint),
    "RockCandy": ("ringtones", rock_candy), "Toffee": ("ringtones", toffee),
    # notifications
    "Fizz": ("notifications", fizz), "Sprinkle": ("notifications", sprinkle), "Bonbon": ("notifications", bonbon),
    "Crunch": ("notifications", crunch), "Mint": ("notifications", mint), "Drop": ("notifications", drop),
    "Truffle": ("notifications", truffle), "Praline": ("notifications", praline),
    # alarms (looped)
    "SugarRush": ("alarms", sugar_rush), "Candyfloss": ("alarms", candyfloss),
    "Honeycomb": ("alarms", honeycomb), "Fudge": ("alarms", fudge),
}


def write_ogg(stereo, path, loop=True):
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as tmp:
        wav = tmp.name
    try:
        with wave.open(wav, "wb") as w:
            w.setnchannels(2)
            w.setsampwidth(2)
            w.setframerate(SR)
            w.writeframes((stereo * 32767).astype("<i2").tobytes())
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", wav, "-c:a", "libvorbis", "-q:a", "5",
                        "-metadata", f"ANDROID_LOOP={'true' if loop else 'false'}", "-metadata", "artist=CandyOS",
                        "-metadata", f"title={os.path.splitext(os.path.basename(path))[0]}",
                        path], check=True)
    finally:
        os.unlink(wav)


def main():
    out = sys.argv[1] if len(sys.argv) > 1 else "."
    os.makedirs(out, exist_ok=True)
    only = sys.argv[2:] or list(TONES)
    for name in only:
        kind, make = TONES[name]
        os.makedirs(os.path.join(out, kind), exist_ok=True)
        write_ogg(make(), os.path.join(out, kind, f"{name}.ogg"), loop=kind != "notifications")
        print(f"candyos: {kind}/{name}.ogg")


if __name__ == "__main__":
    main()
