"""Procedurally compose original game music and synthesize sound effects."""
from pathlib import Path
import subprocess
import numpy as np

output = Path(__file__).resolve().parents[1] / "app/src/main/assets/audio"
output.mkdir(parents=True, exist_ok=True)
rate = 24000
rng = np.random.default_rng(24219)
tau = 2 * np.pi

def encode(name, samples):
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "s16le", "-ar", str(rate), "-ac", "1",
                    "-i", "-", "-c:a", "libvorbis", "-q:a", "3", str(output / (name + ".ogg"))],
                   input=(np.clip(samples, -1, 1) * 32767).astype("<i2").tobytes(), check=True)

effects = {
    "fire": (.15, 1000, 245, .16), "missile": (.61, 410, 95, .53),
    "shield": (.55, 180, 730, .05), "hit": (.19, 185, 70, .49),
    "explode": (.71, 97, 29, .64), "power": (.40, 360, 900, .04),
    "clear": (1.2, 380, 550, .02), "failed": (.95, 405, 123, .13),
    "boss": (1.59, 115, 165, .12), "button": (.22, 480, 192, .19),
}

for name, (length, start, end, noise) in effects.items():
    t = np.arange(round(length * rate)) / rate
    phase = tau * (start * t + (end - start) * t**2 / (2 * length))
    tone = .58 * np.sin(phase) + .22 * np.sin(phase * 1.51) + .08 * np.sin(phase * 3)
    air = rng.uniform(-1, 1, len(t))
    if name in ("clear", "power"):
        tone += .28 * np.sin(tau * (start * 1.5 + (t > length / 3) * 96) * t)
    if name == "boss":
        tone *= .65 + .35 * np.cos(tau * 5 * t)
    envelope = np.minimum(t / .012, 1) * (1 - t / length)**1.6
    encode(name, (tone * (1 - noise) + air * noise) * envelope)

def music(name, bpm, roots, pattern):
    beat = 60 / bpm
    length = round(beat * 32 * rate)
    mix = np.zeros(length)
    def voice(start, duration, pitch, amplitude, color):
        t = np.arange(round(duration * rate)) / rate
        f = 440 * 2**((pitch - 69) / 12)
        env = np.minimum(1, t / .035) * np.maximum(0, 1 - t / duration)**.75
        sample = (np.sin(tau * f * t) + color * np.sin(tau * f * 2.002 * t)) * amplitude * env
        np.add.at(mix, (np.arange(len(t)) + round(start * rate)) % length, sample)
    for bars in range(8):
        root = roots[bars % len(roots)]
        for note in (root, root + 12, root + 19, root + 24 + (3 if bars % 4 == 0 else 2)):
            voice(bars * 4 * beat, beat * 4.4, note, .044, .22)
        for step, interval in enumerate(pattern):
            voice((bars * 4 + step * .5) * beat, beat * .87, root + interval + 12, .065, .3)
        for kick in range(4):
            t = np.arange(round(rate * .13)) / rate
            drum = np.sin(tau * (83 * t - 240 * t**2)) * np.exp(-30 * t) * .095
            np.add.at(mix, (round((bars * 4 + kick) * beat * rate) + np.arange(len(t))) % length, drum)
    encode(name, mix)

music("menu", 87, [38, 34, 41, 36], [0, 7, 14, 12, 7, 12, 14, 7])
music("battle", 116, [36, 39, 34, 41], [0, 0, 7, 12, 0, 15, 12, 7])
music("boss_track", 138, [33, 34, 29, 32], [0, 12, 1, 7, 0, 8, 7, 1])
