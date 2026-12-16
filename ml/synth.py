"""Write a SYNTHETIC demo ride to ml/data/sample/demo-ride.csv until a real recording replaces it.

The signals are made up (numpy, fixed seed), not recorded on a phone. Phases: ride 4 min, walk 2 min
(drop-off), wait 3 min (stationary), ride 3 min. IMU at 50 Hz, a GPS fix every 5 s, logger CSV format
(DATA_AND_ML.md section 1, no coordinates).
"""

from pathlib import Path

import numpy as np

HEADER = "t_ms,ax,ay,az,gx,gy,gz,speed_mps,acc_m,is_mock,label,position,vehicle"
HZ = 50
START_MS = 1797481800000
PHASES = [("VEHICLE", 4), ("WALKING", 2), ("STATIONARY", 3), ("VEHICLE", 3)]
GRAVITY = np.array([0.4, 9.7, 1.2])
OUT = Path(__file__).parent / "data" / "sample" / "demo-ride.csv"


def phase(rng, label, n):
    t = np.arange(n) / HZ
    up = GRAVITY / np.linalg.norm(GRAVITY)
    if label == "VEHICLE":
        bumps = 0.5 * np.sin(2 * np.pi * 1.3 * t + rng.uniform(0, 6))
        acc = GRAVITY + rng.normal(0, 0.6, (n, 3)) + np.outer(bumps, up)
        gyr = rng.normal(0, 0.12, (n, 3))
        speed = lambda k: max(0.0, 7.5 + 2.0 * np.sin(k / 6) + rng.normal(0, 0.8))
        acc_m = lambda: rng.uniform(4, 9)
    elif label == "WALKING":
        step = 3.0 * np.sin(2 * np.pi * 1.9 * t)
        acc = GRAVITY + np.outer(step, up) + rng.normal(0, 0.4, (n, 3))
        gyr = np.outer(0.8 * np.sin(2 * np.pi * 0.95 * t), [1.0, 0.3, 0.5]) + rng.normal(0, 0.1, (n, 3))
        speed = lambda k: abs(1.3 + rng.normal(0, 0.2))
        acc_m = lambda: rng.uniform(8, 15)
    else:
        acc = GRAVITY + rng.normal(0, 0.05, (n, 3))
        gyr = rng.normal(0, 0.02, (n, 3))
        speed = lambda k: abs(rng.normal(0, 0.1))
        acc_m = lambda: rng.uniform(12, 25)
    return acc, gyr, speed, acc_m


def main():
    rng = np.random.default_rng(7)
    rows = [HEADER]
    i = 0
    for label, minutes in PHASES:
        n = minutes * 60 * HZ
        acc, gyr, speed, acc_m = phase(rng, label, n)
        vehicle = "BIKE" if label == "VEHICLE" else ""
        for j in range(n):
            t_ms = START_MS + i * 1000 // HZ
            gps = f"{speed(i // (5 * HZ)):.2f},{acc_m():.1f},0" if i % (5 * HZ) == 0 else ",,"
            a, g = acc[j], gyr[j]
            rows.append(
                f"{t_ms},{a[0]:.3f},{a[1]:.3f},{a[2]:.3f},{g[0]:.3f},{g[1]:.3f},{g[2]:.3f},{gps},{label},POCKET,{vehicle}"
            )
            i += 1
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text("\n".join(rows) + "\n")
    print(f"wrote {len(rows) - 1} rows to {OUT}")


if __name__ == "__main__":
    main()
