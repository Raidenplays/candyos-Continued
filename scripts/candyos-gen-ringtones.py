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



# --- One for each Android dessert, in that version's spirit --------------------

def bitcrush(x, bits=6, hold=3):
    x = np.round(x * (2 ** bits)) / (2 ** bits)
    return np.repeat(x[::hold], hold)[:len(x)]


def whoosh(seconds, f0, f1):
    t = t_of(seconds)
    noise = rng.uniform(-1, 1, len(t))
    cut = np.geomspace(f0, f1, len(t))
    return lowpass(noise, cut) * np.sin(np.pi * t / seconds) ** 2


def finish_lr(left, right, delay_s=None):
    if delay_s:
        left, right = echo(left, delay_s), echo(right, delay_s * 1.5)
    st = np.tanh(np.stack([left, right], axis=1) * 1.2)
    return st / np.max(np.abs(st)) * 0.89


def cupcake():
    """Android 1.5 (2009): the first dessert. Simple, lo-fi, plucky, a little robot bop."""
    buf, beat = blank(120, 2)
    mel = [(72, 0), (74, .5), (76, 1), (79, 1.5), (76, 2), (72, 2.5), (74, 3), (67, 3.5),
           (72, 4), (74, 4.5), (76, 5), (79, 5.5), (81, 6), (79, 6.5), (76, 7), (72, 7.5)]
    play(buf, lambda f, t: square(f, t, 0.5), [(n, b, .4) for n, b in mel], beat, 0.22, a=0.002, d=0.08, s=0.5, r=0.03)
    play(buf, tri, [(48, b, .8) for b in range(0, 8, 2)] + [(55, b, .8) for b in range(1, 8, 2)], beat, 0.5,
         a=0.002, d=0.1, s=0.7, r=0.03)
    for b in range(8):
        place(buf, kick(0.1), b * beat, 0.35 if b % 2 == 0 else 0)
        place(buf, hat(0.03), b * beat + beat / 2, 0.3)
    return finish(bitcrush(buf, 5, 4))


def donut():
    """Android 1.6: rounder and friendlier. A bouncy, doughy bassline and sweet blips."""
    buf, beat = blank(112, 2)
    bass = [(43, 0), (43, .75), (50, 1.5), (43, 2), (45, 3), (47, 3.5),
            (48, 4), (48, 4.75), (55, 5.5), (48, 6), (50, 7), (47, 7.5)]
    for n, b in bass:
        tt = t_of(beat * 0.5)
        f = hz(n) * (1 + 0.5 * np.exp(-tt * 40))
        s = np.sin(2 * np.pi * np.cumsum(f) / SR) * adsr(len(tt), a=0.002, d=0.15, s=0.5, r=0.04)
        place(buf, s, b * beat, 0.6)
    mel = [(79, .5), (83, 1), (86, 1.5), (83, 2.5), (81, 4.5), (84, 5), (88, 5.5), (86, 6.5), (83, 7)]
    struck(buf, lambda f, t: np.sin(2 * np.pi * f * t) * np.exp(-t * 8) + 0.2 * np.sin(4 * np.pi * f * t) * np.exp(-t * 14),
           mel, beat, 0.3, ring=0.6)
    beat_grid(buf, beat, 2, kick_at=(0, 2), snare_at=(1, 3), kg=0.4, sg=0.25, hg=0.2)
    return finish(bitcrush(buf, 8, 2), stereo_width=0.2)


def eclair():
    """Android 2.0/2.1, the Droid era: dark, techy, robotic and metallic."""
    buf, beat = blank(104, 4)
    for bar in range(4):
        root = [45, 45, 41, 43][bar]
        for i in range(8):
            tt = t_of(beat * 0.45)
            s = lowpass(square(hz(root - 12 + (12 if i % 4 == 3 else 0)), tt, 0.5), 700) * adsr(len(tt), a=0.002, d=0.1, s=0.6, r=0.02)
            place(buf, s, (bar * 4 + i / 2) * beat, 0.45)
        for k in (0, 1.5, 3):
            tt = t_of(0.5)
            metal = fm_bell(hz(root + 24), tt, ratio=1.41, index=6, decay=6)
            place(buf, metal, (bar * 4 + k) * beat, 0.18)
    lead = [(69, 0, 1), (72, 1, 1), (76, 2, 2), (74, 4, 1), (72, 5, 1), (71, 6, 2),
            (69, 8, 1), (72, 9, 1), (77, 10, 2), (76, 12, 1.5), (74, 13.5, .5), (76, 14, 2)]
    play(buf, lambda f, t: np.sign(np.sin(2 * np.pi * f * t)) * 0.5 + saw(f, t) * 0.4, lead, beat, 0.08,
         a=0.01, d=0.1, s=0.8, r=0.05)
    beat_grid(buf, beat, 4, kick_at=(0, 0.75, 2), snare_at=(1, 3), kg=0.7, sg=0.5, hg=0.2)
    return finish(buf, stereo_width=0.25)


def froyo():
    """Android 2.2: frozen yogurt and the big speed-up. Icy, quick and cool."""
    buf, beat = blank(136, 4)
    prog = [[69, 72, 76], [65, 69, 72], [67, 71, 74], [64, 67, 71]]
    for c, ch in enumerate(prog):
        for i in range(16):
            n = ch[i % 3] + 12 * (1 + (i // 8))
            place(buf, fm_bell(hz(n), t_of(0.5), ratio=5.0, index=1.0, decay=7), (c * 4 + i / 4) * beat, 0.12)
        for n in ch:
            note_at(buf, lambda f, t: lowpass(saw(f, t), 2200), n - 12, c * 4 * beat, 4 * beat, 0.05, a=0.2, d=0.3, s=0.7, r=0.3)
        play(buf, tri, [(ch[0] - 24, c * 4 + k, .9) for k in range(4)], beat, 0.4, a=0.003, d=0.1, s=0.7, r=0.03)
    beat_grid(buf, beat, 4, kick_at=(0, 2), snare_at=(1, 3), hats=(0.25, 0.5, 0.75), kg=0.5, sg=0.35, hg=0.2)
    return finish(buf, stereo_width=0.4, delay_s=beat * 0.75)


def gingerbread():
    """Android 2.3: green on black, the Nexus S. Warm, a bit gritty, a spicy groove."""
    buf, beat = blank(100, 4)
    for bar in range(4):
        root = [50, 50, 48, 45][bar]
        for k, n in ((0, root), (0.75, root), (1.5, root + 12), (2.5, root + 7), (3.25, root + 10)):
            tt = t_of(beat * 0.4)
            s = np.tanh(lowpass(saw(hz(n - 12), tt), 900 + 1500 * np.exp(-tt * 15)) * 2) * adsr(len(tt), a=0.002, d=0.1, s=0.6, r=0.03)
            place(buf, s, (bar * 4 + k) * beat, 0.35)
        for n in (root + 12, root + 15, root + 19):
            for k in (1, 3):
                place(buf, epiano(hz(n), t_of(0.7)), (bar * 4 + k) * beat, 0.08)
    mel = [(74, 0, .5), (77, .5, .5), (79, 1, 1), (77, 2.5, .5), (74, 3, 1), (72, 4, .5), (74, 4.5, .5), (77, 5, 2),
           (74, 8, .5), (77, 8.5, .5), (81, 9, 1), (79, 10.5, .5), (77, 11, 1), (74, 12, 2), (72, 14, 1), (74, 15, 1)]
    play(buf, lambda f, t: square(f, t, 0.5) * 0.6 + saw(f, t) * 0.3, mel, beat, 0.1, a=0.005, d=0.1, s=0.7, r=0.04)
    beat_grid(buf, beat, 4, kick_at=(0, 1.75, 2.5), snare_at=(1, 3), hats=(0, 0.5), kg=0.6, sg=0.45, hg=0.2)
    return finish(buf, stereo_width=0.25)


def honeycomb_tablet():
    """Android 3.0, the tablet release: blue, holographic, spacey and wide."""
    buf, beat = blank(90, 3)
    chords = [[57, 64, 67, 71, 76], [53, 60, 64, 67, 72], [55, 62, 67, 71, 74]]
    for c, ch in enumerate(chords):
        length = 4 * beat
        tt = t_of(length + 1.0)
        for n in ch:
            for det in (0.996, 1.004):
                sweep = 600 + 2400 * (0.5 - 0.5 * np.cos(2 * np.pi * tt / (length + 1.0)))
                s = lowpass(saw(hz(n) * det, tt), sweep) * adsr(len(tt), a=0.8, d=0.5, s=0.8, r=1.0)
                place(buf, s, c * length, 0.035)
        for i in range(8):
            n = ch[(i * 2) % 5] + 12
            place(buf, fm_bell(hz(n), t_of(1.2), ratio=2.0, index=1.5, decay=2.5), (c * 4 + i / 2) * beat, 0.1)
        place(buf, whoosh(1.5, 300, 6000), (c * 4 + 2.5) * beat, 0.12)
        note_at(buf, lambda f, t: np.sin(2 * np.pi * f * t), ch[0] - 24, c * length, length, 0.35, a=0.2, d=0.3, s=0.8, r=0.4)
    return finish(buf, stereo_width=0.5, delay_s=beat * 0.75)


def ice_cream_sandwich():
    """Android 4.0: Holo arrives. Clean, confident, crisp and modern."""
    buf, beat = blank(118, 4)
    prog = [[62, 66, 69], [59, 62, 66], [55, 59, 62], [57, 61, 64]]  # D Bm G A
    for c, ch in enumerate(prog):
        for k in (0, 0.5, 1, 1.5, 2, 2.5, 3, 3.5):
            for n in ch:
                place(buf, pluck(hz(n + 12), t_of(0.3), 2500), (c * 4 + k) * beat, 0.05 if k % 1 else 0.07)
        play(buf, lambda f, t: saw(f, t), [(ch[0] - 12, c * 4 + k, .45) for k in (0, 1, 2, 3)], beat, 0.15,
             a=0.003, d=0.1, s=0.6, r=0.03)
    mel = [(78, 0, 1), (76, 1, .5), (74, 1.5, .5), (76, 2, 2), (74, 4, 1), (71, 5, 1), (74, 6, 2),
           (78, 8, 1), (81, 9, 1), (79, 10, 1.5), (78, 11.5, .5), (76, 12, 2), (73, 14, 2)]
    play(buf, lambda f, t: tri(f, t) * 0.6 + np.sin(2 * np.pi * 2 * f * t) * 0.3, mel, beat, 0.22, a=0.01, d=0.1, s=0.8, r=0.06)
    beat_grid(buf, beat, 4, kick_at=(0, 2, 2.5), snare_at=(1, 3), kg=0.6, sg=0.45, hg=0.25, snare_fn=lambda: clap())
    return finish(buf, stereo_width=0.35, delay_s=beat * 0.75)


def jelly_bean():
    """Android 4.1-4.3, Project Butter: everything silky smooth. Flowing, buttery arps."""
    buf, beat = blank(104, 4)
    prog = [[60, 64, 67, 71], [57, 60, 64, 67], [53, 57, 60, 64], [55, 59, 62, 65]]
    for c, ch in enumerate(prog):
        up = ch + [n + 12 for n in ch]
        seq = up + up[::-1]
        for i in range(16):
            note_at(buf, lambda f, t: np.sin(2 * np.pi * f * t) + 0.25 * np.sin(4 * np.pi * f * t),
                    seq[i] + 12, (c * 4 + i / 4) * beat, beat * 0.5, 0.1, a=0.02, d=0.1, s=0.6, r=0.1)
        for n in ch:
            note_at(buf, lambda f, t: lowpass(saw(f, t), 1200), n - 12, c * 4 * beat, 4 * beat, 0.04, a=0.4, d=0.4, s=0.8, r=0.4)
        note_at(buf, lambda f, t: np.sin(2 * np.pi * f * t), ch[0] - 24, c * 4 * beat, 4 * beat, 0.35, a=0.05, d=0.3, s=0.8, r=0.3)
    beat_grid(buf, beat, 4, kick_at=(0, 2), snare_at=(1, 3), hats=(0.5,), kg=0.35, sg=0.2, hg=0.15, snare_fn=lambda: clap())
    return finish(buf, stereo_width=0.45, delay_s=beat * 0.75)


def kitkat():
    """Android 4.4, CandyOS's home: cheerful, playful, a little candy-pop anthem."""
    buf, beat = blank(126, 4)
    prog = [[65, 69, 72], [62, 65, 69], [58, 62, 65], [60, 64, 67]]  # F Dm Bb C
    for c, ch in enumerate(prog):
        for k in (0, 0.75, 1.5, 2.5, 3):
            for n in ch:
                place(buf, marimba(hz(n + 12), t_of(0.5)), (c * 4 + k) * beat, 0.08)
        play(buf, tri, [(ch[0] - 12, c * 4 + k, .45) for k in (0, 1, 1.5, 2, 3)], beat, 0.42, a=0.003, d=0.1, s=0.6, r=0.03)
    hook = [(77, 0, .5), (79, .5, .5), (81, 1, 1), (84, 2, 1), (81, 3, .5), (79, 3.5, .5), (77, 4, 1), (74, 5, 1), (77, 6, 2),
            (77, 8, .5), (79, 8.5, .5), (81, 9, 1), (86, 10, 1), (84, 11, .5), (82, 11.5, .5), (81, 12, 1), (79, 13, 1), (77, 14, 2)]
    play(buf, lambda f, t: square(f, t, 0.5) * 0.4 + tri(f, t) * 0.5, hook, beat, 0.18, a=0.004, d=0.08, s=0.7, r=0.04)
    struck(buf, fm_bell, [(n + 12, b) for n, b, _ in hook[::3]], beat, 0.06)
    beat_grid(buf, beat, 4, snare_fn=lambda: clap(), kg=0.6, sg=0.5)
    return finish(buf, stereo_width=0.35, delay_s=beat * 0.75)


def lollipop_material():
    """Android 5.0, Material Design: bold colour, paper and ink. Bright plucks that ripple out."""
    buf, beat = blank(120, 4)
    prog = [[64, 67, 71], [60, 64, 67], [62, 66, 69], [59, 62, 66]]
    for c, ch in enumerate(prog):
        for i, k in enumerate((0, 0.5, 1.25, 2, 2.75, 3.5)):
            n = ch[i % 3] + 12
            place(buf, pluck(hz(n), t_of(0.6), 5000), (c * 4 + k) * beat, 0.16)
            place(buf, pluck(hz(n + 12), t_of(0.4), 3000), (c * 4 + k + 0.25) * beat, 0.05)   # the ripple
        play(buf, lambda f, t: np.sin(2 * np.pi * f * t) + 0.3 * square(f, t, 0.5), [(ch[0] - 12, c * 4 + k, .4) for k in (0, 1.5, 2, 3)],
             beat, 0.35, a=0.003, d=0.1, s=0.6, r=0.03)
    beat_grid(buf, beat, 4, kick_at=(0, 2), snare_at=(1, 3), kg=0.55, sg=0.4, hg=0.25, snare_fn=lambda: clap())
    return finish(buf, stereo_width=0.4, delay_s=beat * 0.5)


def marshmallow_doze():
    """Android 6.0, the Doze release: soft, fluffy and sleepy, a gentle cloud of chords."""
    buf, beat = blank(80, 3)
    chords = [[60, 64, 67, 71], [57, 60, 64, 67], [53, 57, 60, 64]]
    for c, ch in enumerate(chords):
        length = 4 * beat
        tt = t_of(length + 0.8)
        for n in ch:
            s = (np.sin(2 * np.pi * hz(n) * tt) + 0.3 * np.sin(4 * np.pi * hz(n) * tt)) * adsr(len(tt), a=0.7, d=0.5, s=0.8, r=0.8)
            place(buf, s, c * length, 0.07)
        for i, k in enumerate((0, 1.5, 2, 3)):
            place(buf, musicbox(hz(ch[(i + 1) % 4] + 12), t_of(1.5)), (c * 4 + k) * beat, 0.15)
    return finish(buf, stereo_width=0.45, delay_s=beat * 0.75)


def nougat():
    """Android 7.0, split-screen: two melodies, one in each ear, that fit together."""
    buf_l, beat = blank(112, 4)
    buf_r = np.zeros_like(buf_l)
    left = [(72, 0), (76, 1), (79, 2), (76, 3), (74, 4), (77, 5), (81, 6), (77, 7),
            (72, 8), (76, 9), (79, 10), (84, 11), (83, 12), (79, 13), (77, 14), (74, 15)]
    right = [(79, 0.5), (84, 1.5), (83, 2.5), (79, 3.5), (81, 4.5), (86, 5.5), (84, 6.5), (81, 7.5),
             (79, 8.5), (84, 9.5), (88, 10.5), (86, 11.5), (84, 12.5), (83, 13.5), (81, 14.5), (79, 15.5)]
    struck(buf_l, marimba, left, beat, 0.35, ring=0.6)
    struck(buf_r, lambda f, t: fm_bell(f, t, ratio=3.5, index=1.2, decay=4), right, beat, 0.25, ring=0.6)
    bass = np.zeros_like(buf_l)
    play(bass, tri, [(n, b, .9) for n, b in zip([48, 48, 50, 50, 48, 48, 43, 43] * 2, range(0, 16))], beat, 0.4,
         a=0.003, d=0.1, s=0.6, r=0.03)
    beat_grid(bass, beat, 4, kick_at=(0, 2), snare_at=(1, 3), kg=0.5, sg=0.35, hg=0.2)
    return finish_lr(buf_l + bass, buf_r + bass, delay_s=beat * 0.5)


def oreo():
    """Android 8.0: notification dots and picture-in-picture. Dark bass, creamy bells, little dots."""
    buf, beat = blank(108, 4)
    for bar in range(4):
        root = [41, 41, 44, 46][bar]
        for k, n in ((0, root), (1.5, root), (2, root + 7), (3, root + 12)):
            tt = t_of(beat * 0.8)
            s = lowpass(saw(hz(n - 12), tt) + square(hz(n - 12), tt, 0.5) * 0.4, 500) * adsr(len(tt), a=0.003, d=0.2, s=0.7, r=0.05)
            place(buf, s, (bar * 4 + k) * beat, 0.45)
        for n in (root + 24, root + 27, root + 31):
            note_at(buf, lambda f, t: np.sin(2 * np.pi * f * t) + 0.2 * np.sin(6 * np.pi * f * t), n, bar * 4 * beat, 4 * beat, 0.06,
                    a=0.3, d=0.3, s=0.8, r=0.4)
        for i in range(3):   # the dots
            tt = t_of(0.07)
            place(buf, np.sin(2 * np.pi * hz(root + 43 + i * 2) * tt) * np.exp(-tt * 40), (bar * 4 + 3 + i / 4) * beat, 0.2)
    mel = [(77, 0), (80, 1), (82, 2), (84, 4), (82, 5), (80, 6), (77, 8), (80, 9), (84, 10), (87, 12), (85, 13), (84, 14)]
    struck(buf, lambda f, t: fm_bell(f, t, ratio=2.0, index=1.0, decay=2.5), mel, beat, 0.2, ring=1.5)
    beat_grid(buf, beat, 4, kick_at=(0, 2.5), snare_at=(1, 3), kg=0.55, sg=0.4, hg=0.2)
    return finish(buf, stereo_width=0.35)


def pie():
    """Android 9: gesture navigation and adaptive everything. Minimal, modern, with swipes."""
    buf, beat = blank(116, 4)
    prog = [[62, 65, 69, 72], [58, 62, 65, 69], [60, 64, 67, 70], [57, 60, 64, 67]]
    for c, ch in enumerate(prog):
        for k in (0, 2.5):
            for n in ch:
                tt = t_of(beat * 1.2)
                s = lowpass(saw(hz(n), tt) + saw(hz(n) * 1.005, tt), 1800 * np.exp(-tt * 2) + 300) * adsr(len(tt), a=0.01, d=0.3, s=0.4, r=0.1)
                place(buf, s, (c * 4 + k) * beat, 0.04)
        place(buf, whoosh(0.5, 400, 7000), (c * 4 + 3.5) * beat, 0.22)   # the swipe
        note_at(buf, lambda f, t: np.sin(2 * np.pi * f * t), ch[0] - 24, c * 4 * beat, 3.5 * beat, 0.4, a=0.01, d=0.3, s=0.7, r=0.1)
    mel = [(81, 0), (79, 0.75), (77, 1.5), (74, 3), (77, 4), (81, 4.75), (84, 5.5), (82, 7),
           (81, 8), (79, 8.75), (76, 9.5), (72, 11), (76, 12), (79, 12.75), (81, 13.5), (76, 15)]
    struck(buf, lambda f, t: np.sin(2 * np.pi * f * t) * np.exp(-t * 5) + 0.3 * np.sin(2 * np.pi * 2 * f * t) * np.exp(-t * 9),
           mel, beat, 0.25, ring=0.8)
    beat_grid(buf, beat, 4, kick_at=(0, 1.75, 2.5), snare_at=(1, 3), hats=(0.5,), kg=0.55, sg=0.3, hg=0.2, snare_fn=lambda: clap())
    return finish(buf, stereo_width=0.35, delay_s=beat * 0.75)


def quince_tart():
    """Android 10 ('Quince Tart' inside Google), the last dessert: dark theme, reflective, a fond farewell."""
    buf, beat = blank(76, 3)
    chords = [[57, 60, 64, 67], [53, 57, 60, 64], [55, 59, 62, 67]]
    mel = [(76, 0), (74, 1), (72, 2), (71, 2.5), (72, 3), (69, 4), (72, 5), (77, 6), (76, 7), (74, 8), (76, 9), (79, 10), (76, 11)]
    for c, ch in enumerate(chords):
        for k, n in enumerate(ch):
            place(buf, epiano(hz(n - 12), t_of(3.0)), (c * 4 + k * 0.08) * beat, 0.1)
            place(buf, epiano(hz(n - 12), t_of(2.0)), (c * 4 + 2 + k * 0.08) * beat, 0.06)
        note_at(buf, lambda f, t: np.sin(2 * np.pi * f * t), ch[0] - 24, c * 4 * beat, 4 * beat, 0.3, a=0.1, d=0.3, s=0.8, r=0.4)
    struck(buf, lambda f, t: epiano(f, t) + 0.2 * musicbox(f * 2, t), mel, beat, 0.2, ring=2.0)
    return finish(buf, stereo_width=0.4, delay_s=beat * 0.75)


TONES = {
    # ringtones (looped)
    "Gumdrop": ("ringtones", gumdrop), "Gobstopper": ("ringtones", lollipop), "Taffy": ("ringtones", taffy),
    "Jawbreaker": ("ringtones", jawbreaker), "Sherbet": ("ringtones", sherbet),
    "Bubblegum": ("ringtones", bubblegum), "Butterscotch": ("ringtones", butterscotch),
    "Caramel": ("ringtones", caramel), "Licorice": ("ringtones", licorice),
    "Meringue": ("ringtones", marshmallow), "Peppermint": ("ringtones", peppermint),
    "RockCandy": ("ringtones", rock_candy), "Toffee": ("ringtones", toffee),
    # one for each Android dessert, 1.5 to 10
    "Cupcake": ("ringtones", cupcake), "Donut": ("ringtones", donut), "Eclair": ("ringtones", eclair),
    "Froyo": ("ringtones", froyo), "Gingerbread": ("ringtones", gingerbread),
    "Honeycomb": ("ringtones", honeycomb_tablet), "IceCreamSandwich": ("ringtones", ice_cream_sandwich),
    "JellyBean": ("ringtones", jelly_bean), "KitKat": ("ringtones", kitkat),
    "Lollipop": ("ringtones", lollipop_material), "Marshmallow": ("ringtones", marshmallow_doze),
    "Nougat": ("ringtones", nougat), "Oreo": ("ringtones", oreo), "Pie": ("ringtones", pie),
    "QuinceTart": ("ringtones", quince_tart),
    # notifications
    "Fizz": ("notifications", fizz), "Sprinkle": ("notifications", sprinkle), "Bonbon": ("notifications", bonbon),
    "Crunch": ("notifications", crunch), "Mint": ("notifications", mint), "Drop": ("notifications", drop),
    "Truffle": ("notifications", truffle), "Praline": ("notifications", praline),
    # alarms (looped)
    "SugarRush": ("alarms", sugar_rush), "Candyfloss": ("alarms", candyfloss),
    "Brittle": ("alarms", honeycomb), "Fudge": ("alarms", fudge),
}


def write_ogg(stereo, path, loop=True):
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as tmp:
        wav = tmp.name
    try:
        with wave.open(wav, "wb") as w:
            w.setnchannels(2)
            w.setsampwidth(2)
            w.setframerate(SR)
            stereo = stereo / np.max(np.abs(stereo)) * 0.89   # same peak level for every sound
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
        global rng   # each sound gets its own seed, so regenerating one never changes the others
        rng = np.random.default_rng(sum(map(ord, name)))
        os.makedirs(os.path.join(out, kind), exist_ok=True)
        write_ogg(make(), os.path.join(out, kind, f"{name}.ogg"), loop=kind != "notifications")
        print(f"candyos: {kind}/{name}.ogg")


if __name__ == "__main__":
    main()
