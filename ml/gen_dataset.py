#!/usr/bin/env python3
"""Generate synthetic 80x80 chess-square images for a 13-class classifier.

Requires Pillow, NumPy, and CairoSVG (pip install pillow numpy cairosvg).
Piece SVGs are cached in .piece_cache/; generated images go to dataset/<label>/.
"""

from __future__ import annotations

import argparse
import hashlib
import io
import itertools
import random
import urllib.request
from pathlib import Path

import numpy as np
from PIL import Image, ImageEnhance
import cairosvg


PIECE_SETS = ("cburnett", "merida", "alpha", "neo", "classic", "uscf")
PIECES = ("wK", "wQ", "wR", "wB", "wN", "wP", "bK", "bQ", "bR", "bB", "bN", "bP")
LABELS = ("empty", *PIECES)
THEMES = {
    "green": ("#eeeed2", "#769656"),
    "blue": ("#dee3e6", "#8ca2ad"),
    "brown": ("#f0d9b5", "#b58863"),
    "grey": ("#dedede", "#888888"),
    "wood": ("#e8c89c", "#a06a3c"),
}
HIGHLIGHTS = {
    "none": None,
    "selected": (246, 246, 105, 110),
    "last_move": (205, 210, 54, 105),
    "check": (255, 0, 0, 125),
    "legal_move": (20, 85, 30, 75),
}
SIZE = 80
PIECE_CACHE = Path(".piece_cache")
OUTPUT = Path("dataset")


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--samples-per-class", type=int, default=1200)
    parser.add_argument("--seed", type=int, default=1337)
    parser.add_argument("--output", type=Path, default=OUTPUT)
    parser.add_argument("--cache", type=Path, default=PIECE_CACHE)
    args = parser.parse_args()
    if args.samples_per_class < 1:
        parser.error("--samples-per-class must be at least 1")
    return args


def get_piece_set(name: str, cache: Path) -> Path:
    directory = cache / name
    directory.mkdir(parents=True, exist_ok=True)
    for piece in PIECES:
        path = directory / f"{piece}.svg"
        if not path.is_file():
            url = (
                "https://raw.githubusercontent.com/lichess-org/lila/master/"
                f"public/piece/{name}/{piece}.svg"
            )
            request = urllib.request.Request(url, headers={"User-Agent": "chess-analyzer-dataset"})
            with urllib.request.urlopen(request, timeout=30) as response:
                path.write_bytes(response.read())
    return directory


def render_piece(path: Path) -> Image.Image:
    png = cairosvg.svg2png(url=str(path), output_width=SIZE, output_height=SIZE)
    return Image.open(io.BytesIO(png)).convert("RGBA")


def hex_to_rgb(value: str) -> tuple[int, int, int]:
    value = value.removeprefix("#")
    return tuple(int(value[index:index + 2], 16) for index in (0, 2, 4))


def make_square(
    background: tuple[int, int, int],
    piece: Image.Image | None,
    highlight: tuple[int, int, int, int] | None,
) -> Image.Image:
    image = Image.new("RGBA", (SIZE, SIZE), (*background, 255))
    if highlight is not None:
        image.alpha_composite(Image.new("RGBA", (SIZE, SIZE), highlight))
    if piece is not None:
        image.alpha_composite(piece)
    return image.convert("RGB")


def augment(image: Image.Image, rng: random.Random) -> Image.Image:
    image = ImageEnhance.Brightness(image).enhance(rng.uniform(0.82, 1.18))
    image = ImageEnhance.Contrast(image).enhance(rng.uniform(0.82, 1.18))
    if rng.random() < 0.65:
        image = image.rotate(
            rng.uniform(-3.0, 3.0),
            resample=Image.Resampling.BICUBIC,
            fillcolor=(128, 128, 128),
        )
    if rng.random() < 0.65:
        dx, dy = rng.randint(-3, 3), rng.randint(-3, 3)
        shifted = Image.new("RGB", (SIZE, SIZE), (128, 128, 128))
        shifted.paste(image, (dx, dy))
        image = shifted
    if rng.random() < 0.35:
        pixels = np.asarray(image).astype(np.int16)
        noise = np.random.default_rng(rng.randrange(2**32)).normal(0, 3, pixels.shape)
        image = Image.fromarray(np.clip(pixels + noise, 0, 255).astype(np.uint8))
    return image


def main() -> None:
    args = parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    rng = random.Random(args.seed)
    piece_paths = {name: get_piece_set(name, args.cache) for name in PIECE_SETS}
    rendered = {
        (name, piece): render_piece(piece_paths[name] / f"{piece}.svg")
        for name in PIECE_SETS
        for piece in PIECES
    }
    combinations = list(
        itertools.product(PIECE_SETS, THEMES.items(), HIGHLIGHTS.items(), (0, 1))
    )
    rng.shuffle(combinations)
    total = 0

    for label in LABELS:
        class_dir = args.output / label
        class_dir.mkdir(parents=True, exist_ok=True)
        for index in range(args.samples_per_class):
            set_name, (theme_name, colors), (highlight_name, overlay), shade = combinations[
                index % len(combinations)
            ]
            piece_image = None if label == "empty" else rendered[(set_name, label)]
            background = hex_to_rgb(colors[shade])
            square = augment(make_square(background, piece_image, overlay), rng)
            identity = (
                f"{args.seed}|{label}|{set_name}|{theme_name}|"
                f"{highlight_name}|{shade}|{index}"
            )
            filename = hashlib.sha1(identity.encode("utf-8")).hexdigest() + ".png"
            square.save(class_dir / filename, format="PNG")
            total += 1

    print(f"Generated {total} 80x80 images across {len(LABELS)} classes in {args.output}.")


if __name__ == "__main__":
    main()
