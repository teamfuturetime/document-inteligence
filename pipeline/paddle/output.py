"""Convert the engine's parallel line arrays to a raw IPC payload."""


def serialize_result(result):
    texts = result["rec_texts"]
    polygons = result["rec_polys"]
    scores = result.get("rec_scores")
    if scores is None:
        scores = [None] * len(texts)
    if len(texts) != len(polygons) or len(texts) != len(scores):
        raise ValueError("Inconsistent Paddle recognition lengths")
    return [
        {
            "text": text,
            "polygon": [[float(x), float(y)] for x, y in polygon],
            "confidence": None if score is None else float(score),
        }
        for text, polygon, score in zip(texts, polygons, scores, strict=True)
    ]
