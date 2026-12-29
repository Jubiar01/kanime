"""
PyTorch trainer and GLSL ES 3.0 exporter for KAnime's Mid-High tier CNN models (v3).

  python train_kanime_cnn.py                      # train both models, export to build/kanime_train/export
  python train_kanime_cnn.py --tier low           # small model for weak GPUs
  python train_kanime_cnn.py --only rest --minutes 4   # resumable chunk
  python evaluate_kanime_cnn.py                   # compare exported vs shipped shaders

Requires torch, numpy, Pillow and an ffmpeg with libx264.
Data is synthetic anime-style patches degraded two ways: simulated JPEG-like damage and real H.264.
"""

from __future__ import annotations

from concurrent.futures import ThreadPoolExecutor
import argparse
import subprocess
import copy
import io
import json
import math
import os
import random
import re
import time
from pathlib import Path
from typing import Dict, List, Optional, Tuple

import numpy as np
from PIL import Image, ImageDraw, ImageFilter
import torch
import torch.nn as nn
import torch.nn.functional as F
from torch.utils.data import DataLoader, TensorDataset


def set_seed(seed: int) -> None:
    random.seed(seed)
    np.random.seed(seed)
    torch.manual_seed(seed)


def _draw_tapered_curve(
    draw: ImageDraw.ImageDraw,
    pts: List[Tuple[float, float]],
    color: Tuple[int, int, int, int],
    w_start: float,
    w_mid: float,
    w_end: float,
) -> None:
    n = len(pts) - 1
    if n <= 0:
        return
    for i in range(n):
        t = (i + 0.5) / n
        if t < 0.5:
            w = w_start + (w_mid - w_start) * (t * 2.0)
        else:
            w = w_mid + (w_end - w_mid) * ((t - 0.5) * 2.0)
        wi = max(1, int(round(w)))
        draw.line([pts[i], pts[i + 1]], fill=color, width=wi, joint="curve")
        r = wi * 0.45
        if r >= 0.9:
            x, y = pts[i + 1]
            draw.ellipse([x - r, y - r, x + r, y + r], fill=color)


def _draw_anime_eye_motif(
    draw: ImageDraw.ImageDraw,
    rng: random.Random,
    np_rng: np.random.Generator,
    ss: int,
) -> None:
    cx = rng.uniform(0.25, 0.75) * ss
    cy = rng.uniform(0.25, 0.75) * ss
    rx = rng.uniform(0.11, 0.22) * ss
    ry = rx * rng.uniform(1.05, 1.45)

    # Sclera & upper eyelid shadow
    sclera = (rng.randint(232, 252), rng.randint(230, 250), rng.randint(235, 255), 255)
    draw.ellipse([cx - rx * 1.35, cy - ry, cx + rx * 1.35, cy + ry], fill=sclera)

    iris_base = tuple(int(np_rng.integers(35, 220)) for _ in range(3))
    iris_dark = tuple(max(0, int(v * 0.42)) for v in iris_base)
    iris_bright = tuple(min(255, int(v * 1.45 + 30)) for v in iris_base)
    draw.ellipse([cx - rx, cy - ry, cx + rx, cy + ry], fill=iris_base + (255,), outline=iris_dark + (255,), width=max(2, ss // 64))
    # Upper shadow + lower iris glow
    draw.pieslice([cx - rx * 0.96, cy - ry * 0.96, cx + rx * 0.96, cy + ry * 0.96], 190, 350, fill=iris_dark + (200,))
    draw.pieslice([cx - rx * 0.78, cy - ry * 0.65, cx + rx * 0.78, cy + ry * 0.88], 20, 160, fill=iris_bright + (190,))

    # Pupil
    px, py = rx * 0.38, ry * 0.42
    draw.ellipse([cx - px, cy - py, cx + px, cy + py], fill=(16, 14, 24, 255))

    # Sharp specular catchlights (critical anti-halo edge test)
    sr1 = max(3.0, rx * 0.26)
    sx1, sy1 = cx - rx * 0.35, cy - ry * 0.32
    draw.ellipse([sx1 - sr1, sy1 - sr1, sx1 + sr1, sy1 + sr1], fill=(255, 255, 255, 255))
    sr2 = max(2.0, rx * 0.12)
    sx2, sy2 = cx + rx * 0.34, cy + ry * 0.28
    draw.ellipse([sx2 - sr2, sy2 - sr2, sx2 + sr2, sy2 + sr2], fill=(255, 252, 255, 255))

    # Tapered thick upper eyelash ink arc
    lash_pts = []
    for k in range(15):
        t = k / 14.0
        lx = (cx - rx * 1.45) + (rx * 2.9) * t
        ly = cy - ry * (0.2 + 0.92 * math.sin(t * math.pi))
        lash_pts.append((lx, ly))
    _draw_tapered_curve(draw, lash_pts, (14, 10, 20, 255), 1.5, rng.uniform(5.0, 9.0), 1.5)


def _draw_crisp_glyph_strokes(
    draw: ImageDraw.ImageDraw,
    rng: random.Random,
    ss: int,
) -> None:
    """Draws thin high-contrast kanji/subtitle-like geometric strokes at 2x supersampling."""
    gx = rng.uniform(0.15, 0.75) * ss
    gy = rng.uniform(0.15, 0.75) * ss
    box = rng.uniform(0.16, 0.32) * ss
    fg = (248, 248, 252, 255) if rng.random() < 0.6 else (18, 18, 24, 255)
    rim = (12, 12, 18, 235) if fg[0] > 128 else (246, 246, 252, 220)
    w_fg = max(2, int(round(rng.uniform(2.5, 4.5))))
    w_rim = w_fg + 3

    segments = []
    for _ in range(rng.randint(3, 6)):
        mode = rng.random()
        if mode < 0.35:
            y0 = gy + rng.uniform(-box * 0.5, box * 0.5)
            segments.append([(gx - box * 0.45, y0), (gx + box * 0.45, y0)])
        elif mode < 0.70:
            x0 = gx + rng.uniform(-box * 0.5, box * 0.5)
            segments.append([(x0, gy - box * 0.45), (x0, gy + box * 0.45)])
        else:
            x0 = gx + rng.uniform(-box * 0.4, box * 0.1)
            y0 = gy + rng.uniform(-box * 0.4, box * 0.1)
            segments.append([(x0, y0), (x0 + box * rng.uniform(0.25, 0.55), y0 + box * rng.uniform(0.25, 0.55))])

    for seg in segments:
        draw.line(seg, fill=rim, width=w_rim)
    for seg in segments:
        draw.line(seg, fill=fg, width=w_fg)


def generate_anime_hq_patch(rng: random.Random, np_rng: np.random.Generator, size: int = 128) -> np.ndarray:
    """
    Renders a rich 2x-supersampled (256x256 -> 128x128 LANCZOS) anime-domain GT patch containing:
      - Multi-stop sky/skin/aura gradients + radial glow
      - 2/3-tone cel-shaded silhouettes with bright rim speculars & iro-tore colored ink edges
      - Tapered curved hair/contour ink strokes
      - Anime eyes with sharp catchlights & iris spokes (~35%)
      - Thin high-contrast kanji/subtitle strokes (~30%)
      - Fine halftone / crosshatch / cloth micro-textures (~35%)
    """
    ss = size * 2
    y = np.linspace(0.0, 1.0, ss, dtype=np.float32)[:, None]
    x = np.linspace(0.0, 1.0, ss, dtype=np.float32)[None, :]

    angle = np_rng.uniform(0.0, 2.0 * math.pi)
    proj = np.clip((x - 0.5) * math.cos(angle) + (y - 0.5) * math.sin(angle) + 0.5, 0.0, 1.0)
    c1 = np_rng.uniform(0.06, 0.96, size=(3,)).astype(np.float32)
    c2 = np_rng.uniform(0.06, 0.96, size=(3,)).astype(np.float32)
    img = c1[None, None, :] * (1.0 - proj[:, :, None]) + c2[None, None, :] * proj[:, :, None]

    # Radial anime bloom/glow overlay in ~40% of patches
    if rng.random() < 0.40:
        gx, gy = rng.uniform(0.0, 1.0), rng.uniform(0.0, 1.0)
        rad = rng.uniform(0.18, 0.55)
        glow = np.exp(-((x - gx) ** 2 + (y - gy) ** 2) / (2.0 * rad * rad)).astype(np.float32)
        gcol = np_rng.uniform(0.55, 1.0, size=(3,)).astype(np.float32)
        alpha = rng.uniform(0.12, 0.32)
        img = np.clip(img * (1.0 - alpha * glow[:, :, None]) + gcol[None, None, :] * (alpha * glow[:, :, None]), 0.0, 1.0)

    # Fine periodic screentone / crosshatch / fabric texture in ~35% of patches
    if rng.random() < 0.35:
        freq = rng.uniform(22.0, 56.0)
        theta = rng.uniform(0.0, math.pi)
        u = x * math.cos(theta) + y * math.sin(theta)
        v = -x * math.sin(theta) + y * math.cos(theta)
        if rng.random() < 0.5:
            tex = 0.045 * np.sin(u * freq * 2.0 * math.pi) * np.sin(v * freq * 2.0 * math.pi)
        else:
            tex = 0.035 * (np.sin(u * freq * 2.0 * math.pi) + 0.5 * np.sin(v * freq * 2.0 * math.pi))
        img = np.clip(img + tex[:, :, None], 0.0, 1.0)

    pil = Image.fromarray((img * 255.0).round().astype(np.uint8), mode="RGB")
    draw = ImageDraw.Draw(pil, "RGBA")

    # Multi-tone cel-shaded polygons/ellipses + colored iro-tore ink outlines & rim highlights
    num_shapes = rng.randint(3, 6)
    for _ in range(num_shapes):
        fill_rgb = tuple(int(np_rng.integers(22, 245)) for _ in range(3))
        shad_rgb = tuple(max(0, int(v * rng.uniform(0.55, 0.75))) for v in fill_rgb)
        rim_rgb = tuple(min(255, int(v * 1.25 + 42)) for v in fill_rgb)
        # Colored ink (iro-tore) or dark charcoal
        if rng.random() < 0.45:
            ink_rgb = tuple(max(8, int(v * 0.25)) for v in fill_rgb) + (255,)
        else:
            ink_rgb = (rng.randint(8, 34), rng.randint(6, 30), rng.randint(12, 42), 255)

        cx = rng.uniform(0.08, 0.92) * ss
        cy = rng.uniform(0.08, 0.92) * ss
        rx = rng.uniform(0.10, 0.44) * ss
        ry = rng.uniform(0.10, 0.44) * ss
        if rng.random() < 0.52:
            pts = [(cx + rng.uniform(-rx, rx), cy + rng.uniform(-ry, ry)) for _ in range(rng.randint(3, 6))]
            draw.polygon(pts, fill=fill_rgb + (255,))
            dx, dy = rng.uniform(6, 18), rng.uniform(6, 18)
            pts_shadow = [(p[0] + dx, p[1] + dy) for p in pts]
            draw.polygon(pts_shadow[:3], fill=shad_rgb + (195,))
            if rng.random() < 0.45:
                pts_rim = [(p[0] - dx * 0.35, p[1] - dy * 0.35) for p in pts[:2]]
                draw.line(pts_rim, fill=rim_rgb + (210,), width=rng.randint(2, 5))
            if rng.random() < 0.82:
                draw.line(pts + [pts[0]], fill=ink_rgb, width=rng.randint(2, 5), joint="curve")
        else:
            bbox = [cx - rx, cy - ry, cx + rx, cy + ry]
            draw.ellipse(bbox, fill=fill_rgb + (255,))
            draw.pieslice(bbox, rng.randint(0, 180), rng.randint(190, 350), fill=shad_rgb + (175,))
            if rng.random() < 0.85:
                draw.ellipse(bbox, outline=ink_rgb, width=rng.randint(2, 5))

    if rng.random() < 0.35:
        _draw_anime_eye_motif(draw, rng, np_rng, ss)
    if rng.random() < 0.30:
        _draw_crisp_glyph_strokes(draw, rng, ss)

    # Tapered quadratic Bezier anime hair strands & dynamic contours
    num_lines = rng.randint(6, 12)
    for _ in range(num_lines):
        r_type = rng.random()
        if r_type < 0.65:
            col = (rng.randint(6, 36), rng.randint(6, 32), rng.randint(12, 44), 255)
        elif r_type < 0.82:
            # Colored ink stroke
            base_c = [int(np_rng.integers(20, 150)) for _ in range(3)]
            col = (base_c[0], base_c[1], base_c[2], 245)
        else:
            # Bright specular hair ribbon / highlight
            col = (rng.randint(228, 255), rng.randint(228, 255), rng.randint(232, 255), 245)
        p0 = (rng.uniform(-16, ss + 16), rng.uniform(-16, ss + 16))
        p1 = (rng.uniform(0, ss), rng.uniform(0, ss))
        p2 = (rng.uniform(-16, ss + 16), rng.uniform(-16, ss + 16))
        steps = 20
        poly = []
        for s in range(steps + 1):
            t = s / steps
            bx = (1 - t) ** 2 * p0[0] + 2 * (1 - t) * t * p1[0] + t ** 2 * p2[0]
            by = (1 - t) ** 2 * p0[1] + 2 * (1 - t) * t * p1[1] + t ** 2 * p2[1]
            poly.append((bx, by))
        w_mid = rng.uniform(2.2, 6.5)
        _draw_tapered_curve(draw, poly, col, w_start=rng.uniform(1.0, 2.5), w_mid=w_mid, w_end=rng.uniform(1.0, 2.5))

    hq = pil.resize((size, size), resample=Image.Resampling.LANCZOS)
    return np.asarray(hq, dtype=np.float32) / 255.0


def _simulate_yuv420_chroma_bleed(arr: np.ndarray, rng: random.Random) -> np.ndarray:
    """Simulates BT.709 4:2:0 chroma subsampling + upsampling softness while keeping luma sharp."""
    h, w, _ = arr.shape
    r, g, b = arr[:, :, 0], arr[:, :, 1], arr[:, :, 2]
    y = 0.2126 * r + 0.7152 * g + 0.0722 * b
    cb = (b - y) / 1.8556
    cr = (r - y) / 1.5748

    cb_pil = Image.fromarray(np.clip((cb + 0.5) * 255.0, 0, 255).round().astype(np.uint8), mode="L")
    cr_pil = Image.fromarray(np.clip((cr + 0.5) * 255.0, 0, 255).round().astype(np.uint8), mode="L")
    down = Image.Resampling.BOX if rng.random() < 0.5 else Image.Resampling.BILINEAR
    up = Image.Resampling.BILINEAR
    cb_up = np.asarray(cb_pil.resize((w // 2, h // 2), down).resize((w, h), up), dtype=np.float32) / 255.0 - 0.5
    cr_up = np.asarray(cr_pil.resize((w // 2, h // 2), down).resize((w, h), up), dtype=np.float32) / 255.0 - 0.5

    r_out = y + 1.5748 * cr_up
    b_out = y + 1.8556 * cb_up
    g_out = (y - 0.2126 * r_out - 0.0722 * b_out) / 0.7152
    return np.clip(np.stack([r_out, g_out, b_out], axis=-1), 0.0, 1.0).astype(np.float32)


def degrade_for_restore(hq: np.ndarray, rng: random.Random, np_rng: np.random.Generator) -> np.ndarray:
    """
    Simulates diverse streaming video artifacts:
      - 10% near-clean frames (teaches zero-halo identity preservation on Blu-ray / crisp 1080p)
      - 90% realistic mix of Gaussian optical softness, optional pre-ringing, resolution squeeze,
        BT.709 4:2:0 chroma bleed, H.264/HEVC DCT compression, and mild film grain.
    """
    if rng.random() < 0.10:
        pil = Image.fromarray((np.clip(hq, 0.0, 1.0) * 255.0).round().astype(np.uint8), mode="RGB")
        buf = io.BytesIO()
        pil.save(buf, format="JPEG", quality=rng.randint(92, 97), subsampling=0)
        buf.seek(0)
        return np.asarray(Image.open(buf).convert("RGB"), dtype=np.float32) / 255.0

    arr = hq
    if rng.random() < 0.65:
        arr = _simulate_yuv420_chroma_bleed(arr, rng)

    pil = Image.fromarray((np.clip(arr, 0.0, 1.0) * 255.0).round().astype(np.uint8), mode="RGB")
    if rng.random() < 0.22:
        # Simulate fansub/streamer pre-existing haloing so CNN learns to de-ring instead of amplifying
        pil = pil.filter(ImageFilter.UnsharpMask(radius=rng.uniform(0.8, 1.4), percent=rng.randint(60, 120), threshold=2))
    if rng.random() < 0.72:
        pil = pil.filter(ImageFilter.GaussianBlur(radius=rng.uniform(0.22, 0.72)))
    if rng.random() < 0.40:
        w, h = pil.size
        scale = rng.uniform(0.68, 0.92)
        dw, dh = max(16, int(w * scale)), max(16, int(h * scale))
        down_m = rng.choice([Image.Resampling.BICUBIC, Image.Resampling.BOX, Image.Resampling.LANCZOS])
        up_m = rng.choice([Image.Resampling.BILINEAR, Image.Resampling.BICUBIC])
        pil = pil.resize((dw, dh), down_m).resize((w, h), up_m)

    buf = io.BytesIO()
    pil.save(buf, format="JPEG", quality=rng.randint(46, 86), subsampling=2)
    buf.seek(0)
    lq = Image.open(buf).convert("RGB")
    if rng.random() < 0.20:
        # Second-generation re-encode blocking
        buf2 = io.BytesIO()
        lq.save(buf2, format="JPEG", quality=rng.randint(58, 84), subsampling=2)
        buf2.seek(0)
        lq = Image.open(buf2).convert("RGB")

    out = np.asarray(lq, dtype=np.float32) / 255.0
    noise_std = rng.uniform(0.0, 0.0085)
    if noise_std > 0.0:
        out = np.clip(out + np_rng.normal(0.0, noise_std, size=out.shape).astype(np.float32), 0.0, 1.0)
    return out


def degrade_for_upscale_x2(hq: np.ndarray, rng: random.Random, np_rng: np.random.Generator) -> np.ndarray:
    """Produces diverse 2x downscaled streaming LR inputs (crisp WEB-DL downscales + compressed 720p)."""
    h, w, _ = hq.shape
    arr = hq
    if rng.random() < 0.55:
        arr = _simulate_yuv420_chroma_bleed(arr, rng)
    pil = Image.fromarray((np.clip(arr, 0.0, 1.0) * 255.0).round().astype(np.uint8), mode="RGB")
    if rng.random() < 0.45:
        pil = pil.filter(ImageFilter.GaussianBlur(radius=rng.uniform(0.18, 0.55)))
    resample = rng.choice([Image.Resampling.BICUBIC, Image.Resampling.LANCZOS, Image.Resampling.BILINEAR, Image.Resampling.BOX])
    lr_pil = pil.resize((w // 2, h // 2), resample=resample)
    buf = io.BytesIO()
    q = rng.randint(86, 95) if rng.random() < 0.22 else rng.randint(54, 88)
    lr_pil.save(buf, format="JPEG", quality=q, subsampling=2 if q < 88 else 0)
    buf.seek(0)
    out = np.asarray(Image.open(buf).convert("RGB"), dtype=np.float32) / 255.0
    if rng.random() < 0.25:
        out = np.clip(out + np_rng.normal(0.0, rng.uniform(0.001, 0.006), size=out.shape).astype(np.float32), 0.0, 1.0)
    return out


def _generate_one_sample(args: Tuple[int, int]) -> Tuple[np.ndarray, np.ndarray, np.ndarray]:
    seed, size = args
    rng = random.Random(seed)
    np_rng = np.random.default_rng(seed)
    hq = generate_anime_hq_patch(rng, np_rng, size=size)
    lq_rest = degrade_for_restore(hq, rng, np_rng)
    lq_up = degrade_for_upscale_x2(hq, rng, np_rng)
    return (
        np.transpose(hq, (2, 0, 1)),
        np.transpose(lq_rest, (2, 0, 1)),
        np.transpose(lq_up, (2, 0, 1)),
    )


def build_split(seed_start: int, count: int, size: int = 128) -> Tuple[torch.Tensor, torch.Tensor, torch.Tensor]:
    """Returns (hq_nchw, lq_restore_nchw, lq_upscale_nchw) strictly isolated by seed range."""
    items = [(seed_start + offset, size) for offset in range(count)]
    workers = min(4, os.cpu_count() or 1)
    if workers > 1 and count >= 64:
        with ThreadPoolExecutor(max_workers=workers) as ex:
            results = list(ex.map(_generate_one_sample, items))
    else:
        results = [_generate_one_sample(it) for it in items]
    hq_list = [r[0] for r in results]
    rest_list = [r[1] for r in results]
    up_list = [r[2] for r in results]
    return (
        torch.from_numpy(np.stack(hq_list)).float(),
        torch.from_numpy(np.stack(rest_list)).float(),
        torch.from_numpy(np.stack(up_list)).float(),
    )


def crelu(x: torch.Tensor) -> torch.Tensor:
    return torch.cat([F.relu(x), F.relu(-x)], dim=1)


DILATIONS = (1, 1, 2, 1, 1, 1, 1)


class _Chain(nn.Module):
    """
    7 sequential CReLU conv passes (4 ch each) plus a 1x1 pass that fuses all of them.
    Each pass samples only the previous feature map (9 fetches), so seven layers cost about the
    same texture bandwidth and arithmetic as the previous 4-layer dense design (which re-read every
    earlier buffer). That matters on tile-based mobile GPUs such as Mali-G615.
    """

    def __init__(self, out_ch: int, dilations: Tuple[int, ...] = DILATIONS) -> None:
        super().__init__()
        self.convs = nn.ModuleList(
            nn.Conv2d(3 if i == 0 else 8, 4, 3, padding=d, dilation=d, padding_mode="replicate")
            for i, d in enumerate(dilations)
        )
        self.fuse = nn.Conv2d(8 * len(dilations), out_ch, 1)
        nn.init.zeros_(self.fuse.weight)
        nn.init.zeros_(self.fuse.bias)

    def features(self, x: torch.Tensor) -> torch.Tensor:
        feats = []
        h = x
        for conv in self.convs:
            h = crelu(conv(h))
            feats.append(h)
        return self.fuse(torch.cat(feats, dim=1))


class KAnimeMidHighRestoreCNN(_Chain):
    """RGB residual restorer, 17x17 receptive field."""

    def __init__(self, dilations: Tuple[int, ...] = DILATIONS) -> None:
        super().__init__(3, dilations)

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        return torch.clamp(x + self.features(x), 0.0, 1.0)


class KAnimeMidHighUpscaleCNNx2(_Chain):
    """2x sub-pixel luma-residual super-resolution over a bilinear base."""

    def __init__(self, dilations: Tuple[int, ...] = DILATIONS) -> None:
        super().__init__(4, dilations)

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        res = F.pixel_shuffle(self.features(x), upscale_factor=2)
        base = F.interpolate(x, scale_factor=2, mode="bilinear", align_corners=False)
        return torch.clamp(base + res.repeat(1, 3, 1, 1), 0.0, 1.0)


class SmallBaselineUpscaleCNNx2(nn.Module):
    """3-layer 4-ch sequential CNN matching Anime4K-S budget as a training baseline."""

    def __init__(self) -> None:
        super().__init__()
        self.conv0 = nn.Conv2d(3, 4, kernel_size=3, padding=1, padding_mode="replicate")
        self.conv1 = nn.Conv2d(8, 4, kernel_size=3, padding=1, padding_mode="replicate")
        self.conv2 = nn.Conv2d(8, 4, kernel_size=3, padding=1, padding_mode="replicate")
        self.conv_subpix = nn.Conv2d(8, 4, kernel_size=3, padding=1, padding_mode="replicate")
        nn.init.zeros_(self.conv_subpix.weight)
        nn.init.zeros_(self.conv_subpix.bias)

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        f0 = crelu(self.conv0(x))
        f1 = crelu(self.conv1(f0))
        f2 = crelu(self.conv2(f1))
        subpix = self.conv_subpix(f2)
        res = F.pixel_shuffle(subpix, upscale_factor=2)
        base = F.interpolate(x, scale_factor=2, mode="bilinear", align_corners=False)
        return torch.clamp(base + res.repeat(1, 3, 1, 1), 0.0, 1.0)


def _rgb_to_ycbcr(img: torch.Tensor) -> Tuple[torch.Tensor, torch.Tensor, torch.Tensor]:
    y = 0.2126 * img[:, 0:1] + 0.7152 * img[:, 1:2] + 0.0722 * img[:, 2:3]
    cb = (img[:, 2:3] - y) / 1.8556
    cr = (img[:, 0:1] - y) / 1.5748
    return y, cb, cr


def multi_dir_grad(img: torch.Tensor) -> Tuple[torch.Tensor, torch.Tensor, torch.Tensor, torch.Tensor]:
    luma = 0.2126 * img[:, 0:1] + 0.7152 * img[:, 1:2] + 0.0722 * img[:, 2:3]
    gx = luma[:, :, :, 1:] - luma[:, :, :, :-1]
    gy = luma[:, :, 1:, :] - luma[:, :, :-1, :]
    gd1 = luma[:, :, 1:, 1:] - luma[:, :, :-1, :-1]
    gd2 = luma[:, :, 1:, :-1] - luma[:, :, :-1, 1:]
    return gx, gy, gd1, gd2


def laplacian_highpass(img: torch.Tensor) -> torch.Tensor:
    luma = 0.2126 * img[:, 0:1] + 0.7152 * img[:, 1:2] + 0.0722 * img[:, 2:3]
    center = luma[:, :, 1:-1, 1:-1]
    nb = 0.25 * (luma[:, :, :-2, 1:-1] + luma[:, :, 2:, 1:-1] + luma[:, :, 1:-1, :-2] + luma[:, :, 1:-1, 2:])
    return center - nb


def compute_ssim_map(preds: torch.Tensor, targets: torch.Tensor) -> torch.Tensor:
    c1 = 0.01 ** 2
    c2 = 0.03 ** 2
    mu_x = F.avg_pool2d(preds, 7, 1, 3)
    mu_y = F.avg_pool2d(targets, 7, 1, 3)
    sig_x = F.avg_pool2d(preds * preds, 7, 1, 3) - mu_x * mu_x
    sig_y = F.avg_pool2d(targets * targets, 7, 1, 3) - mu_y * mu_y
    sig_xy = F.avg_pool2d(preds * targets, 7, 1, 3) - mu_x * mu_y
    return ((2 * mu_x * mu_y + c1) * (2 * sig_xy + c2)) / (
        (mu_x * mu_x + mu_y * mu_y + c1) * (sig_x + sig_y + c2)
    )


def anime_perceptual_loss(pred: torch.Tensor, target: torch.Tensor, chroma_weight: float = 0.0) -> torch.Tensor:
    diff = pred - target
    charbonnier = torch.mean(torch.sqrt(diff * diff + 1e-6))

    # Multi-directional gradient edge sharpness (H, V, +45 deg, -45 deg)
    px, py, pd1, pd2 = multi_dir_grad(pred)
    tx, ty, td1, td2 = multi_dir_grad(target)
    edge_loss = (
        F.l1_loss(px, tx) + F.l1_loss(py, ty) +
        0.7 * (F.l1_loss(pd1, td1) + F.l1_loss(pd2, td2))
    )

    # 2nd-order Laplacian stroke crest consistency
    lap_loss = F.l1_loss(laplacian_highpass(pred), laplacian_highpass(target))

    # Anti-halo overshoot penalty relative to 3x3 local target extrema
    local_max = F.max_pool2d(target, 3, 1, 1)
    local_min = -F.max_pool2d(-target, 3, 1, 1)
    overshoot = torch.mean(F.relu(pred - local_max - 0.012) + F.relu(local_min - pred - 0.012))

    # Structural SSIM term
    ssim_loss = 1.0 - torch.mean(compute_ssim_map(torch.clamp(pred, 0.0, 1.0), torch.clamp(target, 0.0, 1.0)))

    total = charbonnier + 0.16 * edge_loss + 0.10 * lap_loss + 0.28 * overshoot + 0.07 * ssim_loss
    if chroma_weight > 0.0:
        _, pcb, pcr = _rgb_to_ycbcr(pred)
        _, tcb, tcr = _rgb_to_ycbcr(target)
        dc = torch.cat([pcb - tcb, pcr - tcr], dim=1)
        total = total + chroma_weight * torch.mean(torch.sqrt(dc * dc + 1e-6))
    return total


@torch.no_grad()
def evaluate_metrics(preds: torch.Tensor, targets: torch.Tensor) -> Dict[str, float]:
    preds = torch.clamp(preds, 0.0, 1.0)
    targets = torch.clamp(targets, 0.0, 1.0)
    mse = torch.mean((preds - targets) ** 2, dim=(1, 2, 3)).clamp(min=1e-10)
    psnr = float(torch.mean(10.0 * torch.log10(1.0 / mse)).item())
    ssim = float(torch.mean(compute_ssim_map(preds, targets)).item())

    px, py, pd1, pd2 = multi_dir_grad(preds)
    tx, ty, td1, td2 = multi_dir_grad(targets)
    edge_mae = float((F.l1_loss(px, tx) + F.l1_loss(py, ty) + 0.5 * (F.l1_loss(pd1, td1) + F.l1_loss(pd2, td2))).item())

    local_max = F.max_pool2d(targets, 3, 1, 1)
    local_min = -F.max_pool2d(-targets, 3, 1, 1)
    halo = float(torch.mean(F.relu(preds - local_max - 0.01) + F.relu(local_min - preds - 0.01)).item())
    return {"psnr": psnr, "ssim": ssim, "edge_mae": edge_mae, "halo_overshoot": halo}


def train_model(
    name: str,
    model: nn.Module,
    train_x: torch.Tensor,
    train_y: torch.Tensor,
    val_x: torch.Tensor,
    val_y: torch.Tensor,
    epochs: int = 64,
    batch_size: int = 32,
    lr: float = 4.0e-3,
    scale_factor: int = 1,
    crop_in_size: int = 96,
    chroma_weight: float = 0.0,
    allow_channel_perm: bool = False,
) -> nn.Module:
    loader = DataLoader(TensorDataset(train_x, train_y), batch_size=batch_size, shuffle=True, drop_last=False)
    optimizer = torch.optim.AdamW(model.parameters(), lr=lr, weight_decay=2e-5)
    warmup_epochs = min(4, max(1, epochs // 12))

    def lr_lambda(ep_idx: int) -> float:
        if ep_idx < warmup_epochs:
            return float(ep_idx + 1) / float(warmup_epochs)
        prog = float(ep_idx - warmup_epochs) / max(1, epochs - warmup_epochs)
        return max(0.015, 0.5 * (1.0 + math.cos(math.pi * prog)))

    scheduler = torch.optim.lr_scheduler.LambdaLR(optimizer, lr_lambda)
    ema_model = copy.deepcopy(model)
    ema_decay = 0.994

    best_score = -1e9
    best_state = None
    t0 = time.time()

    _, _, h_in, w_in = train_x.shape
    crop_in = min(crop_in_size, h_in, w_in)
    crop_out = crop_in * scale_factor

    for epoch in range(1, epochs + 1):
        model.train()
        total_loss = 0.0
        n_seen = 0
        for bx, by in loader:
            # Random aligned sub-patch crop per batch (prevents JPEG 8x8 grid memorization & accelerates convergence)
            if crop_in < h_in:
                iy = random.randint(0, h_in - crop_in)
                ix = random.randint(0, w_in - crop_in)
                oy, ox = iy * scale_factor, ix * scale_factor
                bx = bx[:, :, iy : iy + crop_in, ix : ix + crop_in]
                by = by[:, :, oy : oy + crop_out, ox : ox + crop_out]

            # D4 dihedral symmetry augmentations
            if random.random() < 0.5:
                bx = torch.flip(bx, dims=[3])
                by = torch.flip(by, dims=[3])
            if random.random() < 0.5:
                bx = torch.flip(bx, dims=[2])
                by = torch.flip(by, dims=[2])
            k_rot = random.randint(0, 3)
            if k_rot > 0:
                bx = torch.rot90(bx, k=k_rot, dims=[2, 3])
                by = torch.rot90(by, k=k_rot, dims=[2, 3])
            if allow_channel_perm and random.random() < 0.5:
                perm = torch.randperm(3)
                bx = bx[:, perm]
                by = by[:, perm]

            optimizer.zero_grad(set_to_none=True)
            pred = model(bx)
            loss = anime_perceptual_loss(pred, by, chroma_weight=chroma_weight)
            loss.backward()
            torch.nn.utils.clip_grad_norm_(model.parameters(), 1.0)
            optimizer.step()

            with torch.no_grad():
                for p_ema, p_cur in zip(ema_model.parameters(), model.parameters()):
                    p_ema.mul_(ema_decay).add_(p_cur, alpha=1.0 - ema_decay)

            bs = bx.size(0)
            total_loss += float(loss.item()) * bs
            n_seen += bs
        scheduler.step()

        if epoch == 1 or epoch % 4 == 0 or epoch > epochs - 8:
            ema_model.eval()
            with torch.no_grad():
                val_pred = ema_model(val_x)
                val_metrics = evaluate_metrics(val_pred, val_y)
            # Composite checkpoint criterion balancing pixel fidelity, edge sharpness, and low halo overshoot
            score = val_metrics["psnr"] - 25.0 * val_metrics["edge_mae"] - 80.0 * val_metrics["halo_overshoot"]
            if score > best_score:
                best_score = score
                best_state = {k: v.detach().clone() for k, v in ema_model.state_dict().items()}
            if epoch == 1 or epoch % 8 == 0 or epoch == epochs:
                print(
                    f"[{name}] epoch={epoch:02d}/{epochs} lr={scheduler.get_last_lr()[0]:.5f} "
                    f"loss={total_loss/max(1, n_seen):.5f} val_psnr={val_metrics['psnr']:.3f}dB "
                    f"ssim={val_metrics['ssim']:.4f} edge={val_metrics['edge_mae']:.4f} "
                    f"halo={val_metrics['halo_overshoot']:.5f} ({time.time()-t0:.1f}s)"
                )

    if best_state is not None:
        model.load_state_dict(best_state)
    return model


def fmt_mat4_from_slice(w_4x4: np.ndarray) -> str:
    """
    Formats a (out_ch<=4, in_ch<=4) matrix slice into column-major GLSL mat4(...) literal.
    In GLSL, mat4(c00, c01, c02, c03, c10, c11, ...) maps column j to in_ch j.
    """
    padded = np.zeros((4, 4), dtype=np.float32)
    padded[: w_4x4.shape[0], : w_4x4.shape[1]] = w_4x4
    vals: List[str] = []
    for col in range(4):
        for row in range(4):
            vals.append(f"{float(padded[row, col]):.8g}")
    return f"mat4({', '.join(vals)})"


def fmt_vec4(b: np.ndarray) -> str:
    padded = np.zeros((4,), dtype=np.float32)
    padded[: b.shape[0]] = b
    return f"vec4({', '.join(f'{float(v):.8g}' for v in padded)})"


def emit_3x3_conv_pass(
    desc: str,
    binds: List[str],
    save_name: str,
    conv: nn.Conv2d,
    use_crelu: bool,
    dilation: int = 1,
    when_expr: str | None = None,
) -> str:
    """
    Emits a GLSL ES 3.0 3x3 conv pass with single-fetch texel caching per bound input texture.
    When multiple feature buffers are bound (e.g. DenseNet concatenation [f0, f1, f2]), each buffer
    is sampled 9 times once into local registers and reused for both ReLU(+t) and ReLU(-t).
    """
    w = conv.weight.detach().cpu().numpy()  # (out<=4, in_total, 3, 3)
    b = conv.bias.detach().cpu().numpy()    # (out,)
    lines = [f"//!DESC {desc}", "//!HOOK MAIN"]
    for bname in binds:
        lines.append(f"//!BIND {bname}")
    lines.extend([
        f"//!SAVE {save_name}",
        f"//!WIDTH {binds[0]}.w",
        f"//!HEIGHT {binds[0]}.h",
        "//!COMPONENTS 4",
    ])
    if when_expr:
        lines.append(f"//!WHEN {when_expr}")

    lines.append("vec4 hook() {")
    offsets: List[Tuple[float, float]] = []
    for ky in range(3):
        for kx in range(3):
            offsets.append((float((kx - 1) * dilation), float((ky - 1) * dilation)))

    for bi, bname in enumerate(binds):
        for ti, (dx, dy) in enumerate(offsets):
            lines.append(f"    vec4 t{bi}_{ti} = {bname}_texOff(vec2({dx}, {dy}));")

    ch_per_bind = 8 if use_crelu else 4
    first = True
    for bi in range(len(binds)):
        in_base = bi * ch_per_bind
        if use_crelu:
            for ti in range(9):
                ky, kx = divmod(ti, 3)
                mat_pos = fmt_mat4_from_slice(w[:, in_base : in_base + 4, ky, kx])
                op = "vec4 result =" if first else "    result +="
                prefix = "    " if first else ""
                lines.append(f"{prefix}{op} {mat_pos} * max(t{bi}_{ti}, 0.0);")
                first = False

                ch_neg_end = min(in_base + 8, w.shape[1])
                mat_neg = fmt_mat4_from_slice(w[:, in_base + 4 : ch_neg_end, ky, kx])
                lines.append(f"    result += {mat_neg} * max(-t{bi}_{ti}, 0.0);")
        else:
            for ti in range(9):
                ky, kx = divmod(ti, 3)
                ch_end = min(in_base + 4, w.shape[1])
                mat = fmt_mat4_from_slice(w[:, in_base:ch_end, ky, kx])
                op = "vec4 result =" if first else "    result +="
                prefix = "    " if first else ""
                lines.append(f"{prefix}{op} {mat} * t{bi}_{ti};")
                first = False

    lines.append(f"    result += {fmt_vec4(b)};")
    lines.append("    return result;")
    lines.append("}")
    return "\n".join(lines)


def emit_dense_1x1_pass(
    desc: str,
    binds: List[str],
    save_name: str,
    conv: nn.Conv2d,
    add_main_residual: bool,
    when_expr: str | None = None,
) -> str:
    w = conv.weight.detach().cpu().numpy()[:, :, 0, 0]  # (out, 32)
    b = conv.bias.detach().cpu().numpy()
    lines = [f"//!DESC {desc}", "//!HOOK MAIN"]
    if add_main_residual:
        lines.append("//!BIND MAIN")
    for bname in binds:
        lines.append(f"//!BIND {bname}")
    lines.append(f"//!SAVE {save_name}")
    lines.append(f"//!WIDTH {binds[0]}.w")
    lines.append(f"//!HEIGHT {binds[0]}.h")
    if save_name != "MAIN":
        lines.append("//!COMPONENTS 4")
    if when_expr:
        lines.append(f"//!WHEN {when_expr}")

    lines.append("vec4 hook() {")
    for bi, bname in enumerate(binds):
        lines.append(f"    vec4 f{bi} = {bname}_tex({bname}_pos);")

    first = True
    for bi in range(len(binds)):
        c0 = bi * 8
        mat_pos = fmt_mat4_from_slice(w[:, c0 : c0 + 4])
        op = "vec4 result =" if first else "    result +="
        prefix = "    " if first else ""
        lines.append(f"{prefix}{op} {mat_pos} * max(f{bi}, 0.0);")
        first = False
        mat_neg = fmt_mat4_from_slice(w[:, c0 + 4 : c0 + 8])
        lines.append(f"    result += {mat_neg} * max(-f{bi}, 0.0);")

    lines.append(f"    result += {fmt_vec4(b)};")
    if add_main_residual:
        lines.append("    return vec4(result.rgb + MAIN_tex(MAIN_pos).rgb, 1.0);")
    else:
        lines.append("    return result;")
    lines.append("}")
    return "\n".join(lines)


def _chain_passes(model: _Chain, prefix: str, title: str, when_expr: str | None = None):
    passes, names = [], []
    for i, conv in enumerate(model.convs):
        name = f"{prefix}{i}"
        passes.append(emit_3x3_conv_pass(
            f"KAnime-{title}-CNN-L{i}", ["MAIN" if i == 0 else names[-1]], name, conv,
            use_crelu=i > 0, dilation=conv.dilation[0], when_expr=when_expr,
        ))
        names.append(name)
    return passes, names


def export_restore_glsl(model: KAnimeMidHighRestoreCNN, out_path: Path) -> None:
    header = (
        "// KAnime Restore CNN (trained in PyTorch)\n"
        f"// {len(model.convs)} sequential CReLU passes + 1x1 fusion, RGB residual\n"
    )
    passes, names = _chain_passes(model, "kanime_r", "Restore")
    passes.append(emit_dense_1x1_pass(
        "KAnime-Restore-CNN-Fusion", names, "MAIN", model.fuse, add_main_residual=True,
    ))
    out_path.write_text(header + "\n".join(passes) + "\n", encoding="utf-8")


def export_upscale_x2_glsl(model: KAnimeMidHighUpscaleCNNx2, out_path: Path) -> None:
    when_expr = "OUTPUT.w MAIN.w / 1.200 > OUTPUT.h MAIN.h / 1.200 > *"
    header = (
        "// KAnime Upscale CNN x2 (trained in PyTorch)\n"
        f"// {len(model.convs)} sequential CReLU passes + 1x1 fusion, sub-pixel 2x\n"
    )
    d2s = "\n".join([
        "//!DESC KAnime-Upscale-CNN-x2-Depth-to-Space",
        "//!HOOK MAIN",
        "//!BIND MAIN",
        "//!BIND kanime_subpix",
        "//!SAVE MAIN",
        "//!WIDTH kanime_subpix.w 2 *",
        "//!HEIGHT kanime_subpix.h 2 *",
        f"//!WHEN {when_expr}",
        "vec4 hook() {",
        "    vec2 f0 = fract(kanime_subpix_pos * kanime_subpix_size);",
        "    ivec2 i0 = clamp(ivec2(f0 * vec2(2.0)), ivec2(0), ivec2(1));",
        "    float c0 = kanime_subpix_tex((vec2(0.5) - f0) * kanime_subpix_pt + kanime_subpix_pos)[i0.y * 2 + i0.x];",
        "    return vec4(c0, c0, c0, 0.0) + MAIN_tex(MAIN_pos);",
        "}",
    ])
    passes, names = _chain_passes(model, "kanime_u", "Upscale", when_expr)
    passes.append(emit_dense_1x1_pass(
        "KAnime-Upscale-CNN-Fusion", names, "kanime_subpix", model.fuse,
        add_main_residual=False, when_expr=when_expr,
    ))
    passes.append(d2s)
    out_path.write_text(header + "\n".join(passes) + "\n", encoding="utf-8")


@torch.no_grad()
def eval_glsl_shader(glsl_text: str, x_rgb: torch.Tensor) -> torch.Tensor:
    """
    Executes arbitrary mpv / Media3 GLSL CNN shaders straight from exported text
    (supports both macro `go_0/go_1` & `g_0..g_N` Anime4K shaders AND cached `tX_Y` / `fX` KAnime shaders).
    """
    b, _, h, w = x_rgb.shape
    bufs: Dict[str, torch.Tensor] = {
        "MAIN": torch.cat([x_rgb, torch.ones(b, 1, h, w)], dim=1)
    }

    save_re = re.compile(r"//!SAVE\s+(\S+)")
    bind_re = re.compile(r"//!BIND\s+(\S+)")
    texoff_re = re.compile(r"vec4\s+(t\d+_\d+)\s*=\s*(\S+)_texOff\(vec2\(([^,]+),\s*([^)]+)\)\);")
    cached_var_re = re.compile(r"vec4\s+(f\d+)\s*=\s*(\S+)_tex\(\S+_pos\);")
    mat_stmt_re = re.compile(r"(?:vec4\s+result\s*=|result\s*\+=)\s*mat4\(([^)]+)\)\s*\*\s*([^;]+);")
    bias_re = re.compile(r"result \+= vec4\(([^)]+)\);")

    sections = [s for s in glsl_text.split("//!DESC ") if s.strip() and "//!HOOK " in s]
    for sec in sections:
        save_name = save_re.search(sec).group(1)
        binds = bind_re.findall(sec)

        if "Depth-to-Space" in sec:
            sub_name = [bn for bn in binds if bn != "MAIN"][0]
            sub = bufs[sub_name]
            base = F.interpolate(bufs["MAIN"][:, :3], scale_factor=2, mode="bilinear", align_corners=False)
            res = F.pixel_shuffle(sub, 2).repeat(1, 3, 1, 1)
            return torch.clamp(base + res, 0.0, 1.0)

        out_shape = (b, 4, h, w)
        acc = torch.zeros(out_shape, dtype=torch.float32)

        # Parse macro definitions (`go_0`, `go_1`, `g_0`, ...) for Anime4K compatibility
        go_sources: Dict[int, str] = {}
        go_has_crelu = "#define go_1" in sec
        for gm in re.finditer(r"#define\s+go_(\d+)\([^)]+\)\s*(.+)", sec):
            go_sources[int(gm.group(1))] = gm.group(2)

        g_defs: Dict[str, Tuple[str, bool]] = {}
        for gm in re.finditer(r"#define\s+(g_\d+)\s*(.+)", sec):
            gname, expr = gm.group(1), gm.group(2)
            m_src = re.search(r"([A-Za-z0-9_]+)_tex", expr)
            if m_src:
                g_defs[gname] = (m_src.group(1), "(-(" in expr or "- (" in expr or expr.startswith("(max(-"))

        local_vars: Dict[str, torch.Tensor] = {}
        for tm in texoff_re.finditer(sec):
            vname, src_buf, dx_s, dy_s = tm.group(1), tm.group(2), float(tm.group(3)), float(tm.group(4))
            dx, dy = int(round(dx_s)), int(round(dy_s))
            pad = max(abs(dx), abs(dy), 1)
            padded = F.pad(bufs[src_buf], (pad, pad, pad, pad), mode="replicate")
            local_vars[vname] = padded[:, :, pad + dy : pad + dy + h, pad + dx : pad + dx + w]

        for fm in cached_var_re.finditer(sec):
            local_vars[fm.group(1)] = bufs[fm.group(2)]

        # Default go_0 source if Anime4K style
        non_main_binds = [bn for bn in binds if bn != "MAIN"]
        default_go_buf = binds[-1] if binds else "MAIN"

        for m in mat_stmt_re.finditer(sec):
            nums = [float(v.strip()) for v in m.group(1).split(",")]
            mat = np.array(nums, dtype=np.float32).reshape(4, 4).T  # col-major -> (out, in)
            w_t = torch.from_numpy(mat)
            rhs = m.group(2).strip()

            if rhs.startswith("max(-"):
                vname = re.search(r"(t\d+_\d+|f\d+)", rhs).group(1)
                act = F.relu(-local_vars[vname])
            elif rhs.startswith("max("):
                vname = re.search(r"(t\d+_\d+|f\d+)", rhs).group(1)
                act = F.relu(local_vars[vname])
            elif rhs in local_vars:
                act = local_vars[rhs]
            elif rhs.startswith("go_"):
                idx = int(rhs[3])
                ox_str, oy_str = rhs[5:-1].split(",")
                dx, dy = int(round(float(ox_str))), int(round(float(oy_str)))
                pad = max(abs(dx), abs(dy), 1)
                padded = F.pad(bufs[default_go_buf], (pad, pad, pad, pad), mode="replicate")
                sampled = padded[:, :, pad + dy : pad + dy + h, pad + dx : pad + dx + w]
                act = (F.relu(sampled) if idx == 0 else F.relu(-sampled)) if go_has_crelu else sampled
            elif rhs in g_defs:
                src_buf, is_neg = g_defs[rhs]
                raw_t = bufs[src_buf]
                act = F.relu(-raw_t) if is_neg else F.relu(raw_t)
            else:
                g_id = int(rhs[2:])
                t_idx = g_id // 2
                target_bname = non_main_binds[t_idx]
                raw_t = bufs[target_bname]
                act = F.relu(raw_t) if (g_id % 2 == 0) else F.relu(-raw_t)

            acc = acc + torch.einsum("oi,bihw->bohw", w_t, act)

        bm = bias_re.search(sec)
        if bm:
            b_vals = [float(v.strip()) for v in bm.group(1).split(",")]
            acc = acc + torch.tensor(b_vals, dtype=torch.float32).view(1, 4, 1, 1)

        if save_name == "MAIN":
            return torch.clamp(acc[:, :3] + bufs["MAIN"][:, :3], 0.0, 1.0)
        bufs[save_name] = acc

    raise RuntimeError("No output MAIN pass")


@torch.no_grad()
def verify_exported_glsl_math_parity(
    restore_model: KAnimeMidHighRestoreCNN,
    upscale_model: KAnimeMidHighUpscaleCNNx2,
    restore_path: Path,
    upscale_path: Path,
) -> None:
    x_rgb = torch.rand(1, 3, 28, 28)
    diff_rest = float(torch.max(torch.abs(restore_model(x_rgb) - eval_glsl_shader(restore_path.read_text(), x_rgb))).item())
    diff_up = float(torch.max(torch.abs(upscale_model(x_rgb) - eval_glsl_shader(upscale_path.read_text(), x_rgb))).item())
    assert diff_rest < 1e-5, f"Restore GLSL parity failed: {diff_rest}"
    assert diff_up < 1e-5, f"Upscale GLSL parity failed: {diff_up}"
    print(f"[GLSL Parity Verified] Restore max_diff={diff_rest:.2e} | Upscale-x2 max_diff={diff_up:.2e}")


@torch.no_grad()
def evaluate_existing_glsl(path: Path, test_x: torch.Tensor, test_y: torch.Tensor) -> Optional[Dict[str, float]]:
    if not path.is_file():
        return None
    preds = []
    for i in range(0, test_x.size(0), 32):
        preds.append(eval_glsl_shader(path.read_text(encoding="utf-8"), test_x[i : i + 32]))
    return evaluate_metrics(torch.cat(preds, dim=0), test_y)


def _to_u8(t: torch.Tensor) -> np.ndarray:
    return (t.clamp(0, 1).permute(0, 2, 3, 1).numpy() * 255.0).round().astype(np.uint8)


def x264_roundtrip(frames: np.ndarray, crf: int, preset: str = "veryfast") -> np.ndarray:
    """Real H.264 (BT.709, 4:2:0, in-loop deblock) on a stack of independent intra frames."""
    n, h, w, _ = frames.shape
    enc = subprocess.run(
        ["ffmpeg", "-v", "error", "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", f"{w}x{h}", "-i", "-",
         "-vf", "scale=out_color_matrix=bt709:out_range=tv,format=yuv420p",
         "-c:v", "libx264", "-preset", preset, "-crf", str(crf), "-g", "1", "-f", "h264", "-"],
        input=frames.tobytes(), capture_output=True, check=True,
    ).stdout
    dec = subprocess.run(
        ["ffmpeg", "-v", "error", "-f", "h264", "-i", "-",
         "-vf", "scale=in_color_matrix=bt709:in_range=tv,format=rgb24",
         "-f", "rawvideo", "-pix_fmt", "rgb24", "-"],
        input=enc, capture_output=True, check=True,
    ).stdout
    return np.frombuffer(dec, np.uint8).reshape(n, h, w, 3)


def h264_degrade(hq_u8: np.ndarray, scale: int, seed: int) -> np.ndarray:
    rng = random.Random(seed)
    filters = [Image.Resampling.BICUBIC, Image.Resampling.LANCZOS, Image.Resampling.BILINEAR, Image.Resampling.BOX]
    out = []
    for start in range(0, len(hq_u8), 64):
        chunk = hq_u8[start:start + 64]
        if scale > 1:
            f = rng.choice(filters)
            chunk = np.stack([
                np.asarray(Image.fromarray(a).resize((a.shape[1] // scale, a.shape[0] // scale), f)) for a in chunk
            ])
        out.append(x264_roundtrip(chunk, crf=rng.randint(20, 34)))
    return np.concatenate(out)


def load_split(cache: Path, seed: int, count: int) -> Dict[str, np.ndarray]:
    """uint8 NHWC: ground truth plus JPEG-simulated and real-H.264 inputs for both tasks."""
    path = cache / f"split_{seed}_{count}.npz"
    if path.is_file():
        with np.load(path) as z:
            return {k: z[k] for k in z.files}
    parts = []
    for start in range(0, count, 256):  # convert per block to keep memory low
        parts.append([_to_u8(t) for t in build_split(seed + start, min(256, count - start), 128)])
    hq, rest, up = (np.concatenate([p[i] for p in parts]) for i in range(3))
    del parts
    data = {"hq": hq, "rest_jpeg": rest, "up_jpeg": up}
    data["rest_h264"] = h264_degrade(data["hq"], 1, seed + 1)
    data["up_h264"] = h264_degrade(data["hq"], 2, seed + 2)
    cache.mkdir(parents=True, exist_ok=True)
    np.savez(path, **data)
    return data


def _tensor(a: np.ndarray) -> torch.Tensor:
    return torch.from_numpy(a.copy()).permute(0, 3, 1, 2).float().div_(255.0)


def train_resumable(name, model, data, val, task, args, device) -> Tuple[nn.Module, bool]:
    """Step-based cosine schedule with EMA; saves a checkpoint so long runs can be split."""
    task = name.removeprefix("low_")
    scale = 1 if task == "rest" else 2
    crop = 64 if task == "rest" else 40
    ckpt = args.work / f"{name}.pt"
    model.to(device)
    ema = copy.deepcopy(model)
    opt = torch.optim.AdamW(model.parameters(), lr=args.lr, weight_decay=1e-5)

    def lr_at(i: int) -> float:
        warm = max(1, args.steps // 40)
        if i < warm:
            return (i + 1) / warm
        return max(0.02, 0.5 * (1 + math.cos(math.pi * (i - warm) / max(1, args.steps - warm))))

    sched = torch.optim.lr_scheduler.LambdaLR(opt, lr_at)
    step = 0
    if ckpt.is_file():
        st = torch.load(ckpt, map_location=device, weights_only=True)
        model.load_state_dict(st["model"]); ema.load_state_dict(st["ema"])
        opt.load_state_dict(st["opt"]); sched.load_state_dict(st["sched"]); step = st["step"]

    inputs = (data[f"{task}_jpeg"], data[f"{task}_h264"])
    rng = random.Random(1234 + step)
    n = len(data["hq"])
    t0 = time.time()
    def save() -> None:
        tmp = ckpt.with_suffix(".tmp")
        torch.save({"model": model.state_dict(), "ema": ema.state_dict(), "opt": opt.state_dict(),
                    "sched": sched.state_dict(), "step": step}, tmp)
        tmp.replace(ckpt)  # atomic, so an interrupted run never leaves a broken checkpoint

    while step < args.steps and (args.minutes <= 0 or time.time() - t0 < args.minutes * 60):
        idx = np.array([rng.randrange(n) for _ in range(args.batch)])
        src = inputs[rng.randrange(2)]
        side = src.shape[1]
        iy, ix = rng.randint(0, side - crop), rng.randint(0, side - crop)
        bx = _tensor(src[idx, iy:iy + crop, ix:ix + crop]).to(device)
        by = _tensor(data["hq"][idx, iy * scale:(iy + crop) * scale, ix * scale:(ix + crop) * scale]).to(device)
        if rng.random() < 0.5:
            bx, by = bx.flip(3), by.flip(3)
        if rng.random() < 0.5:
            bx, by = bx.flip(2), by.flip(2)
        if rng.random() < 0.5:
            bx, by = bx.transpose(2, 3), by.transpose(2, 3)
        if task == "rest" and rng.random() < 0.5:
            perm = torch.randperm(3)
            bx, by = bx[:, perm], by[:, perm]
        opt.zero_grad(set_to_none=True)
        loss = anime_perceptual_loss(model(bx), by, chroma_weight=0.22 if task == "rest" else 0.0)
        loss.backward()
        torch.nn.utils.clip_grad_norm_(model.parameters(), 1.0)
        opt.step(); sched.step(); step += 1
        decay = min(0.999, step / (step + 20))
        with torch.no_grad():
            for pe, p in zip(ema.parameters(), model.parameters()):
                pe.lerp_(p, 1 - decay)
        if step % 500 == 0 or step == args.steps:
            save()
            with torch.no_grad():
                m = evaluate_metrics(ema(val[0].to(device)).cpu(), val[1])
            print(f"[{name}] {step}/{args.steps} loss={loss.item():.4f} val_psnr={m['psnr']:.3f} edge={m['edge_mae']:.4f}", flush=True)

    save()
    return ema.cpu().eval(), step >= args.steps


# name -> (conv layer dilations, shader file tag, checkpoint prefix)
TIERS = {
    "mid": (DILATIONS, "MidHigh", ""),
    "low": ((1, 2, 1), "Low", "low_"),
}


def main() -> None:
    root = Path(__file__).resolve().parent.parent
    ap = argparse.ArgumentParser()
    ap.add_argument("--steps", type=int, default=12000, help="training steps per model")
    ap.add_argument("--batch", type=int, default=16)
    ap.add_argument("--lr", type=float, default=6e-3)
    ap.add_argument("--train-samples", type=int, default=4000)
    ap.add_argument("--minutes", type=float, default=0, help="stop and checkpoint after N minutes (0 = no limit)")
    ap.add_argument("--tier", choices=list(TIERS), default="mid", help="low = 4 passes for weak GPUs")
    ap.add_argument("--only", choices=["rest", "up"], help="train one model in this run")
    ap.add_argument("--work", type=Path, default=root / "build" / "kanime_train")
    args = ap.parse_args()

    set_seed(42)
    device = "cuda" if torch.cuda.is_available() else "cpu"
    args.work.mkdir(parents=True, exist_ok=True)
    assets_dir = root / "app" / "src" / "main" / "assets" / "anime4k"
    out_dir = args.work / "export"
    out_dir.mkdir(exist_ok=True)

    train = load_split(args.work, 0, args.train_samples)
    val = load_split(args.work, 100000, 128)

    dilations, tag, prefix = TIERS[args.tier]
    print(f"Tier: {args.tier} | device: {device}")
    for task, cls, fname, export in (
        ("rest", KAnimeMidHighRestoreCNN, f"KAnime_{tag}_Restore_CNN.glsl", export_restore_glsl),
        ("up", KAnimeMidHighUpscaleCNNx2, f"KAnime_{tag}_Upscale_CNN_x2.glsl", export_upscale_x2_glsl),
    ):
        if args.only and task != args.only:
            continue
        v = (_tensor(val[f"{task}_h264"][:64]), _tensor(val["hq"][:64]))
        model, done = train_resumable(prefix + task, cls(dilations), train, v, task, args, device)
        if done:
            export(model, out_dir / fname)
            x = torch.rand(1, 3, 28, 28)
            with torch.no_grad():
                diff = float((model(x) - eval_glsl_shader((out_dir / fname).read_text(), x)).abs().max())
            assert diff < 1e-5, f"GLSL parity failed for {fname}: {diff}"
            print(f"Exported {out_dir / fname} (parity {diff:.1e}). Review metrics, then copy to {assets_dir}")


if __name__ == "__main__":
    main()
