#!/usr/bin/env python3
"""
Procedural audio generator for the Shuko Boss mod.

Generates the battle BGM and every attack / cast sound effect as .ogg (Vorbis)
files directly into src/main/resources/assets/shuko_boss/sounds/.

Requirements: python3, numpy, scipy, and `oggenc` (vorbis-tools).
    python3 tools/generate_sounds.py

All audio is synthesised from scratch (oscillators, Karplus-Strong plucks,
filtered noise), so the output is fully original and license-free.
"""
import os
import subprocess
import tempfile
import wave

import numpy as np
from scipy import signal

SR = 44100
RNG = np.random.default_rng(20261206)
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "src", "main", "resources", "assets", "shuko_boss", "sounds")


# ----------------------------------------------------------------------------
# helpers
# ----------------------------------------------------------------------------
def t_axis(sec):
    return np.arange(int(sec * SR)) / SR


def midi_hz(m):
    return 440.0 * 2 ** ((m - 69) / 12.0)


def noise(sec):
    return RNG.uniform(-1, 1, int(sec * SR))


def adsr(n, a=0.005, d=0.1, s=0.6, r=0.1):
    a_n, d_n, r_n = int(a * SR), int(d * SR), int(r * SR)
    s_n = max(0, n - a_n - d_n - r_n)
    env = np.concatenate([
        np.linspace(0, 1, max(a_n, 1), endpoint=False),
        np.linspace(1, s, max(d_n, 1), endpoint=False),
        np.full(s_n, s),
        np.linspace(s, 0, max(r_n, 1)),
    ])
    if len(env) < n:
        env = np.pad(env, (0, n - len(env)))
    return env[:n]


def exp_env(n, tau):
    return np.exp(-np.arange(n) / (tau * SR))


def bandpass(x, lo, hi, order=2):
    nyq = SR / 2
    b, a = signal.butter(order, [max(lo, 20) / nyq, min(hi, nyq - 100) / nyq], btype="band")
    return signal.lfilter(b, a, x)


def lowpass(x, cut, order=2):
    b, a = signal.butter(order, min(cut, SR / 2 - 100) / (SR / 2), btype="low")
    return signal.lfilter(b, a, x)


def highpass(x, cut, order=2):
    b, a = signal.butter(order, cut / (SR / 2), btype="high")
    return signal.lfilter(b, a, x)


def sweep_noise(sec, f0, f1, q=4.0, blocks=64):
    """Noise passed through a band-pass filter whose centre sweeps f0 -> f1."""
    x = noise(sec)
    n = len(x)
    out = np.zeros(n)
    edges = np.linspace(0, n, blocks + 1).astype(int)
    for i in range(blocks):
        s, e = edges[i], edges[i + 1]
        fc = f0 * (f1 / f0) ** (i / max(blocks - 1, 1))
        bw = fc / q
        pad = min(s, 2048)
        seg = bandpass(x[s - pad:e], fc - bw / 2, fc + bw / 2)
        out[s:e] = seg[pad:]
    return out


def chirp(sec, f0, f1, method="logarithmic"):
    t = t_axis(sec)
    return signal.chirp(t, f0=f0, f1=f1, t1=sec, method=method)


def ks_pluck(freq, sec, decay=0.996, bright=0.5):
    """Karplus-Strong plucked string (shamisen / koto like)."""
    n = int(sec * SR)
    period = max(2, int(SR / freq))
    buf = RNG.uniform(-1, 1, period)
    buf = lowpass(buf, 2000 + 8000 * bright, 1) if period > 16 else buf
    out = np.zeros(n)
    idx = 0
    buf = list(buf)
    for i in range(n):
        v = buf[idx]
        nxt = buf[(idx + 1) % period]
        buf[idx] = decay * 0.5 * (v + nxt)
        out[i] = v
        idx = (idx + 1) % period
    return out


def bell(freq, sec, partials=((1, 1.0), (2.76, 0.5), (5.4, 0.25), (8.93, 0.12)), tau=0.8):
    t = t_axis(sec)
    out = np.zeros_like(t)
    for ratio, amp in partials:
        out += amp * np.sin(2 * np.pi * freq * ratio * t) * np.exp(-t / (tau / ratio ** 0.5))
    return out


def taiko(sec=0.6, f0=110, f1=45):
    t = t_axis(sec)
    f = f1 + (f0 - f1) * np.exp(-t / 0.05)
    phase = 2 * np.pi * np.cumsum(f) / SR
    body = np.sin(phase) * np.exp(-t / 0.22)
    hit = lowpass(noise(sec), 1200) * np.exp(-t / 0.015) * 0.8
    return body + hit


def shime(sec=0.15):
    t = t_axis(sec)
    return (bandpass(noise(sec), 800, 3500) * np.exp(-t / 0.03) +
            0.5 * np.sin(2 * np.pi * 420 * t) * np.exp(-t / 0.04))


def mix_into(buf, sig, start, gain=1.0):
    s = int(start)
    if s >= len(buf):
        return
    e = min(len(buf), s + len(sig))
    buf[s:e] += sig[:e - s] * gain


def normalize(x, peak=0.89):
    m = np.max(np.abs(x)) + 1e-9
    return x / m * peak


def fade(x, fin=0.005, fout=0.02):
    n_in, n_out = int(fin * SR), int(fout * SR)
    x = x.copy()
    if n_in:
        x[:n_in] *= np.linspace(0, 1, n_in)
    if n_out:
        x[-n_out:] *= np.linspace(1, 0, n_out)
    return x


def write_ogg(rel, data, quality=4):
    path = os.path.join(OUT, rel + ".ogg")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    data = np.clip(data, -1, 1)
    pcm = (data * 32767).astype(np.int16)
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as tmp:
        wav_path = tmp.name
    with wave.open(wav_path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(pcm.tobytes())
    subprocess.run(["oggenc", "-Q", "-q", str(quality), "-o", path, wav_path], check=True)
    os.remove(wav_path)
    print(f"  wrote {os.path.relpath(path, ROOT)} ({len(data) / SR:.2f}s)")


# ----------------------------------------------------------------------------
# BGM : "神社と狐の守人" - Japanese-style battle theme (Miyako-bushi scale)
# ----------------------------------------------------------------------------
def make_bgm():
    bpm = 160
    beat = 60.0 / bpm
    bars = 48
    total = bars * 4 * beat
    n = int(total * SR)
    track = np.zeros(n + SR * 2)  # tail space (folded back for seamless loop)

    # Miyako-bushi on D : D Eb G A Bb
    scale = [0, 1, 5, 7, 8]
    root = 50  # D3

    def degree(d, octave=0):
        o, i = divmod(d, len(scale))
        return root + 12 * (o + octave) + scale[i]

    # cache plucks per midi note
    pluck_cache = {}

    def pluck(m, sec=0.9, bright=0.6):
        key = (m, sec, bright)
        if key not in pluck_cache:
            pluck_cache[key] = ks_pluck(midi_hz(m), sec, decay=0.995, bright=bright)
        return pluck_cache[key]

    taiko_lo = taiko(0.7, 120, 48)
    taiko_hi = taiko(0.35, 220, 110)
    shime_hit = shime()
    suzu = sum(bell(f, 1.2, tau=0.4) for f in (2637, 3136, 3520)) / 3

    # --- drums
    kit_a = [(0, taiko_lo, 1.0), (1.5, taiko_lo, 0.7), (2, taiko_hi, 0.7), (3, taiko_lo, 0.9), (3.5, taiko_hi, 0.6)]
    kit_b = [(0, taiko_lo, 1.0), (0.75, taiko_hi, 0.5), (1.5, taiko_lo, 0.8), (2, taiko_lo, 0.9),
             (2.5, taiko_hi, 0.6), (3, taiko_lo, 0.9), (3.25, taiko_hi, 0.5), (3.5, taiko_hi, 0.6), (3.75, taiko_hi, 0.7)]
    for bar in range(bars):
        t0 = bar * 4 * beat
        section = bar // 8
        pattern = kit_b if (bar % 4 == 3 or section >= 3) else kit_a
        if section == 0 and bar < 4:
            pattern = [(0, taiko_lo, 1.0), (2, taiko_lo, 0.8)]
        for pos, smp, g in pattern:
            mix_into(track, smp, (t0 + pos * beat) * SR, 0.55 * g)
        if section >= 1:
            for e in range(8):
                acc = 1.0 if e % 2 == 0 else 0.6
                mix_into(track, shime_hit, (t0 + e * beat / 2) * SR, 0.18 * acc)
        if bar % 8 == 0:
            mix_into(track, suzu, t0 * SR, 0.25)

    # --- bass ostinato (filtered saw)
    def saw_note(m, sec):
        t = t_axis(sec)
        f = midi_hz(m)
        s = signal.sawtooth(2 * np.pi * f * t) + 0.5 * signal.sawtooth(2 * np.pi * f * 1.005 * t)
        return lowpass(s, 700) * adsr(len(t), 0.005, 0.08, 0.5, 0.05)

    bass_pat = [0, 0, 7, 0, 8, 7, 5, 1]  # semitone offsets from D2
    bass_cache = {}
    prog = [0, 0, -2, -4, 0, 0, 1, -2]  # per-bar root movement (semitones)
    for bar in range(bars):
        if bar < 2:
            continue
        t0 = bar * 4 * beat
        shift = prog[bar % 8]
        for e, off in enumerate(bass_pat):
            m = 38 + off + shift
            if m not in bass_cache:
                bass_cache[m] = saw_note(m, beat / 2 * 0.95)
            mix_into(track, bass_cache[m], (t0 + e * beat / 2) * SR, 0.16)

    # --- drone pad
    pad_t = t_axis(total)
    pad = (np.sin(2 * np.pi * midi_hz(38) * pad_t) + 0.6 * np.sin(2 * np.pi * midi_hz(45) * pad_t)
           + 0.3 * np.sin(2 * np.pi * midi_hz(50) * pad_t * 1.002))
    pad *= 0.5 + 0.5 * np.sin(2 * np.pi * 0.125 * pad_t) ** 2
    track[:len(pad)] += lowpass(pad, 900) * 0.05

    # --- shamisen melody (deterministic motif-based generator)
    motifs = [
        [(4, 1), (3, 0.5), (2, 0.5), (3, 1), (1, 1)],
        [(0, 0.5), (1, 0.5), (2, 0.5), (4, 0.5), (5, 1), (4, 1)],
        [(7, 0.5), (6, 0.5), (5, 1), (4, 0.5), (3, 0.5), (2, 1)],
        [(2, 0.5), (2, 0.5), (4, 0.5), (3, 0.5), (1, 1), (0, 1)],
        [(5, 0.25), (6, 0.25), (7, 0.5), (6, 0.5), (5, 0.5), (4, 1), (3, 1)],
        [(0, 1.5), (1, 0.5), (2, 1), (-1, 1)],
    ]
    order = [0, 1, 0, 3, 2, 4, 2, 5]
    for bar in range(8, bars):
        section = bar // 8
        motif = motifs[order[(bar - 8) % len(order)]]
        if section == 4 and bar % 2:  # breakdown section: sparse
            continue
        pos = 0.0
        octave = 1 if section in (3, 5) else 0
        for d, length in motif:
            m = degree(d + 5, octave - 1)
            mix_into(track, pluck(m, 0.8, 0.7), (bar * 4 * beat + pos * beat) * SR, 0.32)
            if section >= 3:  # doubled an octave below for weight
                mix_into(track, pluck(m - 12, 0.8, 0.4), (bar * 4 * beat + pos * beat) * SR, 0.18)
            pos += length

    # --- koto arpeggios (16ths) in sections 2 & 5
    arp = [0, 2, 4, 5, 7, 5, 4, 2]
    for bar in range(16, bars):
        if bar // 8 not in (2, 5):
            continue
        t0 = bar * 4 * beat
        shift = prog[bar % 8]
        for i in range(16):
            m = degree(arp[i % 8] + 5) + shift
            mix_into(track, pluck(m, 0.5, 0.9), (t0 + i * beat / 4) * SR, 0.12)

    # --- shinobue (flute) lead in climax sections
    def flute(m, sec):
        t = t_axis(sec)
        f = midi_hz(m) * (1 + 0.006 * np.sin(2 * np.pi * 5.5 * t) * np.clip(t / 0.3, 0, 1))
        ph = 2 * np.pi * np.cumsum(f) / SR
        tone = np.sin(ph) + 0.25 * np.sin(2 * ph) + 0.1 * np.sin(3 * ph)
        breath = bandpass(noise(sec), midi_hz(m) * 1.5, midi_hz(m) * 4) * 0.15
        return (tone + breath) * adsr(len(t), 0.04, 0.1, 0.8, 0.08)

    flute_line = [(9, 2), (8, 1), (7, 1), (8, 2), (6, 2), (7, 1.5), (6, 0.5), (5, 1), (4, 1), (5, 4)]
    for start_bar in (24, 40, 44):
        pos = 0.0
        for d, length in flute_line:
            m = degree(d + 5, 0)
            mix_into(track, flute(m, length * beat * 0.95), (start_bar * 4 * beat + pos * beat) * SR, 0.14)
            pos += length

    # fold tail back to the start for seamless looping
    tail = track[n:]
    track = track[:n]
    track[:len(tail)] += tail
    track = highpass(track, 30)
    track = np.tanh(track * 1.3) / np.tanh(1.3)
    return normalize(fade(track, 0.002, 0.002), 0.85)


# ----------------------------------------------------------------------------
# Sound effects
# ----------------------------------------------------------------------------
def sfx_melee_swing():
    sec = 0.45
    t = t_axis(sec)
    w = sweep_noise(sec, 600, 3500, q=2.5) * np.sin(np.pi * np.clip(t / sec, 0, 1)) ** 2
    ring = bell(1800, sec, tau=0.15) * 0.3
    return normalize(fade(w + ring * (t > 0.2)))


def sfx_bow_draw():
    sec = 0.9
    t = t_axis(sec)
    creak = np.zeros_like(t)
    for k in range(18):
        start = k * sec / 18 * SR
        click = bandpass(noise(0.03), 300 + 30 * k, 1500 + 60 * k) * exp_env(int(0.03 * SR), 0.008)
        mix_into(creak, click, start, 0.6 + 0.4 * k / 18)
    tension = chirp(sec, 120, 260) * 0.15 * (t / sec)
    return normalize(fade(creak + tension))


def sfx_bow_shoot():
    sec = 0.7
    t = t_axis(sec)
    twang = ks_pluck(110, sec, decay=0.993, bright=0.9) * 0.8
    whoosh = sweep_noise(sec, 4000, 500, q=2) * np.exp(-t / 0.2)
    sparkle = bell(2400, sec, tau=0.2) * 0.25
    return normalize(fade(twang + whoosh + sparkle))


def sfx_foxfire_rain():
    sec = 2.2
    t = t_axis(sec)
    rise = sweep_noise(sec, 200, 2500, q=3) * np.clip(t / 1.5, 0, 1)
    crackle = np.zeros_like(t)
    for _ in range(140):
        pos = RNG.uniform(0, sec - 0.02)
        c = highpass(noise(0.01), 2000) * exp_env(int(0.01 * SR), 0.002)
        mix_into(crackle, c, pos * SR, RNG.uniform(0.2, 0.7))
    mystic = sum(bell(f, sec, tau=1.0) for f in (659, 988, 1319)) * 0.2
    return normalize(fade(rise + crackle * 0.6 + mystic, 0.01, 0.2))


def sfx_foxfire_impact():
    sec = 0.6
    t = t_axis(sec)
    thump = taiko(sec, 200, 60) * 0.6
    fizz = highpass(noise(sec), 1500) * np.exp(-t / 0.12) * 0.5
    return normalize(fade(thump + fizz))


def sfx_global_charge():
    sec = 3.0
    t = t_axis(sec)
    f = 110 * (8 ** (t / sec))
    ph = 2 * np.pi * np.cumsum(f) / SR
    tone = (np.sin(ph) + 0.5 * np.sin(1.5 * ph) + 0.3 * np.sin(2 * ph)) * (t / sec) ** 1.5
    shimmer = np.zeros_like(t)
    for k in range(30):
        pos = k * sec / 30
        fr = 1200 + 2400 * (k / 30) + RNG.uniform(-80, 80)
        mix_into(shimmer, bell(fr, 0.6, tau=0.25), pos * SR, 0.15 + 0.25 * k / 30)
    wind = sweep_noise(sec, 150, 1800, q=1.5) * (t / sec) * 0.6
    return normalize(fade(tone * 0.5 + shimmer + wind, 0.05, 0.03))


def sfx_global_release():
    sec = 3.5
    t = t_axis(sec)
    boom = taiko(sec, 90, 28) * 1.2
    rumble = lowpass(noise(sec), 300) * np.exp(-t / 1.0) * 1.5
    gong = bell(98, sec, partials=((1, 1), (2.0, 0.6), (2.92, 0.5), (4.1, 0.3), (5.6, 0.2)), tau=2.5) * 0.7
    hiss = highpass(noise(sec), 3000) * np.exp(-t / 0.4) * 0.3
    return normalize(np.tanh(1.5 * fade(boom + rumble + gong + hiss, 0.001, 0.3)))


def sfx_teleport():
    sec = 0.8
    t = t_axis(sec)
    sweep = chirp(sec, 2000, 300) * np.exp(-t / 0.3) * 0.5
    sparkle = np.zeros_like(t)
    for k in range(12):
        mix_into(sparkle, bell(3000 - k * 150, 0.4, tau=0.1), k * 0.03 * SR, 0.3)
    air = sweep_noise(sec, 3000, 400, q=2) * np.exp(-t / 0.25) * 0.6
    return normalize(fade(sweep + sparkle + air))


def sfx_backstep():
    sec = 0.35
    t = t_axis(sec)
    w = sweep_noise(sec, 2000, 400, q=2) * np.sin(np.pi * t / sec) ** 2
    step = lowpass(noise(0.05), 400) * exp_env(int(0.05 * SR), 0.01)
    out = w.copy()
    mix_into(out, step, 0, 0.8)
    return normalize(fade(out))


def sfx_summon():
    sec = 4.0
    t = t_axis(sec)
    gong = bell(73.4, sec, partials=((1, 1), (2.0, 0.7), (3.01, 0.4), (4.2, 0.3), (5.4, 0.2)), tau=3.0)
    suzu = np.zeros_like(t)
    for k in range(24):
        pos = 0.5 + k * 0.06
        mix_into(suzu, bell(RNG.choice([2637, 3136, 3520, 3951]), 0.8, tau=0.3), pos * SR, 0.18)
    drum = np.zeros_like(t)
    for pos in (0.0, 0.35, 0.7):
        mix_into(drum, taiko(0.8, 110, 45), pos * SR, 0.7)
    choir = sum(np.sin(2 * np.pi * midi_hz(m) * t) for m in (50, 57, 62, 63)) * np.clip((t - 1) / 1.5, 0, 1) * 0.08
    return normalize(fade(gong * 0.8 + suzu + drum + choir, 0.001, 0.5))


def sfx_phase_change():
    sec = 3.0
    t = t_axis(sec)
    gong = bell(65.4, sec, partials=((1, 1), (2.0, 0.7), (2.76, 0.5), (5.4, 0.3)), tau=2.2)
    roar = sweep_noise(sec, 300, 900, q=1.2) * np.exp(-t / 0.8) * 0.6
    flame = highpass(noise(sec), 2500) * np.exp(-t / 0.6) * 0.25
    return normalize(np.tanh(1.3 * fade(gong + roar + flame, 0.001, 0.3)))


def fox_voice(sec, f_start, f_peak, f_end, rough=0.2):
    """Fox-like yelp: formant-ish harmonic tone with pitch contour."""
    t = t_axis(sec)
    x = np.clip(t / sec, 0, 1)
    f = np.where(x < 0.3, f_start + (f_peak - f_start) * (x / 0.3), f_peak + (f_end - f_peak) * ((x - 0.3) / 0.7))
    ph = 2 * np.pi * np.cumsum(f) / SR
    tone = sum((1.0 / k) * np.sin(k * ph) for k in range(1, 8))
    tone = bandpass(tone, 500, 3500) + rough * bandpass(noise(sec), 1000, 4000)
    return tone * adsr(len(t), 0.01, 0.05, 0.8, sec * 0.4)


def sfx_hurt():
    return normalize(fade(fox_voice(0.32, 700, 1100, 500, 0.3)))


def sfx_death():
    sec = 2.5
    out = np.zeros(int(sec * SR))
    mix_into(out, fox_voice(0.9, 900, 1200, 300, 0.25), 0, 1.0)
    mix_into(out, sum(bell(f, 2.0, tau=0.9) for f in (1319, 1568, 1976)) * 0.25, 0.6 * SR, 1.0)
    return normalize(fade(out, 0.005, 0.3))


def sfx_ambient():
    sec = 1.2
    out = np.zeros(int(sec * SR))
    for i, pos in enumerate((0.0, 0.18, 0.34)):
        mix_into(out, fox_voice(0.16, 900 + 80 * i, 1300 + 60 * i, 1000, 0.15), pos * SR, 0.7)
    mix_into(out, bell(2637, 0.8, tau=0.3) * 0.3, 0.5 * SR, 1.0)
    return normalize(fade(out))


def sfx_moonlight_slash():
    sec = 0.65
    t = t_axis(sec)
    slash = sweep_noise(sec, 3200, 750, q=3.2) * np.exp(-t / 0.22)
    blade = bell(1480, sec, partials=((1, 1.0), (1.5, 0.6), (2.4, 0.35)), tau=0.25) * 0.45
    wave_hum = chirp(sec, 520, 190) * np.exp(-t / 0.32) * 0.3
    return normalize(fade(slash + blade + wave_hum))


def sfx_sake_detonate():
    sec = 1.3
    t = t_axis(sec)
    plunge = bell(1120, 0.4, tau=0.08)
    out = np.zeros_like(t)
    mix_into(out, plunge, 0, 0.5)
    boom = taiko(sec, 135, 38) * 1.1
    pillar = sweep_noise(sec, 250, 2600, q=2.0) * np.exp(-t / 0.55) * 0.85
    chime = sum(bell(f, sec, tau=0.6) for f in (587.3, 880.0, 1174.7)) * 0.18
    return normalize(np.tanh(1.35 * fade(out + boom + pillar + chime, 0.002, 0.18)))


def sfx_torii_laser():
    sec = 1.5
    t = t_axis(sec)
    beam = (np.sin(2 * np.pi * 220 * t + 6 * np.sin(2 * np.pi * 28 * t))
            + 0.6 * signal.sawtooth(2 * np.pi * 440 * t)) * adsr(len(t), 0.02, 0.12, 0.65, 0.25) * 0.45
    sear = bandpass(noise(sec), 1200, 5200) * adsr(len(t), 0.01, 0.1, 0.55, 0.25) * 0.55
    bell_hit = bell(1760, sec, tau=0.35) * 0.3
    return normalize(fade(beam + sear + bell_hit, 0.004, 0.15))


def sfx_stun_hit():
    sec = 0.75
    t = t_axis(sec)
    shock = taiko(sec, 180, 55) * 0.7
    ring = (bell(2093, sec, tau=0.45) + 0.7 * bell(2637, sec, tau=0.4) + 0.5 * bell(3136, sec, tau=0.35)) * 0.35
    zap = highpass(noise(0.18), 2600) * exp_env(int(0.18 * SR), 0.035)
    out = shock + ring
    mix_into(out, zap, 0, 0.65)
    return normalize(fade(out))


def main():
    print("Generating Shuko Boss sounds ->", os.path.relpath(OUT, ROOT))
    effects = {
        "shuko/melee_swing": sfx_melee_swing,
        "shuko/bow_draw": sfx_bow_draw,
        "shuko/bow_shoot": sfx_bow_shoot,
        "shuko/foxfire_rain": sfx_foxfire_rain,
        "shuko/foxfire_impact": sfx_foxfire_impact,
        "shuko/global_charge": sfx_global_charge,
        "shuko/global_release": sfx_global_release,
        "shuko/teleport": sfx_teleport,
        "shuko/backstep": sfx_backstep,
        "shuko/summon": sfx_summon,
        "shuko/phase_change": sfx_phase_change,
        "shuko/hurt": sfx_hurt,
        "shuko/death": sfx_death,
        "shuko/ambient": sfx_ambient,
        "shuko/moonlight_slash": sfx_moonlight_slash,
        "shuko/sake_detonate": sfx_sake_detonate,
        "shuko/torii_laser": sfx_torii_laser,
        "shuko/stun_hit": sfx_stun_hit,
    }
    for name, fn in effects.items():
        write_ogg(name, fn())
    if not os.path.isfile(os.path.join(OUT, "music", "shuko_battle.ogg")):
        write_ogg("music/shuko_battle", make_bgm(), quality=3)


if __name__ == "__main__":
    main()
