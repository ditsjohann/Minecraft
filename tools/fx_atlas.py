"""Procedural VFX sprite atlas (textures/fx/atlas.png): 4 x 8 cells of 128 px, white luminance + alpha, tinted at draw time.

Cells: 0-5 smoke puffs, 6-7 dust, 8-9 fire, 10 soft glow, 11 flare, 12 ring, 13 streak, 14 shock ring, 15 wisp;
the curiosities' own particles: 16 paper crane, 17 bell's sound ring, 18 rust flake, 19 sand grains, 20 mercury bead,
21 four-point star, 22 spore, 23 comet ice shard, 24 honeycomb cell, 25 cog, 26 glass shard, 27 brick chips;
28-31 free.
"""
import numpy as np
from PIL import Image

N = 128


def _noise(seed, res):
    rng = np.random.default_rng(seed)
    g = rng.random((res + 1, res + 1))
    g[-1, :] = g[0, :]
    g[:, -1] = g[:, 0]
    x = np.linspace(0, res, N, endpoint=False)
    i = x.astype(int)
    f = x - i
    f = f * f * (3 - 2 * f)
    a = g[np.ix_(i, i)]
    b = g[np.ix_(i, i + 1)]
    c = g[np.ix_(i + 1, i)]
    d = g[np.ix_(i + 1, i + 1)]
    fx, fy = f[None, :], f[:, None]
    return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy


def fbm(seed, base=4, octaves=5):
    out = np.zeros((N, N))
    amp, tot = 1.0, 0.0
    for o in range(octaves):
        out += _noise(seed + o * 17, base * 2 ** o) * amp
        tot += amp
        amp *= 0.5
    return out / tot


yy, xx = np.mgrid[0:N, 0:N]
U = (xx + 0.5) / N * 2 - 1
V = (yy + 0.5) / N * 2 - 1
R = np.sqrt(U * U + V * V)
A = np.arctan2(V, U)


def smooth(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0, 1)
    return t * t * (3 - 2 * t)


def puff(seed, flat=1.0, grain=0.0):
    """A billowing cumulus puff: a cluster of soft round billows, self-shadowed underneath, eroded edges."""
    rng = np.random.default_rng(seed)
    field = np.zeros((N, N))
    light = np.zeros((N, N))
    for k in range(9):
        a = rng.random() * np.pi * 2
        d = 0.0 if k == 0 else 0.22 + rng.random() * 0.3
        cx, cy = np.cos(a) * d, np.sin(a) * d * flat
        r = (0.58 if k == 0 else 0.3 + rng.random() * 0.16)
        dist = np.sqrt((U - cx) ** 2 + ((V - cy) / flat) ** 2) / r
        blob = np.clip(1 - dist * dist, 0, 1) ** 0.8
        field = np.maximum(field, blob)
        # Each billow lit from above-left: brighter on its own upper side.
        lit = np.clip(0.55 + 0.6 * (-(V - cy) * 0.8 - (U - cx) * 0.3) / r, 0, 1) * blob
        light = np.maximum(light, lit)
    n = fbm(seed + 5, 5)
    edge = field + (n - 0.5) * 0.45
    alpha = smooth(0.02, 0.75, edge) * (0.82 + 0.18 * fbm(seed + 7, 8))
    detail = fbm(seed + 9, 10)
    shade = 0.5 + 0.5 * light + (detail - 0.5) * 0.3
    if grain:
        shade += (fbm(seed + 13, 16) - 0.5) * grain
    return np.clip(shade, 0, 1), np.clip(alpha, 0, 1) * smooth(1.0, 0.82, R)


def fire(seed):
    n = fbm(seed, 3)
    rr = R + (n - 0.5) * 0.45 + np.clip(-V, 0, 1) * 0.12
    alpha = smooth(0.85, 0.3, rr)
    lum = np.clip(smooth(0.7, 0.0, rr) * 0.65 + 0.4 + (fbm(seed + 3, 6) - 0.5) * 0.25, 0, 1)
    return lum, alpha


def glow():
    a = np.exp(-(R / 0.42) ** 2) * smooth(1.0, 0.85, R)
    return np.ones_like(a), a


def flare():
    rays = np.zeros_like(R)
    for k, w in ((0, 0.035), (np.pi / 2, 0.035), (np.pi / 4, 0.02), (-np.pi / 4, 0.02)):
        d = np.abs(U * np.sin(k) - V * np.cos(k))
        rays = np.maximum(rays, np.exp(-(d / w) ** 2) * np.clip(1 - R, 0, 1) ** 1.5)
    core = np.exp(-(R / 0.18) ** 2)
    halo = np.exp(-(R / 0.5) ** 2) * 0.35
    a = np.clip(core + halo + rays * 0.9, 0, 1) * smooth(1.0, 0.9, R)
    return np.ones_like(a), a


def ring():
    a = np.exp(-((R - 0.72) / 0.12) ** 2) * smooth(1.0, 0.92, R)
    return np.ones_like(a), a


def streak():
    a = np.exp(-(U / 0.7) ** 2 - (V / 0.08) ** 2)
    return np.ones_like(a), a


def shock(seed):
    n = fbm(seed, 6)
    a = np.exp(-((R - 0.8 + (n - 0.5) * 0.08) / 0.06) ** 2) * (0.6 + 0.4 * n) + np.exp(-((R - 0.72) / 0.18) ** 2) * 0.25
    return np.ones_like(a), np.clip(a * smooth(1.0, 0.95, R), 0, 1)


def wisp(seed):
    n = fbm(seed, 3)
    band = np.exp(-((V + (n - 0.5) * 0.6) / 0.35) ** 2) * smooth(1.0, 0.6, np.abs(U))
    a = band * (0.4 + 0.6 * fbm(seed + 4, 8))
    lum = 0.7 + 0.3 * smooth(0.5, -0.5, V)
    return np.full_like(a, 1.0) * lum, np.clip(a, 0, 1)


# --------------------------------------------------------------------------- shapes for the curiosities' particles
# Drawn on a 4x supersampled grid and averaged down, so their hard edges are smooth.

SS = 4
_yy, _xx = np.mgrid[0:N * SS, 0:N * SS]
SU = (_xx + 0.5) / (N * SS) * 2 - 1
SV = (_yy + 0.5) / (N * SS) * 2 - 1


def down(a):
    return a.reshape(N, SS, N, SS).mean(axis=(1, 3))


def tri(a, b, c):
    """Mask of the triangle abc (points in -1..1, y down) on the supersampled grid."""
    def side(p, q):
        return (SU - q[0]) * (p[1] - q[1]) - (p[0] - q[0]) * (SV - q[1])
    d1, d2, d3 = side(a, b), side(b, c), side(c, a)
    neg = (d1 < 0) | (d2 < 0) | (d3 < 0)
    pos = (d1 > 0) | (d2 > 0) | (d3 > 0)
    return ~(neg & pos)


def crane():
    """A folded paper crane side on: two wings up, a pointed neck and tail, each facet a shade of its own."""
    lum = np.zeros_like(SU)
    alpha = np.zeros_like(SU)
    facets = [((-0.42, 0.22), (0.42, 0.22), (0.0, 0.5), 0.74),          # belly, the lower fold
              ((-0.42, 0.22), (0.42, 0.22), (0.0, 0.02), 0.9),          # back
              ((-0.3, 0.14), (0.12, 0.1), (-0.12, -0.9), 1.0),          # near wing
              ((0.0, 0.12), (0.34, 0.18), (0.58, -0.72), 0.8),          # far wing
              ((-0.42, 0.22), (-0.24, 0.3), (-0.86, -0.4), 0.95),       # neck
              ((-0.86, -0.4), (-0.8, -0.46), (-0.99, -0.22), 0.7),      # head, beak down
              ((0.24, 0.3), (0.42, 0.22), (0.92, -0.38), 0.84)]         # tail
    for a, b, c, shade in facets:
        m = tri(a, b, c)
        lum = np.where(m, shade, lum)
        alpha = np.where(m, 1.0, alpha)
    # Creases: thin darker lines down the middle of the wings.
    crease = ((np.abs(SV - 0.22) < 0.012) & (np.abs(SU) < 0.42)) | ((np.abs(SU + 0.12 + (SV + 0.4) * 0.12) < 0.012) & (SV < 0.1) & (SV > -0.85))
    lum = np.where(crease & (alpha > 0), lum * 0.75, lum)
    return down(lum), down(alpha)


def toll():
    """A bell's sound ring: a bright ring broken into beats, a fainter one inside it."""
    r, a = np.sqrt(SU * SU + SV * SV), np.arctan2(SV, SU)
    beats = 0.55 + 0.45 * np.cos(a * 12) ** 2
    outer = np.exp(-((r - 0.8) / 0.045) ** 2) * beats
    inner = np.exp(-((r - 0.58) / 0.03) ** 2) * 0.45
    alpha = np.clip(outer + inner, 0, 1)
    return down(np.ones_like(alpha)), down(alpha)


def rust_flake(seed=211):
    """A jagged flake of rust: a ragged outline, pitted, darker in its hollows."""
    rng = np.random.default_rng(seed)
    r, a = np.sqrt(SU * SU + SV * SV), np.arctan2(SV, SU)
    edge = 0.62
    for k in range(1, 7):
        edge = edge + rng.uniform(-0.09, 0.09) / k * np.cos(a * (k + 2) + rng.uniform(0, 6.3))
    mask = (r < edge).astype(float)
    n = np.kron(fbm(seed + 1, 8), np.ones((SS, SS)))
    pits = np.kron(np.clip(1 - np.abs(fbm(seed + 2, 12) - 0.5) * 7, 0, 1), np.ones((SS, SS)))
    lum = (0.55 + 0.45 * n) * (1 - 0.45 * pits) * (0.85 + 0.15 * (-SV))
    return down(lum * mask), down(mask * (0.75 + 0.25 * n))


def sand(seed=223):
    """A loose spray of sand grains: thirty little specks of different sizes and brightness."""
    rng = np.random.default_rng(seed)
    lum = np.zeros((N, N))
    alpha = np.zeros((N, N))
    for _ in range(34):
        ang, d = rng.uniform(0, 6.3), np.sqrt(rng.uniform(0, 1)) * 0.75
        cx, cy, rad = np.cos(ang) * d, np.sin(ang) * d, rng.uniform(0.035, 0.085)
        g = np.exp(-((U - cx) ** 2 + (V - cy) ** 2) / (rad * rad))
        alpha = np.maximum(alpha, g)
        lum = np.where(g > 0.3, np.maximum(lum, rng.uniform(0.7, 1.0) * (0.75 + 0.25 * g)), lum)
    return lum, np.clip(alpha * 1.2, 0, 1)


def bead():
    """A bead of mercury: a round mirror, the sky's band across its upper half, a hot highlight, a dark rim."""
    r = np.sqrt(SU * SU + SV * SV)
    mask = (r < 0.82).astype(float)
    sky = np.exp(-((SV + 0.18) / 0.22) ** 2) * 0.55
    ground = np.clip(SV, 0, 1) * 0.25
    hi = np.exp(-(((SU + 0.3) ** 2 + (SV + 0.38) ** 2) / 0.012))
    rim = np.clip((r - 0.55) / 0.27, 0, 1) ** 2
    lum = np.clip(0.28 + sky + ground + hi * 1.2 - rim * 0.25, 0, 1)
    return down(lum * mask), down(mask)


def star4():
    """A four-point star: two long thin spikes crossing, two shorter diagonal ones, a bright core."""
    du, dv = (SU + SV) * 0.7071, (SU - SV) * 0.7071
    long_ = np.exp(-np.abs(SU) / 0.022 - (SV / 0.9) ** 2) + np.exp(-np.abs(SV) / 0.022 - (SU / 0.9) ** 2)
    short = (np.exp(-np.abs(du) / 0.02 - (dv / 0.4) ** 2) + np.exp(-np.abs(dv) / 0.02 - (du / 0.4) ** 2)) * 0.45
    core = np.exp(-(SU * SU + SV * SV) / 0.012)
    alpha = np.clip(long_ + short + core, 0, 1)
    return down(np.ones_like(alpha)), down(alpha)


def spore(seed=229):
    """A spore: a soft glowing seed with fine hairs radiating from it, each tipped with a bead of light."""
    rng = np.random.default_rng(seed)
    r, a = np.sqrt(SU * SU + SV * SV), np.arctan2(SV, SU)
    alpha = np.exp(-(r / 0.16) ** 2)
    for k in range(13):
        ang = k / 13 * 6.283 + rng.uniform(-0.15, 0.15)
        length = rng.uniform(0.5, 0.78)
        along = SU * np.cos(ang) + SV * np.sin(ang)
        across = -SU * np.sin(ang) + SV * np.cos(ang)
        hair = np.exp(-(across / 0.012) ** 2) * ((along > 0) & (along < length)) * 0.6
        tip = np.exp(-((along - length) ** 2 + across ** 2) / 0.0016)
        alpha = alpha + hair + tip
    return down(np.ones_like(alpha)), down(np.clip(alpha, 0, 1))


def ice_shard():
    """A comet's shard of ice: a long six-sided crystal pointing up, lit down one face, trailing a fading wisp."""
    body = (np.abs(SU) / 0.22 + np.abs(SV + 0.25) / 0.62) < 1
    lit = np.where(SU < 0, 1.0, 0.72) * (0.85 + 0.15 * (-SV))
    edge = np.exp(-(SU / 0.02) ** 2) * 0.3
    tail = np.exp(-(SU / (0.06 + (SV - 0.3) * 0.12)) ** 2) * np.clip((SV - 0.3) / 0.1, 0, 1) * np.clip((1.0 - SV) / 0.6, 0, 1) * 0.55
    alpha = np.clip(body.astype(float) + tail, 0, 1)
    lum = np.where(body, np.clip(lit + edge, 0, 1), 1.0)
    return down(lum), down(alpha)


def hexcell():
    """A cell of honeycomb: a hexagonal wall glowing at its rim, faintly filled, the light thickest in the corners."""
    au, av = np.abs(SU), np.abs(SV)
    d = np.maximum(au * 0.866 + av * 0.5, av)  # pointy-sided hexagon, distance to its edge
    rim = np.exp(-((d - 0.74) / 0.05) ** 2)
    fill = (d < 0.74) * 0.22 * (0.6 + 0.4 * d)
    alpha = np.clip(rim + fill, 0, 1)
    lum = np.clip(0.75 + 0.25 * rim, 0, 1)
    return down(lum), down(alpha)


def cog():
    """A cog: eight square teeth round a rim, a hub with a hole through it, bevelled so it reads as metal."""
    r, a = np.sqrt(SU * SU + SV * SV), np.arctan2(SV, SU)
    teeth = (np.cos(a * 8) > 0.15).astype(float)
    outer = 0.6 + 0.2 * teeth
    mask = ((r < outer) & (r > 0.2)).astype(float)
    spokes = (r < 0.5) & (r > 0.32) & (np.abs(np.sin(a * 3)) > 0.35)
    mask = np.where(spokes, 0.0, mask)
    bevel = 0.7 + 0.3 * np.clip((-SU - SV) * 0.6, -1, 1)
    lum = np.clip(bevel * (0.85 + 0.15 * (r > 0.55)), 0, 1)
    return down(lum * mask), down(mask)


def glass_shard():
    """A shard of glass: a sharp sliver, near clear, bright along its broken edges, a glint at one corner."""
    m = tri((-0.3, 0.85), (0.38, 0.6), (0.05, -0.88)) | tri((-0.3, 0.85), (-0.42, 0.2), (0.05, -0.88))
    body = m.astype(float)
    # Edges: where the mask changes within a few subsamples.
    shifted = np.roll(m, 6, 0) ^ m | np.roll(m, 6, 1) ^ m | np.roll(m, -6, 0) ^ m | np.roll(m, -6, 1) ^ m
    edge = (shifted & m).astype(float)
    glint = np.exp(-(((SU - 0.02) ** 2 + (SV + 0.7) ** 2) / 0.004))
    alpha = np.clip(body * 0.32 + edge * 0.9 + glint, 0, 1)
    return down(np.ones_like(alpha)), down(alpha)


def chips(seed=233):
    """Brick chips: a handful of small square chunks tumbling, each lit on top and shadowed below."""
    rng = np.random.default_rng(seed)
    lum = np.zeros_like(SU)
    alpha = np.zeros_like(SU)
    for _ in range(9):
        cx, cy = rng.uniform(-0.6, 0.6), rng.uniform(-0.6, 0.6)
        s, rot = rng.uniform(0.09, 0.2), rng.uniform(0, 1.57)
        lu = (SU - cx) * np.cos(rot) + (SV - cy) * np.sin(rot)
        lv = -(SU - cx) * np.sin(rot) + (SV - cy) * np.cos(rot)
        m = (np.abs(lu) < s) & (np.abs(lv) < s * rng.uniform(0.6, 1.0))
        shade = np.where(lv < 0, 1.0, 0.68) * rng.uniform(0.75, 1.0)
        lum = np.where(m, shade, lum)
        alpha = np.where(m, 1.0, alpha)
    return down(lum), down(alpha)


def build():
    cells = [puff(11), puff(23), puff(37), puff(41), puff(53, 0.85), puff(67, 0.9),
             puff(71, 0.55, 0.25), puff(83, 0.6, 0.25), fire(91), fire(97),
             glow(), flare(), ring(), streak(), shock(101), wisp(107),
             crane(), toll(), rust_flake(), sand(), bead(), star4(), spore(), ice_shard(),
             hexcell(), cog(), glass_shard(), chips()]
    img = np.zeros((N * 8, N * 4, 4))
    for i, (lum, alpha) in enumerate(cells):
        cx, cy = (i % 4) * N, (i // 4) * N
        img[cy:cy + N, cx:cx + N, 0] = lum
        img[cy:cy + N, cx:cx + N, 1] = lum
        img[cy:cy + N, cx:cx + N, 2] = lum
        img[cy:cy + N, cx:cx + N, 3] = alpha
    return Image.fromarray((np.clip(img, 0, 1) * 255).astype(np.uint8), "RGBA")


def premultiply(img):
    """The same atlas with colour multiplied by alpha, for the effect shader's premultiplied blending."""
    from PIL import Image
    px = img.convert("RGBA").load()
    out = Image.new("RGBA", img.size)
    po = out.load()
    for y in range(img.size[1]):
        for x in range(img.size[0]):
            cr, cg, cb, ca = px[x, y]
            po[x, y] = (cr * ca // 255, cg * ca // 255, cb * ca // 255, ca)
    return out


def write(path):
    img = build()
    img.save(path)
    premultiply(img).save(path.replace("atlas.png", "atlas_pm.png"))
