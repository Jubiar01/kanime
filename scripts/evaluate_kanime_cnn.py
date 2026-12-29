"""Held-out comparison of exported, shipped and Anime4K shaders. Test seeds never appear in training."""
import argparse
import json
from pathlib import Path

import torch
import torch.nn.functional as F

import train_kanime_cnn as T

ROOT = Path(__file__).resolve().parent.parent


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--work", type=Path, default=ROOT / "build" / "kanime_train")
    ap.add_argument("--tier", choices=list(T.TIERS), default="mid")
    args = ap.parse_args()
    tag, a4k_size = T.TIERS[args.tier][1], "M" if args.tier == "mid" else "S"
    assets = ROOT / "app" / "src" / "main" / "assets" / "anime4k"
    new = args.work / "export"
    d = T.load_split(args.work, 20000, 256)
    hq = T._tensor(d["hq"])
    report = {}
    for task, label, a4k in (
        ("rest", f"KAnime_{tag}_Restore_CNN", f"Anime4K_Restore_CNN_{a4k_size}"),
        ("up", f"KAnime_{tag}_Upscale_CNN_x2", f"Anime4K_Upscale_CNN_x2_{a4k_size}"),
    ):
        for kind in ("jpeg", "h264"):
            x = T._tensor(d[f"{task}_{kind}"])
            base = x if task == "rest" else F.interpolate(x, scale_factor=2, mode="bicubic").clamp(0, 1)
            rows = {"input_or_bicubic": T.evaluate_metrics(base, hq)}
            for name, path in ((f"anime4k_{a4k_size.lower()}", assets / f"{a4k}.glsl"),
                               ("shipped_kanime", assets / f"{label}.glsl"),
                               ("new_kanime", new / f"{label}.glsl")):
                m = T.evaluate_existing_glsl(path, x, hq)
                if m:
                    rows[name] = m
            report[f"{task}_{kind}"] = rows
    for key, rows in report.items():
        print(key)
        for name, m in rows.items():
            print(f"  {name:18s} " + "  ".join(f"{k}={v:.4f}" for k, v in m.items()))
    (args.work / f"report_{args.tier}.json").write_text(json.dumps(report, indent=2))


if __name__ == "__main__":
    torch.set_grad_enabled(False)
    main()
