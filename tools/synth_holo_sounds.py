"""Synthesizes the holo cube's sounds: soft air, small digital grains, a low hum and one round tone. No melodies or chords:
every tone has the same pitch (and the hum is the same note, lower).

Usage: python tools/synth_holo_sounds.py <mod sounds dir> [out dir]   (needs numpy, soundfile and ffmpeg with libvorbis)
Each sound has its own random seed, so changing one never changes another. field_pass is only read: the others are made
about as loud as it."""
import os
import subprocess
import sys

import numpy as np
import soundfile as sf

SR = 44100
MOD = sys.argv[1]
OUT = sys.argv[2] if len(sys.argv) > 2 else MOD
HUM = 110.0
TONE = HUM * 6
# How long the simulation's sounds are (s). It takes longer to grow (4.8 s; smaller and picked up cubes take less), so they
# start firmly and flow away while it moves: a sound for its end would come at the wrong moment.
WAVE = 3.2
rng = np.random.default_rng(0)


def t(d):
    return np.arange(int(d * SR)) / SR


def join(*parts):
    """Parts as (sound, when, gain)."""
    out = np.zeros(max(int(at * SR) + len(s) for s, at, _ in parts))
    for s, at, gain in parts:
        i = int(at * SR)
        out[i:i + len(s)] += s * gain
    return out


def curve(n, *points):
    """A smooth line through (where 0..1, value) points."""
    x = np.linspace(0, 1, n)
    out = np.full(n, float(points[-1][1]))
    for (x0, y0), (x1, y1) in zip(points, points[1:]):
        part = (x >= x0) & (x <= x1)
        s = (x[part] - x0) / (x1 - x0)
        out[part] = y0 + (y1 - y0) * s * s * (3 - 2 * s)
    return out


def air(d, start, end, width=0.8):
    """Soft noise around a frequency that moves from start to end; width in octaves. It never sings."""
    n = int(d * SR)
    size, hop = 2048, 512
    x = rng.standard_normal(n + 2 * size)
    out = np.zeros(len(x))
    window = np.sqrt(np.hanning(size + 1)[:size])
    octave = np.log2(np.maximum(np.fft.rfftfreq(size, 1 / SR), 20.0))
    for i in range(0, len(x) - size, hop):
        p = np.clip((i + size / 2 - size) / n, 0, 1)
        centre = np.log2(start) + (np.log2(end) - np.log2(start)) * p
        spec = np.fft.rfft(x[i:i + size] * window)
        out[i:i + size] += np.fft.irfft(spec * np.exp(-((octave - centre) / width) ** 2), size) * window
    out = out[size:size + n]
    power = np.sqrt(np.convolve(out ** 2, np.hanning(4096) / np.hanning(4096).sum(), 'same'))
    return out / (power + 1e-6) * 0.2


def grains(d, low, high, count, level):
    """Little digital ticks, spread at random in one band, as loud as level (a curve over d)."""
    out = np.zeros(int((d + 0.03) * SR))
    for _ in range(count):
        at = int(rng.random() * d * SR)
        n = int(rng.uniform(0.004, 0.014) * SR)
        g = np.sin(2 * np.pi * rng.uniform(low, high) * np.arange(n) / SR) * np.hanning(n) * (1 + 0.5 * rng.standard_normal(n))
        out[at:at + n] += g * rng.uniform(0.3, 1) * level[min(at, len(level) - 1)] * 0.5
    return out


def hum(d, level):
    """The low hum, with enough overtones for small speakers."""
    x = t(d)
    s = sum(a * np.sin(2 * np.pi * HUM * k * x + k) for k, a in ((1, 1.0), (2, 0.6), (3, 0.35), (4, 0.2), (5, 0.08)))
    return s * (1 + 0.15 * np.sin(2 * np.pi * 6 * x)) * level * 0.3


def tone(d, tau, attack=0.006):
    """The one round tone."""
    x = t(d)
    s = np.sin(2 * np.pi * TONE * x) + 0.22 * np.sin(2 * np.pi * TONE * 2 * x) * np.exp(-x / (tau * 0.5))
    return s * np.exp(-x / tau) * np.minimum(1, x / attack) * np.minimum(1, (d - x) / 0.02) * 0.4


def click(size=1.0):
    """A small mechanical click; a bigger one is lower."""
    x = t(0.03 * size)
    body = np.sin(2 * np.pi * 1500 / size * x) * np.exp(-x / (0.004 * size))
    snap = np.convolve(rng.standard_normal(len(x)), np.hanning(int(9 * size)) / 4, 'same') * np.exp(-x / (0.003 * size))
    return (body * 0.35 + snap * 0.5) * np.minimum(1, x / 0.0005)


def thump(d=0.3):
    """A soft, low landing. Its pitch only drops in the first few ms, like anything that is hit."""
    x = t(d)
    f = 85 + 110 * np.exp(-x / 0.018)
    return np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-x / 0.07) * np.minimum(1, x / 0.003) * np.minimum(1, (d - x) / 0.03)


# ---- The scan: five seconds, with a pulse every second (see HoloCubeEntity.SWEEP_TICKS) ----

def scan_start():
    """Clicks on and powers up; the tone says it has begun. Done before the first pulse, a second in."""
    d = 0.62
    n = int(d * SR)
    return join((click(1.3), 0, 0.7),
                (air(d, 500, 2600) * curve(n, (0, 0), (0.8, 1), (1, 0)), 0.04, 0.75),
                (hum(d, curve(n, (0, 0), (0.75, 1), (1, 0))), 0.04, 0.7),
                (grains(d, 2400, 4800, 110, curve(n, (0, 0), (0.85, 1), (1, 0.2))), 0.04, 0.7),
                (tone(0.4, 0.11), 0.6, 0.75))


def scan_sweep():
    """One pulse: the tone, with the air and the pixels passing by after it."""
    d = 0.7
    n = int(d * SR)
    return join((tone(0.42, 0.1, 0.012), 0, 0.5),
                (air(d, 1300, 2600) * curve(n, (0, 0), (0.35, 1), (1, 0)), 0.02, 0.7),
                (grains(d, 2400, 5200, 130, curve(n, (0, 0), (0.4, 1), (1, 0))), 0.05, 0.9))


def scan_complete():
    """The pixels fall into place, a click, and the tone twice (the second one rings on a little)."""
    d = 0.3
    n = int(d * SR)
    return join((grains(d, 2400, 5200, 90, curve(n, (0, 0.2), (0.7, 1), (1, 0))), 0, 0.8),
                (air(d, 2600, 1200) * curve(n, (0, 0), (0.6, 1), (1, 0)), 0, 0.5),
                (click(1.5), 0.27, 0.8), (thump(), 0.27, 0.35),
                (tone(0.16, 0.07), 0.3, 0.7), (tone(0.7, 0.2), 0.46, 0.8))


# ---- The simulation ----

def sim_open():
    """Clicks on with a soft thump, opens up wide, and flows away while the bubble grows on."""
    n = int(WAVE * SR)
    return join((click(1.5), 0, 0.8), (thump(0.4), 0.01, 0.8), (tone(0.6, 0.15, 0.015), 0.04, 0.4),
                (air(WAVE, 400, 2600, 1.0) * curve(n, (0, 0), (0.28, 1), (0.5, 0.85), (1, 0)), 0.02, 0.8),
                (hum(WAVE, curve(n, (0, 0), (0.22, 1), (0.5, 0.8), (1, 0))), 0.02, 0.75),
                (grains(WAVE, 2200, 5000, 560, curve(n, (0, 0.1), (0.35, 1), (1, 0))), 0.02, 0.75))


def sim_close():
    """The other way around: it lets go, and closes in, lower and lower, until it is gone."""
    n = int(WAVE * SR)
    return join((click(1.2), 0, 0.8), (tone(0.3, 0.08, 0.01), 0.02, 0.35),
                (air(WAVE, 2600, 350, 1.0) * curve(n, (0, 0), (0.2, 1), (0.5, 0.8), (1, 0)), 0.02, 0.8),
                (hum(WAVE, curve(n, (0, 0), (0.08, 0.9), (0.5, 0.7), (0.9, 0), (1, 0))), 0.02, 0.75),
                (grains(WAVE, 2200, 5000, 480, curve(n, (0, 0.3), (0.15, 1), (1, 0))), 0.02, 0.75))


# ---- Writing them ----

def room(x):
    """A small soft room, so it is not bone dry but does not ring on either."""
    n = int(0.35 * SR)
    ir = np.convolve(rng.standard_normal(n), np.hanning(12), 'same') * np.exp(-np.arange(n) / SR / 0.07)
    ir[:int(0.004 * SR)] = 0
    ir /= np.sqrt(np.sum(ir ** 2))
    m = len(x) + n
    return np.pad(x, (0, n)) + np.fft.irfft(np.fft.rfft(x, m) * np.fft.rfft(ir, m), m) * 0.2


def loudest(x, w=int(0.1 * SR)):
    """Its loudest 0.1 s; the deep sounds, which small speakers leave out, count less."""
    f = np.maximum(np.fft.rfftfreq(len(x), 1 / SR), 1.0)
    y = np.fft.irfft(np.fft.rfft(x) / np.sqrt(1 + (300 / f) ** 6), len(x))
    return np.sqrt(np.convolve(y ** 2, np.ones(w) / w, 'valid').max())


def read(name):
    raw = subprocess.check_output(['ffmpeg', '-v', 'error', '-i', os.path.join(MOD, name + '.ogg'), '-f', 'f32le', '-ac', '1',
                                   '-ar', str(SR), '-'], stdin=subprocess.DEVNULL)
    return np.frombuffer(raw, dtype=np.float32).astype(float)


def write(name, x, loudness):
    x = room(x)
    x = x[:np.where(np.abs(x) > np.abs(x).max() * 0.003)[0][-1] + 1]
    fade = int(0.03 * SR)
    x[-fade:] *= np.linspace(1, 0, fade)
    x = x / loudest(x) * loudness
    peak = np.abs(x).max()
    over = np.abs(x) > 0.6  # rounds off only the highest peaks, at most up to 0.85
    x[over] = np.sign(x[over]) * (0.6 + 0.25 * np.tanh((np.abs(x[over]) - 0.6) / 0.25))
    x = np.pad(x, (120, 0))  # a few ms of silence, so a click starts cleanly
    wav, ogg = (os.path.join(OUT, name + end) for end in ('.wav', '.ogg'))
    sf.write(wav, x.astype(np.float32), SR, subtype='FLOAT')
    subprocess.check_call(['ffmpeg', '-y', '-v', 'error', '-i', wav, '-ac', '1', '-c:a', 'libvorbis', '-q:a', '6',
                           '-map_metadata', '-1', ogg], stdin=subprocess.DEVNULL)
    os.remove(wav)
    print('%-14s %.2f s  peak before rounding off %.2f, rounded off %d samples' % (name, len(x) / SR, peak, over.sum()))


os.makedirs(OUT, exist_ok=True)
reference = loudest(read('field_pass'))
for seed, sound in enumerate((scan_start, scan_sweep, scan_complete, sim_open, sim_close)):
    rng = np.random.default_rng(200 + seed)
    write(sound.__name__, sound(), reference)
