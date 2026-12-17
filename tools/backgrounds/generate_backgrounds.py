"""Generates the app's 24 theme backgrounds.

Each theme is drawn from scratch by the code below. The only thing taken from Paymaster 9.5's
themes is a small set of colours per theme (sampled averages, listed in PALETTES), so the app
offers the same colour moods without containing any of Paymaster's images.

Usage:  python3 tools/backgrounds/generate_backgrounds.py
Output: app/src/main/res/drawable-nodpi/pm_bg_<theme>.webp  (1080x1920) and a 120x214 preview each.
Needs:  numpy, opencv-python (pip install numpy opencv-python-headless)
"""
import math
import os

import cv2
import numpy as np

W, H = 1080, 1920
ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".."))
OUT = os.path.join(ROOT, "app/src/main/res/drawable-nodpi")

# top, bottom, then three dominant colours
PALETTES = {
    "GREEN": ["#447d69", "#305574", "#2b5979", "#447d6b", "#345c66"],
    "LIME": ["#275218", "#668226", "#275218", "#48701d", "#6d8729"],
    "BLUE": ["#125586", "#1b6091", "#146da2", "#124979", "#2f94c6"],
    "TURQUOISE": ["#1553bc", "#1655c7", "#1c6dd1", "#2e92df", "#1146bb"],
    "VIOLET": ["#5b46a6", "#7665ad", "#4d55aa", "#784aa6", "#9168ae"],
    "DENIM": ["#275782", "#76698f", "#456891", "#746b90", "#254f79"],
    "FLAME": ["#bd542a", "#b83f32", "#b43f2e", "#ca602f", "#df8e36"],
    "MOTION": ["#060a65", "#720832", "#0d0c6f", "#6f0937", "#4e0f6f"],
    "WAVES": ["#844371", "#8f476b", "#803f6b", "#b35e7c", "#dc9c94"],
    "RADIAL_BRONZE": ["#7a4665", "#7a4e2f", "#7d4c2b", "#6e3c42", "#7d4a6b"],
    "RADIAL_CERULEAN": ["#5d6a96", "#3e4e82", "#3f5089", "#5c6a96", "#424b6b"],
    "RADIAL_EGGPLANT": ["#4f5d77", "#493d6b", "#47406d", "#52627b", "#3a375f"],
    "RADIAL_INDIGO": ["#514d8b", "#452a74", "#48307b", "#515291", "#382b67"],
    "RADIAL_PLUM": ["#7a4665", "#774661", "#79445d", "#69354d", "#7b4c73"],
    "RADIAL_REDVIOLET": ["#7a4a5f", "#683f51", "#6a4053", "#7e4c63", "#5b3748"],
    "RADIAL_STEELBLUE": ["#4a557a", "#3f4868", "#404a6a", "#4c587e", "#38405c"],
    "DARK_1": ["#3a3d40", "#35373a", "#3e4043", "#505255", "#2e3033"],
    "DARK_2": ["#292a2a", "#292a2a", "#313232", "#434545", "#191b1b"],
    "DARK_3": ["#2b2d2f", "#26292a", "#35383a", "#1f2223", "#54585c"],
    "DARK_4": ["#414241", "#434443", "#565655", "#434342", "#151718"],
    "DARK_5": ["#4e5154", "#4b4e51", "#4f5254", "#5e6264", "#383a3d"],
    "DARK_6": ["#4e4e4e", "#525353", "#535454", "#606060", "#404142"],
    "DARK_7": ["#404142", "#3d3e3f", "#414243", "#5c5c5b", "#2a2b2d"],
    "DARK_8": ["#525458", "#434448", "#4f5055", "#38393d", "#676a6f"],
}


def bgr(hexs):
    h = hexs.lstrip("#")
    return np.array([int(h[4:6], 16), int(h[2:4], 16), int(h[0:2], 16)], np.float32)


def vertical(top, bottom, w=W, h=H):
    t = np.linspace(0, 1, h, dtype=np.float32)[:, None, None]
    return np.broadcast_to(top * (1 - t) + bottom * t, (h, w, 3)).copy()


def shade(c, f):
    return np.clip(c * f, 0, 255)


def glow(img, cx, cy, radius, col, strength):
    h, w = img.shape[:2]
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    a = np.clip(1 - np.hypot(xx - cx, yy - cy) / radius, 0, 1) ** 2 * strength
    return img * (1 - a[..., None]) + col * a[..., None]


def discs(pal, seed):
    """Two groups of nested translucent discs over the theme gradient: a light one near the top
    and a darker one lower down, each slightly softened."""
    r = np.random.default_rng(seed)
    sw, sh = W // 2, H // 2
    img = vertical(pal[0], pal[1], sw, sh)
    groups = [
        (r.uniform(0.15, 0.45) * sw, r.uniform(0.08, 0.22) * sh, r.uniform(0.55, 0.72) * sw, shade(pal[0], 1.2)),
        (r.uniform(0.3, 0.7) * sw, r.uniform(0.68, 0.82) * sh, r.uniform(0.55, 0.72) * sw, shade(pal[1], 0.9)),
    ]
    for cx, cy, base, col in groups:
        for k in range(8):
            layer = img.copy()
            rad = int(base * (1 - k * 0.11))
            cv2.circle(layer, (int(cx), int(cy)), rad, shade(col, 1.0 + 0.03 * k).tolist(), -1, cv2.LINE_AA)
            img = cv2.addWeighted(layer, 0.22, img, 0.78, 0)
    for _ in range(4):
        layer = img.copy()
        cv2.circle(layer, (int(r.uniform(0.6, 1.1) * sw), int(r.uniform(0.3, 1.0) * sh)), int(r.uniform(0.25, 0.45) * sw),
                   shade(pal[2 + r.integers(0, 3)], 1.1).tolist(), -1, cv2.LINE_AA)
        img = cv2.addWeighted(layer, 0.10, img, 0.90, 0)
    img = cv2.GaussianBlur(img, (0, 0), 1.4)
    img = cv2.resize(img, (W, H), interpolation=cv2.INTER_CUBIC)
    # a touch of grain stops banding in smooth gradients
    return img + np.random.default_rng(seed + 99).normal(0, 1.6, (H, W, 1)).astype(np.float32)


def grain(pal, seed):
    r = np.random.default_rng(seed)
    img = discs(pal, seed) * 0.5 + vertical(pal[0], pal[1]) * 0.5
    img = glow(img, W * 0.65, H * 0.55, W * 0.9, shade(pal[4], 1.2), 0.45)
    noise = r.normal(0, 4, (H, W, 1)).astype(np.float32)
    specks = (r.random((H, W, 1)) > 0.9985).astype(np.float32) * 70
    return img + noise + cv2.GaussianBlur(specks, (0, 0), 1.0)[..., None] * 1.5


def facets(pal, seed, n=150):
    """Low-poly triangles shaded around the theme gradient."""
    r = np.random.default_rng(seed)
    pts = [(0, 0), (W - 1, 0), (0, H - 1), (W - 1, H - 1)]
    pts += [(int(r.uniform(0, W)), 0) for _ in range(5)] + [(int(r.uniform(0, W)), H - 1) for _ in range(5)]
    pts += [(0, int(r.uniform(0, H))) for _ in range(8)] + [(W - 1, int(r.uniform(0, H))) for _ in range(8)]
    pts += [(int(r.uniform(0, W)), int(r.uniform(0, H))) for _ in range(n)]
    sub = cv2.Subdiv2D((0, 0, W, H))
    for p in pts:
        sub.insert((float(p[0]), float(p[1])))
    grad = vertical(pal[0], pal[1])
    img = grad.copy()
    for t in sub.getTriangleList():
        tri = np.array([[t[0], t[1]], [t[2], t[3]], [t[4], t[5]]], np.int32)
        if (tri < -1).any() or (tri[:, 0] > W).any() or (tri[:, 1] > H).any():
            continue
        cx, cy = int(np.clip(tri[:, 0].mean(), 0, W - 1)), int(np.clip(tri[:, 1].mean(), 0, H - 1))
        mix = pal[2 + r.integers(0, 3)]
        col = grad[cy, cx] * 0.7 + mix * 0.3
        col = shade(col, r.uniform(0.86, 1.16))
        cv2.fillConvexPoly(img, tri, col.tolist(), cv2.LINE_AA)
    img = glow(img, W * r.uniform(0.3, 0.7), H * r.uniform(0.2, 0.5), W * 0.8, shade(pal[4], 1.15), 0.35)
    return cv2.GaussianBlur(img, (0, 0), 0.8)


def streaks(pal, seed):
    r = np.random.default_rng(seed)
    yy, xx = np.mgrid[0:H, 0:W].astype(np.float32)
    t = np.clip((xx / W * 0.45 + yy / H * 0.75) / 1.2, 0, 1)[..., None]
    img = pal[0] * (1 - t) + pal[1] * t
    glow = np.zeros((H // 2, W // 2), np.float32)
    for _ in range(40):
        x0 = r.uniform(-0.3, 1.0) * W / 2
        y0 = r.uniform(0, 1) * H / 2
        L = r.uniform(0.3, 0.9) * W / 2
        a = math.radians(-58 + r.uniform(-4, 4))
        cv2.line(glow, (int(x0), int(y0)), (int(x0 + L * math.cos(a)), int(y0 + L * math.sin(a))), float(r.uniform(0.2, 1.0)), int(r.uniform(2, 9)), cv2.LINE_AA)
    k = np.zeros((41, 41), np.float32)
    cv2.line(k, (0, 40), (40, 0), 1.0, 1)
    glow = cv2.filter2D(glow, -1, k / k.sum())
    glow = cv2.resize(cv2.GaussianBlur(glow, (0, 0), 3), (W, H))[..., None]
    return img + glow * shade(pal[4], 1.6) * 0.55


def waves(pal, seed):
    """Soft bands of light flowing across a warm gradient, with a bright bloom and sparks."""
    r = np.random.default_rng(seed)
    sw, sh = W // 2, H // 2
    img = vertical(pal[0], pal[1], sw, sh)
    img = glow(img, sw * 0.35, sh * 0.45, sw * 1.1, shade(pal[4], 1.15), 0.75)
    yy, xx = np.mgrid[0:sh, 0:sw].astype(np.float32)
    light = np.zeros((sh, sw), np.float32)
    for _ in range(9):
        amp = r.uniform(40, 120)
        freq = r.uniform(0.3, 0.8) * 2 * math.pi / sw
        ph = r.uniform(0, 2 * math.pi)
        x0 = r.uniform(0.1, 0.9) * sw
        d = xx - (x0 + amp * np.sin(yy * freq + ph))
        light += np.exp(-(d / r.uniform(14, 40)) ** 2) * r.uniform(0.12, 0.3)
    for _ in range(90):
        cv2.circle(light, (int(r.uniform(0, sw)), int(r.uniform(0, sh))), 1, float(r.uniform(0.3, 0.9)), -1, cv2.LINE_AA)
    light = cv2.GaussianBlur(light, (0, 0), 2.0)[..., None]
    img = img + shade(pal[4], 1.3) * 0.55 * light
    return cv2.resize(img, (W, H), interpolation=cv2.INTER_CUBIC)


def texture(pal, seed, kind):
    """Grey surfaces: a height map lit from the top-left, like embossed material."""
    r = np.random.default_rng(seed)
    sw, sh = W // 2, H // 2
    yy, xx = np.mgrid[0:sh, 0:sw].astype(np.float32)

    def noise(scale):
        n = r.normal(0, 1, (sh // scale + 2, sw // scale + 2)).astype(np.float32)
        return cv2.resize(n, (sw, sh), interpolation=cv2.INTER_CUBIC)

    if kind == 0:   # swirls
        h = np.sin(noise(40) * 3 + noise(12) * 1.5)
    elif kind == 1:  # radiating fibres
        ang = np.arctan2(yy - sh / 2, xx - sw / 2)
        h = np.sin(ang * 90 + noise(20) * 4) * 0.6 + noise(6) * 0.3
    elif kind == 2:  # ornament rings
        h = np.zeros((sh, sw), np.float32)
        for _ in range(26):
            cx, cy, rad = r.uniform(0, sw), r.uniform(0, sh), r.uniform(10, 70)
            d = np.hypot(xx - cx, yy - cy)
            h += np.sin(d / 3.0) * np.exp(-(d / rad) ** 2)
        h += noise(10) * 0.25
    elif kind == 3:  # concentric ripples
        h = np.zeros((sh, sw), np.float32)
        for _ in range(12):
            cx, cy = r.uniform(0, sw), r.uniform(0, sh)
            d = np.hypot(xx - cx, yy - cy)
            h += np.sin(d / 5.0) * np.exp(-d / 120)
    elif kind == 4:  # fine stone
        h = noise(3) * 0.6 + noise(15) * 0.6
    elif kind == 5:  # cracks
        h = noise(25) * 0.3 + noise(2) * 0.15
        for _ in range(30):
            p = np.array([r.uniform(0, sw), r.uniform(0, sh)])
            heading = r.uniform(0, 2 * math.pi)
            for _ in range(40):
                heading += r.normal(0, 0.35)
                q = p + 6 * np.array([math.cos(heading), math.sin(heading)])
                cv2.line(h, (int(p[0]), int(p[1])), (int(q[0]), int(q[1])), -1.5, 1, cv2.LINE_AA)
                p = q
    elif kind == 6:  # clouds
        h = noise(60) * 1.2 + noise(18) * 0.4 + noise(5) * 0.1
    else:            # woven
        h = np.sin(xx / 4 + noise(30) * 2) * np.sin(yy / 4 + noise(30) * 2) + noise(8) * 0.3
    h = cv2.GaussianBlur(h.astype(np.float32), (0, 0), 0.8)
    gx = cv2.Sobel(h, cv2.CV_32F, 1, 0, ksize=3)
    gy = cv2.Sobel(h, cv2.CV_32F, 0, 1, ksize=3)
    lit = np.clip(0.5 - (gx + gy) * 0.6, 0, 1)
    lit = np.clip(lit + noise(1)[: sh, : sw] * 0.06, 0, 1)
    vig = 1 - 0.55 * (((xx / sw) - 0.5) ** 2 + ((yy / sh) - 0.5) ** 2) * 2
    base = vertical(pal[0], pal[1], sw, sh)
    img = base * (0.35 + 1.5 * lit[..., None]) * vig[..., None]
    return cv2.resize(img, (W, H), interpolation=cv2.INTER_CUBIC)


def render(name, i):
    pal = [bgr(c) for c in PALETTES[name]]
    if name == "GREEN" or name.startswith("RADIAL_"):
        return discs(pal, 11 + i)
    if name == "LIME":
        return grain(pal, 11 + i)
    if name in ("BLUE", "TURQUOISE", "VIOLET", "DENIM"):
        return facets(pal, 11 + i, n={"VIOLET": 90, "DENIM": 120}.get(name, 160))
    if name == "MOTION":
        return streaks(pal, 11 + i)
    if name in ("FLAME", "WAVES"):
        return waves(pal, 11 + i)
    return texture(pal, 11 + i, int(name.split("_")[1]) - 1)


def main():
    os.makedirs(OUT, exist_ok=True)
    for i, name in enumerate(PALETTES):
        img = np.clip(render(name, i), 0, 255).astype(np.uint8)
        base = os.path.join(OUT, "pm_bg_" + name.lower())
        cv2.imwrite(base + ".webp", img, [cv2.IMWRITE_WEBP_QUALITY, 80])
        cv2.imwrite(base + "_thumb.webp", cv2.resize(img, (120, 214), interpolation=cv2.INTER_AREA), [cv2.IMWRITE_WEBP_QUALITY, 85])
        print(name, os.path.getsize(base + ".webp") // 1024, "KB")


if __name__ == "__main__":
    main()
