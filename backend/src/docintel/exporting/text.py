"""Reversible presentation encoding shared by document export formats."""


def encode_text(value: str) -> str:
    fragments = []
    for char in value:
        code = ord(char)
        if 0xD800 <= code <= 0xDFFF:
            raise ValueError("Export text contains an invalid Unicode surrogate")
        if char == "\\":
            fragments.append("\\\\")
        elif code <= 0x1F or 0x7F <= code <= 0x9F or code in (0xFFFE, 0xFFFF):
            fragments.append(f"\\u{code:04X}")
        else:
            fragments.append(char)
    return "".join(fragments)
