#!/usr/bin/env python3
"""Separa los ojos de una imagen en capas para el fondo «Mirada (tu imagen)» de Telly.

Uso:  python preparar.py config.json carpeta_de_salida
Necesita: pip install pillow numpy
"""
import json
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageColor, ImageDraw, ImageFilter

W, H = 1920, 1080   # tamaño del fondo
PAD = 50            # margen alrededor de cada ojo
SS = 8              # sobremuestreo para bordes suaves


def mask(size, points, origin, blur):
    """Máscara 0..1 de un polígono dado en px del fondo."""
    m = Image.new("L", (size[0] * SS, size[1] * SS), 0)
    ImageDraw.Draw(m).polygon([((x - origin[0]) * SS, (y - origin[1]) * SS) for x, y in points], fill=255)
    m = m.filter(ImageFilter.GaussianBlur(blur)).resize(size, Image.LANCZOS)
    return np.asarray(m).astype(float) / 255


def draw_iris(radius, color):
    """Iris sencillo: aro oscuro, fibras y pupila, con un halo del mismo color."""
    r = radius * 8
    p = int(r * 1.5)
    yy, xx = np.mgrid[-p:p, -p:p].astype(float)
    d, a = np.hypot(xx, yy) / r, np.arctan2(yy, xx)
    k = np.clip(1 - abs(d - 0.45) * 0.6, 0, 1) * (0.93 + 0.07 * np.sin(a * 41 + np.sin(a * 13) * 2))
    rgb = np.array(ImageColor.getrgb(color), float)[None, None] * k[..., None]
    rgb[d > 1] = np.array(ImageColor.getrgb(color), float) * 0.8
    alpha = np.where(d <= 1, 1, np.clip(1 - (d - 1) / 0.5, 0, 1) ** 2 * 0.3)
    img = Image.fromarray(np.dstack([rgb, alpha * 255]).clip(0, 255).astype("uint8"), "RGBA")
    g, dark = ImageDraw.Draw(img), (10, 8, 12, 255)
    g.ellipse([p - r, p - r, p + r, p + r], outline=dark, width=int(r * 0.09))
    g.ellipse([p - r * 0.36, p - r * 0.36, p + r * 0.36, p + r * 0.36], fill=dark)
    g.ellipse([p - r * 0.48, p - r * 0.46, p - r * 0.24, p - r * 0.28], fill=(255, 255, 255, 215))
    return img


def eye_white(opening, h, w):
    """Blanco del ojo, con la sombra del párpado arriba."""
    m = opening > 0.5
    if not m.any():
        sys.exit("Una abertura («opening») quedó vacía o fuera de la imagen.")
    y = np.arange(h)[:, None] * np.ones((1, w))
    top = np.where(m.any(0), m.argmax(0), 0)[None]
    bottom = np.where(m.any(0), h - m[::-1].argmax(0), 1)[None]
    f = np.clip((y - top) / np.maximum(bottom - top, 8), 0, 1)
    s = np.clip((f - 0.36) / 0.12, 0, 1)
    s = s * s * (3 - 2 * s)
    xs = np.where(m.any(0))[0]
    q = (np.arange(w) - xs[0]) / max(xs[-1] - xs[0], 1)
    v = (44 + 58 * s) * (0.55 + 0.45 * np.clip(np.minimum(q, 1 - q) / 0.14, 0, 1))[None]
    return np.dstack([v, v * 0.97, v])


def main(config_path, out_dir):
    cfg_path, out = Path(config_path), Path(out_dir)
    cfg = json.loads(cfg_path.read_text(encoding="utf-8"))
    out.mkdir(parents=True, exist_ok=True)

    # Escala la imagen para cubrir la pantalla; «top» elige qué parte se recorta por arriba.
    src = Image.open(cfg_path.parent / cfg["image"]).convert("RGB")
    k = max(W / src.width, H / src.height)
    big = src.resize((round(src.width * k), round(src.height * k)), Image.LANCZOS)
    cx = (big.width - W) // 2
    cy = min(round(cfg.get("top", 0) * k), big.height - H)
    original = np.asarray(big.crop((cx, cy, cx + W, cy + H))).astype(float)
    base = original.copy()
    at = lambda p: (p[0] * k - cx, p[1] * k - cy)

    # Oscurece hacia abajo y detrás del reloj para que las apps y los textos se lean.
    yy, xx = np.linspace(0, 1, H)[:, None], np.arange(W)[None]
    dim = (0.96 - 0.50 * np.clip((yy - 0.36) / 0.40, 0, 1)) * (
        1 - 0.5 * np.exp(-(((xx - 250) / 260) ** 2) - ((yy * H - 120) / 120) ** 2))

    eyes = []
    for i, e in enumerate(cfg["eyes"]):
        opening = [at(p) for p in e["opening"]]
        x0, y0 = (int(min(p[a] for p in opening)) - PAD for a in (0, 1))
        w, h = (int(max(p[a] for p in opening)) + PAD - o for a, o in ((0, x0), (1, y0)))
        if x0 < 0 or y0 < 0 or x0 + w > W or y0 + h > H:
            sys.exit(f"El ojo {i} está demasiado cerca de la orilla; cambia «top» o la imagen.")
        hole = mask((w, h), opening, (x0, y0), 5)
        box = (slice(y0, y0 + h), slice(x0, x0 + w))
        base[box] = base[box] * (1 - hole[..., None]) + eye_white(hole, h, w) * hole[..., None]
        # Los mechones quedan por delante del iris.
        for strand in e.get("hair", []):
            hole = hole * (1 - mask((w, h), [at(p) for p in strand], (x0, y0), 6))
        lid = np.dstack([original[box] * dim[box][..., None], (1 - hole) * 255])
        Image.fromarray(lid.clip(0, 255).astype("uint8"), "RGBA").save(out / f"lid{i}.png")

        radius = e["radius"] * k
        iris = Image.open(cfg_path.parent / e["iris"]).convert("RGBA") if "iris" in e else draw_iris(radius, e.get("color", "#3E8C93"))
        # La imagen del iris mide 3 radios de alto (incluye el halo).
        ih = radius * 3
        iw = ih * iris.width / iris.height
        iris.resize((round(iw * 2), round(ih * 2)), Image.LANCZOS).save(out / f"iris{i}.png")

        ow, oh = w - 2 * PAD, h - 2 * PAD
        scaled = lambda key, default: [v * k for v in e[key]] if key in e else default
        right = scaled("right", [ow * 0.25, 0])
        eyes.append({
            "lid": [x0, y0, w, h], "iris": [iw, ih], "center": list(at(e["center"])),
            "right": right, "left": scaled("left", right), "down": e["down"] * k if "down" in e else oh * 0.13,
        })

    Image.fromarray((base * dim[..., None]).clip(0, 255).astype("uint8")).save(out / "base.jpg", quality=94)
    result = {key: cfg[key] for key in ("rain", "glow", "swirl", "swirlEye") if key in cfg}
    (out / "gaze.json").write_text(json.dumps({**result, "eyes": eyes}, indent=1), encoding="utf-8")
    preview(out, eyes)
    print(f"Listo: {out}  (revisa vista-previa.png)")


def preview(out, eyes):
    """Los ojos mirando a la izquierda, al centro y a la derecha."""
    sheet = Image.new("RGB", (W // 2, H // 2 * 3))
    for n, look in enumerate([(480, 880), (960, 880), (1440, 880)]):
        frame = Image.open(out / "base.jpg").convert("RGBA")
        for i, e in enumerate(eyes):
            dx, dy = look[0] - e["center"][0], look[1] - e["center"][1]
            g = 1 / (math.hypot(dx, dy) + 220)
            side = e["left"] if dx < 0 else e["right"]
            x = e["center"][0] + side[0] * dx * g - e["iris"][0] / 2
            y = e["center"][1] + side[1] * dx * g + e["down"] * dy * g - e["iris"][1] / 2
            iris = Image.open(out / f"iris{i}.png").resize([round(v) for v in e["iris"]], Image.LANCZOS)
            lid = Image.open(out / f"lid{i}.png")
            patch = Image.new("RGBA", lid.size)
            patch.paste(iris, (round(x - e["lid"][0]), round(y - e["lid"][1])))
            frame.alpha_composite(patch, tuple(e["lid"][:2]))
            frame.alpha_composite(lid, tuple(e["lid"][:2]))
        sheet.paste(frame.convert("RGB").resize((W // 2, H // 2)), (0, H // 2 * n))
    sheet.save(out / "vista-previa.png")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2])
