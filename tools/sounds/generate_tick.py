"""Writes app/src/main/res/raw/wheel_tick.wav, the tick the duration wheel plays per step.

A short mechanical click: a 1.5 ms noise transient over two fast-decaying tones
(a bright 3.4 kHz ping and a 1.1 kHz body). Standard library only.

    python3 tools/sounds/generate_tick.py
"""

import math
import random
import struct
import wave
from pathlib import Path

RATE = 44100
LENGTH_S = 0.03
OUT = Path(__file__).resolve().parents[2] / "app/src/main/res/raw/wheel_tick.wav"


def sample(t: float, rng: random.Random) -> float:
    transient = rng.uniform(-1, 1) * math.exp(-t / 0.0015)
    ping = math.sin(2 * math.pi * 3400 * t) * math.exp(-t / 0.003)
    body = math.sin(2 * math.pi * 1100 * t) * math.exp(-t / 0.006)
    return 0.45 * transient + 0.35 * ping + 0.3 * body


def main() -> None:
    rng = random.Random(7)
    frames = [sample(i / RATE, rng) for i in range(int(RATE * LENGTH_S))]
    peak = max(abs(f) for f in frames)
    pcm = b"".join(struct.pack("<h", int(f / peak * 0.8 * 32767)) for f in frames)
    with wave.open(str(OUT), "wb") as out:
        out.setnchannels(1)
        out.setsampwidth(2)
        out.setframerate(RATE)
        out.writeframes(pcm)
    print(f"wrote {OUT}")


if __name__ == "__main__":
    main()
