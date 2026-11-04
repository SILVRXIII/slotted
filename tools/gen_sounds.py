#!/usr/bin/env python3
"""Synthesises the UI sounds (res/raw/*.wav). usage: gen_sounds.py <res/raw dir>"""
import sys, wave
import numpy as np
SR = 44100

def env(n, a=0.004, r=0.6):
    t = np.arange(n) / SR
    e = np.minimum(t / a, 1) * np.exp(-t / (r * n / SR / 3))
    return e

def tone(f, dur, vol=0.3, harm=(1, .3, .1)):
    t = np.arange(int(SR * dur)) / SR
    s = sum(h * np.sin(2 * np.pi * f * (k + 1) * t) for k, h in enumerate(harm))
    return vol * s * env(len(t))

def save(name, s):
    s = np.clip(s, -1, 1)
    with wave.open(f"{sys.argv[1]}/{name}.wav", "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes((s * 32000).astype(np.int16).tobytes())

def cat(*parts):
    return np.concatenate(parts)

rng = np.random.default_rng(7)
save("ui_move", tone(1480, 0.045, 0.18, (1, .15)))
save("ui_select", cat(tone(988, 0.06, 0.22), tone(1480, 0.11, 0.22)))
save("ui_back", cat(tone(784, 0.05, 0.2), tone(523, 0.09, 0.2)))
arp = [np.pad(tone(f, 0.25, 0.12), (int(i * 0.035 * SR), int(0.4 * SR)))[:int(0.4 * SR)]
       for i, f in enumerate([523, 659, 784, 1047])]
save("ui_open", np.sum(arp, axis=0))
# cartridge insert: plastic slide (filtered noise) + low thunk + click
n = int(0.18 * SR)
slide = rng.normal(0, 1, n); slide = np.convolve(slide, np.ones(30) / 30, "same") * np.linspace(0.05, 0.4, n)
thunk = tone(95, 0.16, 0.7, (1, .5, .2))
click = tone(2400, 0.02, 0.25, (1,))
save("ui_insert", cat(slide, thunk + np.pad(click, (0, len(thunk) - len(click))), np.zeros(int(0.05 * SR))))
print("ok")
