"""Load only the bundled, hash-checked Noto fonts and their fixed cmap coverage."""

import hashlib
import json
from dataclasses import dataclass
from importlib.resources import files
from io import BytesIO

from PIL import ImageFont


class PngFontError(ValueError):
    """A required bundled font cannot be used without changing report content."""


@dataclass(frozen=True)
class FontFace:
    font: ImageFont.FreeTypeFont
    size: int
    coverage: frozenset[int]

    def check(self, text: str) -> None:
        if any(ord(char) not in self.coverage for char in text):
            raise PngFontError("PNG text contains a glyph unavailable in the bundled font")


def _read_bytes(name: str) -> bytes:
    return files("docintel.exporting").joinpath("fonts", name).read_bytes()


def load_fonts() -> dict[str, FontFace]:
    """Use identical in-memory font instances during measurement and drawing."""
    try:
        manifest = json.loads(_read_bytes("manifest.json"))
        loaded = {}
        for style in ("regular", "bold"):
            record = manifest["fonts"][style]
            payload = _read_bytes(f"NotoSans-{style.title()}.ttf")
            if hashlib.sha256(payload).hexdigest() != record["sha256"]:
                raise PngFontError("Bundled PNG font hash does not match its manifest")
            coverage = frozenset(
                cp for first, last in record["unicode_ranges"] for cp in range(first, last + 1)
            )
            loaded[style] = payload, coverage
        result = {}
        for role, style, size in (
            ("title", "bold", 48),
            ("label", "bold", 32),
            ("value", "regular", 32),
            ("metadata", "regular", 24),
        ):
            payload, coverage = loaded[style]
            font = ImageFont.truetype(BytesIO(payload), size)
            if font.getname() != ("Noto Sans", style.title()):
                raise PngFontError("Bundled PNG font name does not match")
            result[role] = FontFace(font, size, coverage)
        return result
    except (OSError, ValueError, KeyError, TypeError) as exc:
        raise PngFontError("Bundled PNG fonts are unavailable or invalid") from exc
