"""Raw, line-level Paddle recognition result; no domain field mapping here."""

from typing import Annotated

from pydantic import Field

from document_pipeline.models import Model, Score

Coordinate = Annotated[float, Field(allow_inf_nan=False)]
Point = tuple[Coordinate, Coordinate]


class PaddleLine(Model):
    text: str = Field(min_length=1)
    polygon: tuple[Point, Point, Point, Point]
    confidence: Score | None


class PaddleResult(Model):
    lines: tuple[PaddleLine, ...]
    versions: dict[str, str]
