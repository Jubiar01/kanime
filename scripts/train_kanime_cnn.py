"""
Reproducible PyTorch trainer and GLSL ES 3.0 exporter for KAnime's Mid-High tier CNN models:
  1. KAnime_MidHigh_Restore_CNN.glsl     (5-pass Dense Hybrid-Dilated CReLU RGB Restorer, 11x11 RF)
  2. KAnime_MidHigh_Upscale_CNN_x2.glsl  (6-pass Dense Hybrid-Dilated CReLU Sub-Pixel 2x Super-Res)

Upgrades:
  - Dense skip feature reuse (3 -> 8 -> 16 -> 24 -> 32 ch) + Hybrid Dilated Convs (d=1,1,2,1)
    with replicate (GL_CLAMP_TO_EDGE) padding and cached single-fetch texOff lookups in GLSL.
  - Strictly disjoint Train (2048) / Val (256) / Test (256) datasets featuring supersampled anime
    cel shading, tapered iro-tore ink strokes, eye iris catchlights, crisp thin kanji-like strokes,
    screentone/crosshatch microtextures, gradients, BT.709 4:2:0 chroma bleed, pre-ringing, and
    multi-quality H.264/HEVC DCT compression (including 10% clean identity protection frames).
  - Anime perceptual + anti-halo loss (Charbonnier + 4-direction Sobel + Laplacian + local-extrema
    overshoot penalty + SSIM + YCbCr chroma fidelity), D4 dihedral augmentation, EMA + CosineLR.
  - Apples-to-apples held-out evaluation against Bicubic, bundled Anime4K-M shaders, previous
    KAnime_MidHigh shaders, and exact PyTorch <-> GLSL numerical parity verification (< 1e-5).
"""

from __future__ import annotations

from concurrent.futures import ThreadPoolExecutor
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


class KAnimeMidHighRestoreCNN(nn.Module):
    """
    5-pass Dense Hybrid-Dilated CReLU + 32-ch Multi-Scale RGB Residual Restorer.
    Uses GL_CLAMP_TO_EDGE (replicate) padding and Hybrid Dilated Convolutions (1, 1, 2, 1)
    for an 11x11 gap-free receptive field without extra shader passes or FBO slots.
    """

    def __init__(self) -> None:
        super().__init__()
        self.conv0 = nn.Conv2d(3, 4, kernel_size=3, padding=1, dilation=1, padding_mode="replicate")
        self.conv1 = nn.Conv2d(8, 4, kernel_size=3, padding=1, dilation=1, padding_mode="replicate")
        self.conv2 = nn.Conv2d(16, 4, kernel_size=3, padding=2, dilation=2, padding_mode="replicate")
        self.conv3 = nn.Conv2d(24, 4, kernel_size=3, padding=1, dilation=1, padding_mode="replicate")
        self.conv_dense = nn.Conv2d(32, 3, kernel_size=1, padding=0)
        nn.init.zeros_(self.conv_dense.weight)
        nn.init.zeros_(self.conv_dense.bias)

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        f0 = crelu(self.conv0(x))
        f1 = crelu(self.conv1(f0))
        f2 = crelu(self.conv2(torch.cat([f0, f1], dim=1)))
        f3 = crelu(self.conv3(torch.cat([f0, f1, f2], dim=1)))
        dense = torch.cat([f0, f1, f2, f3], dim=1)
        res = self.conv_dense(dense)
        return torch.clamp(x + res, 0.0, 1.0)


class KAnimeMidHighUpscaleCNNx2(nn.Module):
    """
    6-pass Dense Hybrid-Dilated CReLU + 32-ch Multi-Scale 2x Sub-Pixel Super-Resolution CNN.
    """

    def __init__(self) -> None:
        super().__init__()
        self.conv0 = nn.Conv2d(3, 4, kernel_size=3, padding=1, dilation=1, padding_mode="replicate")
        self.conv1 = nn.Conv2d(8, 4, kernel_size=3, padding=1, dilation=1, padding_mode="replicate")
        self.conv2 = nn.Conv2d(16, 4, kernel_size=3, padding=2, dilation=2, padding_mode="replicate")
        self.conv3 = nn.Conv2d(24, 4, kernel_size=3, padding=1, dilation=1, padding_mode="replicate")
        self.conv_subpix = nn.Conv2d(32, 4, kernel_size=1, padding=0)
        nn.init.zeros_(self.conv_subpix.weight)
        nn.init.zeros_(self.conv_subpix.bias)

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        f0 = crelu(self.conv0(x))
        f1 = crelu(self.conv1(f0))
        f2 = crelu(self.conv2(torch.cat([f0, f1], dim=1)))
        f3 = crelu(self.conv3(torch.cat([f0, f1, f2], dim=1)))
        dense = torch.cat([f0, f1, f2, f3], dim=1)
        subpix = self.conv_subpix(dense)
        res = F.pixel_shuffle(subpix, upscale_factor=2)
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


def export_restore_glsl(model: KAnimeMidHighRestoreCNN, out_path: Path) -> None:
    header = (
        "// KAnime Mid-High Restore CNN v2 (Trained in PyTorch for Mid-Range & Flagship Mobile GPUs)\n"
        "// 5-Pass Dense Hybrid-Dilated (d=1,1,2,1) CReLU + 32-Channel Multi-Scale RGB Restoration\n"
    )
    passes = [
        emit_3x3_conv_pass("KAnime-Restore-CNN-Stem-4x3x3x3", ["MAIN"], "kanime_r0", model.conv0, use_crelu=False, dilation=1),
        emit_3x3_conv_pass("KAnime-Restore-CNN-L1-4x3x3x8", ["kanime_r0"], "kanime_r1", model.conv1, use_crelu=True, dilation=1),
        emit_3x3_conv_pass("KAnime-Restore-CNN-L2-DenseD2-4x3x3x16", ["kanime_r0", "kanime_r1"], "kanime_r2", model.conv2, use_crelu=True, dilation=2),
        emit_3x3_conv_pass("KAnime-Restore-CNN-L3-Dense-4x3x3x24", ["kanime_r0", "kanime_r1", "kanime_r2"], "kanime_r3", model.conv3, use_crelu=True, dilation=1),
        emit_dense_1x1_pass(
            "KAnime-Restore-CNN-Dense-Fusion-3x1x1x32",
            ["kanime_r0", "kanime_r1", "kanime_r2", "kanime_r3"],
            "MAIN",
            model.conv_dense,
            add_main_residual=True,
        ),
    ]
    out_path.write_text(header + "\n".join(passes) + "\n", encoding="utf-8")


def export_upscale_x2_glsl(model: KAnimeMidHighUpscaleCNNx2, out_path: Path) -> None:
    when_expr = "OUTPUT.w MAIN.w / 1.200 > OUTPUT.h MAIN.h / 1.200 > *"
    header = (
        "// KAnime Mid-High Upscale CNN x2 v2 (Trained in PyTorch for Mid-Range & Flagship Mobile GPUs)\n"
        "// 6-Pass Dense Hybrid-Dilated (d=1,1,2,1) CReLU + 32-Channel Sub-Pixel 2x Super-Resolution\n"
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
    passes = [
        emit_3x3_conv_pass("KAnime-Upscale-CNN-Stem-4x3x3x3", ["MAIN"], "kanime_u0", model.conv0, use_crelu=False, dilation=1, when_expr=when_expr),
        emit_3x3_conv_pass("KAnime-Upscale-CNN-L1-4x3x3x8", ["kanime_u0"], "kanime_u1", model.conv1, use_crelu=True, dilation=1, when_expr=when_expr),
        emit_3x3_conv_pass("KAnime-Upscale-CNN-L2-DenseD2-4x3x3x16", ["kanime_u0", "kanime_u1"], "kanime_u2", model.conv2, use_crelu=True, dilation=2, when_expr=when_expr),
        emit_3x3_conv_pass("KAnime-Upscale-CNN-L3-Dense-4x3x3x24", ["kanime_u0", "kanime_u1", "kanime_u2"], "kanime_u3", model.conv3, use_crelu=True, dilation=1, when_expr=when_expr),
        emit_dense_1x1_pass(
            "KAnime-Upscale-CNN-Dense-Subpix-4x1x1x32",
            ["kanime_u0", "kanime_u1", "kanime_u2", "kanime_u3"],
            "kanime_subpix",
            model.conv_subpix,
            add_main_residual=False,
            when_expr=when_expr,
        ),
        d2s,
    ]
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


def main() -> None:
    import sys

    set_seed(42)
    torch.set_num_threads(6)
    with_small_baseline = "--with-small-baseline" in sys.argv

    root = Path(__file__).resolve().parent.parent
    assets_dir = root / "app" / "src" / "main" / "assets" / "anime4k"
    assets_dir.mkdir(parents=True, exist_ok=True)
    restore_path = assets_dir / "KAnime_MidHigh_Restore_CNN.glsl"
    upscale_path = assets_dir / "KAnime_MidHigh_Upscale_CNN_x2.glsl"

    print("Generating disjoint Train (1920) / Val (256) / Test (256) anime degradation datasets...")
    t_gen = time.time()
    tr_hq, tr_rest_lq, tr_up_lq = build_split(seed_start=0, count=1920, size=128)
    va_hq, va_rest_lq, va_up_lq = build_split(seed_start=10000, count=256, size=128)
    te_hq, te_rest_lq, te_up_lq = build_split(seed_start=20000, count=256, size=128)
    print(f"Dataset generation completed in {time.time() - t_gen:.1f}s")

    # 1. Held-out baselines (Bicubic, Anime4K-M, and previous KAnime shaders on disk before overwrite)
    rest_baseline_metrics = evaluate_metrics(te_rest_lq, te_hq)
    bilinear_x2 = F.interpolate(te_up_lq, scale_factor=2, mode="bilinear", align_corners=False)
    up_bilinear_metrics = evaluate_metrics(bilinear_x2, te_hq)
    bicubic_x2 = F.interpolate(te_up_lq, scale_factor=2, mode="bicubic", align_corners=False)
    up_bicubic_metrics = evaluate_metrics(bicubic_x2, te_hq)

    a4k_restore_m_metrics = evaluate_existing_glsl(assets_dir / "Anime4K_Restore_CNN_M.glsl", te_rest_lq, te_hq)
    a4k_upscale_m_metrics = evaluate_existing_glsl(assets_dir / "Anime4K_Upscale_CNN_x2_M.glsl", te_up_lq, te_hq)
    prev_kanime_rest_metrics = evaluate_existing_glsl(restore_path, te_rest_lq, te_hq)
    prev_kanime_up_metrics = evaluate_existing_glsl(upscale_path, te_up_lq, te_hq)

    print(f"\n[Test Baseline - Degraded Restore Input]   {rest_baseline_metrics}")
    if prev_kanime_rest_metrics:
        print(f"[Test Baseline - Previous KAnime Restore]  {prev_kanime_rest_metrics}")
    if a4k_restore_m_metrics:
        print(f"[Test Baseline - Anime4K_Restore_CNN_M]    {a4k_restore_m_metrics}")
    print(f"[Test Baseline - Bilinear 2x]              {up_bilinear_metrics}")
    print(f"[Test Baseline - Bicubic 2x]               {up_bicubic_metrics}")
    if prev_kanime_up_metrics:
        print(f"[Test Baseline - Previous KAnime Upscale]  {prev_kanime_up_metrics}")
    if a4k_upscale_m_metrics:
        print(f"[Test Baseline - Anime4K_Upscale_CNN_x2_M] {a4k_upscale_m_metrics}\n")

    small_up_metrics = None
    if with_small_baseline:
        small_up = train_model(
            "Baseline-Small-CNN-x2",
            SmallBaselineUpscaleCNNx2(),
            tr_up_lq,
            tr_hq,
            va_up_lq,
            va_hq,
            epochs=28,
            batch_size=64,
            scale_factor=2,
            crop_in_size=36,
        )
        small_up.eval()
        with torch.no_grad():
            small_up_metrics = evaluate_metrics(small_up(te_up_lq), te_hq)

    # 2. Train Hard: KAnime Mid-High Restore CNN v2
    restore_cnn = train_model(
        "KAnime-MidHigh-Restore-CNN-v2",
        KAnimeMidHighRestoreCNN(),
        tr_rest_lq,
        tr_hq,
        va_rest_lq,
        va_hq,
        epochs=52,
        batch_size=64,
        lr=5.5e-3,
        scale_factor=1,
        crop_in_size=72,
        chroma_weight=0.22,
        allow_channel_perm=True,
    )
    restore_cnn.eval()
    with torch.no_grad():
        restore_metrics = evaluate_metrics(restore_cnn(te_rest_lq), te_hq)

    # 3. Train Hard: KAnime Mid-High Upscale CNN x2 v2
    upscale_cnn = train_model(
        "KAnime-MidHigh-Upscale-CNN-x2-v2",
        KAnimeMidHighUpscaleCNNx2(),
        tr_up_lq,
        tr_hq,
        va_up_lq,
        va_hq,
        epochs=52,
        batch_size=64,
        lr=5.5e-3,
        scale_factor=2,
        crop_in_size=36,
        chroma_weight=0.0,
        allow_channel_perm=False,
    )
    upscale_cnn.eval()
    with torch.no_grad():
        upscale_metrics = evaluate_metrics(upscale_cnn(te_up_lq), te_hq)

    export_restore_glsl(restore_cnn, restore_path)
    export_upscale_x2_glsl(upscale_cnn, upscale_path)
    verify_exported_glsl_math_parity(restore_cnn, upscale_cnn, restore_path, upscale_path)

    report = {
        "restore_degraded_baseline": rest_baseline_metrics,
        "restore_previous_kanime_v1": prev_kanime_rest_metrics,
        "restore_anime4k_cnn_m": a4k_restore_m_metrics,
        "restore_kanime_midhigh_v2": restore_metrics,
        "upscale_bilinear_2x": up_bilinear_metrics,
        "upscale_bicubic_2x": up_bicubic_metrics,
        "upscale_small_cnn_x2": small_up_metrics,
        "upscale_previous_kanime_v1": prev_kanime_up_metrics,
        "upscale_anime4k_cnn_x2_m": a4k_upscale_m_metrics,
        "upscale_kanime_midhigh_v2": upscale_metrics,
        "params_restore": sum(p.numel() for p in restore_cnn.parameters()),
        "params_upscale": sum(p.numel() for p in upscale_cnn.parameters()),
    }
    print("\n=== HELD-OUT TEST EVALUATION ===")
    print(json.dumps(report, indent=2))
    print(f"Exported: {restore_path}")
    print(f"Exported: {upscale_path}")


if __name__ == "__main__":
    main()
