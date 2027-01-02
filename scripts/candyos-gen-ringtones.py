#!/usr/bin/env python3
"""CandyOS's own ringtones, in the spirit of CyanogenMod 11's (short, bright,
synthesised loops like Highscore, Rockin and Boxbeat), with candy names.

Everything is synthesised here from scratch (no samples), so the sounds are
CandyOS's own and can ship under CC0.

    python3 scripts/candyos-gen-ringtones.py <out dir>

Writes <out dir>/<Name>.ogg (44.1 kHz Vorbis, tagged ANDROID_LOOP=true so the
phone loops them seamlessly) for Gumdrop, Lollipop, Taffy, Jawbreaker, Sherbet.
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


TONES = {"Gumdrop": gumdrop, "Lollipop": lollipop, "Taffy": taffy,
         "Jawbreaker": jawbreaker, "Sherbet": sherbet}


def write_ogg(stereo, path):
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as tmp:
        wav = tmp.name
    try:
        with wave.open(wav, "wb") as w:
            w.setnchannels(2)
            w.setsampwidth(2)
            w.setframerate(SR)
            w.writeframes((stereo * 32767).astype("<i2").tobytes())
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", wav, "-c:a", "libvorbis", "-q:a", "5",
                        "-metadata", "ANDROID_LOOP=true", "-metadata", "artist=CandyOS",
                        "-metadata", f"title={os.path.splitext(os.path.basename(path))[0]}",
                        path], check=True)
    finally:
        os.unlink(wav)


def main():
    out = sys.argv[1] if len(sys.argv) > 1 else "."
    os.makedirs(out, exist_ok=True)
    only = sys.argv[2:] or list(TONES)
    for name in only:
        write_ogg(TONES[name](), os.path.join(out, f"{name}.ogg"))
        print(f"candyos: {name}.ogg")


if __name__ == "__main__":
    main()
