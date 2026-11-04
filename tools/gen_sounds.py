#!/usr/bin/env python3
"""
Synthesises Slotted's UI sounds and its background music (all original, generated from scratch).

  ui_move    - soft bubble "blip"
  ui_select  - two-note marimba chime
  ui_back    - gentle descending boop
  ui_open    - sparkly bell arpeggio
  ui_insert  - launch: rising whoosh + happy chime
  bgm        - ~40 s seamless loop: warm pad, plucked bass, music-box melody, soft brushes (96 BPM)

usage: python3 gen_sounds.py <res/raw dir>
"""
import sys, wave
import numpy as np

SR = 44100
rng = np.random.default_rng(7)


def t_of(dur):
    return np.arange(int(SR * dur)) / SR


def env(n, attack=0.004, decay=0.15):
    t = np.arange(n) / SR
    return np.minimum(t / attack, 1.0) * np.exp(-t / decay)


def save(path, s, rate=SR):
    s = np.clip(s, -1, 1)
    with wave.open(path, "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(rate)
        w.writeframes((s * 32000).astype(np.int16).tobytes())


def midi(n):
    return 440.0 * 2 ** ((n - 69) / 12)

# ------------------------------------------------------------------ instruments

def marimba(f, dur=0.35, vol=0.3):
    t = t_of(dur)
    s = np.sin(2 * np.pi * f * t) + 0.25 * np.sin(2 * np.pi * f * 4 * t) * np.exp(-t / 0.03)
    return vol * s * env(len(t), 0.002, dur / 3.5)


def bell(f, dur=1.2, vol=0.25):
    t = t_of(dur)
    s = (np.sin(2 * np.pi * f * t) + 0.45 * np.sin(2 * np.pi * f * 2.0 * t) * np.exp(-t / 0.25)
         + 0.2 * np.sin(2 * np.pi * f * 3.01 * t) * np.exp(-t / 0.12))
    return vol * s * env(len(t), 0.003, dur / 4)


def pluck_bass(f, dur=0.5, vol=0.35):
    t = t_of(dur)
    s = np.sin(2 * np.pi * f * t) + 0.3 * np.sin(2 * np.pi * f * 2 * t) * np.exp(-t / 0.08)
    return vol * s * env(len(t), 0.005, 0.18)


def pad(freqs, dur, vol=0.07):
    t = t_of(dur)
    s = np.zeros_like(t)
    for f in freqs:
        for det in (-0.003, 0.0, 0.003):
            ph = rng.uniform(0, 6.28)
            s += np.sin(2 * np.pi * f * (1 + det) * t + ph) + 0.2 * np.sin(2 * np.pi * f * 2 * (1 + det) * t + ph)
    a = np.minimum(t / 0.5, 1.0) * np.minimum((dur - t) / 0.5, 1.0)
    return vol * s * np.clip(a, 0, 1) / len(freqs)


def brush(dur=0.08, vol=0.05):
    n = int(SR * dur)
    noise = rng.normal(0, 1, n)
    noise = noise - np.convolve(noise, np.ones(4) / 4, "same")  # high-pass-ish
    return vol * noise * env(n, 0.001, 0.025)


def soft_kick(vol=0.25):
    t = t_of(0.25)
    f = 110 * np.exp(-t / 0.05) + 45
    return vol * np.sin(2 * np.pi * np.cumsum(f) / SR) * env(len(t), 0.002, 0.09)


def place(buf, s, at):
    i = int(at * SR)
    end = min(len(buf), i + len(s))
    buf[i:end] += s[: end - i]
    # wrap anything past the end to the start so the loop is seamless
    if i + len(s) > len(buf):
        rest = s[end - i:]
        buf[: len(rest)] += rest

# ------------------------------------------------------------------ UI sounds

def ui_sounds(out):
    # bubble blip: quick upward pitch sweep
    t = t_of(0.07)
    f = 700 + 900 * (t / 0.07) ** 0.6
    save(f"{out}/ui_move.wav", 0.22 * np.sin(2 * np.pi * np.cumsum(f) / SR) * env(len(t), 0.002, 0.03))

    sel = np.zeros(int(SR * 0.45))
    place(sel, marimba(midi(79), 0.3), 0.0)
    place(sel, marimba(midi(84), 0.35), 0.07)
    save(f"{out}/ui_select.wav", sel)

    back = np.zeros(int(SR * 0.35))
    t = t_of(0.18)
    f = 620 - 260 * (t / 0.18)
    place(back, 0.22 * np.sin(2 * np.pi * np.cumsum(f) / SR) * env(len(t), 0.003, 0.08), 0.0)
    place(back, marimba(midi(67), 0.2, 0.18), 0.09)
    save(f"{out}/ui_back.wav", back)

    op = np.zeros(int(SR * 0.9))
    for i, n in enumerate([72, 76, 79, 84, 88]):
        place(op, bell(midi(n), 0.6, 0.12), i * 0.045)
    save(f"{out}/ui_open.wav", op)

    ins = np.zeros(int(SR * 0.9))
    t = t_of(0.35)
    f = 300 + 1400 * (t / 0.35) ** 2
    whoosh = rng.normal(0, 1, len(t)); whoosh = np.convolve(whoosh, np.ones(12) / 12, "same")
    place(ins, 0.08 * whoosh * np.linspace(0.2, 1, len(t)) + 0.12 * np.sin(2 * np.pi * np.cumsum(f) / SR) * np.linspace(0, 1, len(t)), 0)
    for i, n in enumerate([84, 88, 91]):
        place(ins, bell(midi(n), 0.5, 0.14), 0.33 + i * 0.06)
    save(f"{out}/ui_insert.wav", ins)

# ------------------------------------------------------------------ background music

def bgm(out):
    bpm = 96
    beat = 60 / bpm
    bars = 16
    total = bars * 4 * beat
    buf = np.zeros(int(SR * total))

    # warm I-vi-IV-V style progression in F major, with a lift in the second half
    chords = [
        (53, [65, 69, 72]), (50, [62, 65, 69]), (46, [62, 65, 70]), (48, [64, 67, 72]),
        (53, [65, 69, 72]), (50, [62, 65, 69]), (46, [62, 65, 70]), (48, [64, 67, 70]),
        (46, [62, 65, 69]), (48, [64, 67, 72]), (45, [60, 64, 69]), (50, [62, 65, 69]),
        (46, [62, 65, 70]), (48, [64, 67, 72]), (53, [65, 69, 72]), (48, [64, 67, 70]),
    ]
    scale = [65, 67, 69, 72, 74, 77, 79, 81]  # F major pentatonic-ish, music-box register
    mel_rng = np.random.default_rng(2026)
    prev = 3

    for bar, (bass, ch) in enumerate(chords):
        t0 = bar * 4 * beat
        place(buf, pad([midi(n) for n in ch], 4 * beat + 0.4), t0)
        # bass: root on 1, fifth on the "and" of 2, root on 4
        place(buf, pluck_bass(midi(bass - 12)), t0)
        place(buf, pluck_bass(midi(bass - 5), 0.4, 0.22), t0 + 1.5 * beat)
        place(buf, pluck_bass(midi(bass - 12), 0.4, 0.25), t0 + 3 * beat)
        # brushes and a soft kick
        for k in range(8):
            place(buf, brush(vol=0.045 if k % 2 else 0.03), t0 + k * beat / 2)
        place(buf, soft_kick(0.18), t0)
        place(buf, soft_kick(0.12), t0 + 2 * beat)
        # music-box melody: stepwise wandering, favouring chord tones on strong beats
        rhythm = [(0, 1), (1, 0.5), (1.5, 0.5), (2, 1), (3, 1)] if bar % 2 == 0 else [(0, 1.5), (1.5, 0.5), (2, 2)]
        if bar in (7, 15):
            rhythm = [(0, 2), (2, 2)]
        for pos, dur in rhythm:
            step = mel_rng.choice([-2, -1, -1, 0, 1, 1, 2])
            prev = int(np.clip(prev + step, 0, len(scale) - 1))
            note = scale[prev]
            if pos in (0, 2):  # snap to nearest chord tone (an octave up)
                tones = [n + 12 for n in ch]
                note = min(tones, key=lambda x: abs(x - note))
                prev = int(np.argmin([abs(s - note) for s in scale]))
            place(buf, bell(midi(note), min(dur * beat * 2.2, 1.6), 0.11), t0 + pos * beat)
            place(buf, bell(midi(note + 12), 0.4, 0.02), t0 + pos * beat + 0.01)  # sparkle

    # gentle "room": a couple of quiet echoes
    for delay, g in ((0.37, 0.22), (0.74, 0.1)):
        shifted = np.roll(buf, int(delay * SR))
        buf = buf + g * shifted
    buf = np.tanh(buf * 1.2) / np.tanh(1.2)
    buf *= 0.55 / np.max(np.abs(buf))
    # 22.05 kHz mono keeps the file small; it's quiet background music
    save(f"{out}/bgm.wav", buf[::2], SR // 2)


if __name__ == "__main__":
    ui_sounds(sys.argv[1])
    bgm(sys.argv[1])
    print("ok")
