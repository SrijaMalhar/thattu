"""The labelling prompt, and strict parsing of what each model answers.

Severity follows the BRE Digest 251 damage categories, the standard visual scale surveyors use for
cracks in buildings, so labels from different models are on one shared, citable scale. A photo
without a scale reference cannot give millimetres, so the category is an estimate from appearance.
"""

from __future__ import annotations

import base64
import json
import re
from dataclasses import asdict, dataclass

PATTERNS = ("none", "hairline", "map", "vertical", "horizontal", "diagonal", "stepped", "branching")
SURFACES = ("plaster", "paint", "concrete", "brick", "tile", "stone", "asphalt", "other")

SYSTEM_PROMPT = (
    "You label photos for a building-defect dataset that trains a small on-phone crack detector. "
    "Look only at the image. Answer with ONE JSON object and nothing else, with exactly these keys:\n"
    '  "image_usable": true if the photo shows a building or pavement surface clearly enough to judge, else false\n'
    '  "crack_present": true if at least one real crack is visible (not a tile joint, wire, shadow, stain or edge)\n'
    f'  "crack_pattern": one of {list(PATTERNS)}; "none" when no crack\n'
    '  "severity": integer 0-5, BRE Digest 251 damage category from appearance '
    "(0 hairline under 0.1 mm, 1 fine up to 1 mm, 2 easily seen up to 5 mm, 3 5-15 mm, 4 15-25 mm, 5 over 25 mm); 0 when no crack\n"
    f'  "surface": one of {list(SURFACES)}\n'
    '  "bbox": [x0, y0, x1, y1] tight box around the most important crack, as fractions 0-1 of width and height '
    "from the top-left corner, or null when no crack\n"
    '  "confidence": your confidence in crack_present, 0-1\n'
    "Do not guess beyond what is visible."
)


@dataclass(frozen=True)
class Label:
    image_usable: bool
    crack_present: bool
    crack_pattern: str
    severity: int
    surface: str
    bbox: tuple[float, float, float, float] | None
    confidence: float

    def to_dict(self) -> dict:
        d = asdict(self)
        d["bbox"] = list(self.bbox) if self.bbox else None
        return d


class LabelError(ValueError):
    pass


def sniff_mime(data: bytes) -> str:
    if data[:3] == b"\xff\xd8\xff":
        return "image/jpeg"
    if data[:8] == b"\x89PNG\r\n\x1a\n":
        return "image/png"
    if data[:4] == b"RIFF" and data[8:12] == b"WEBP":
        return "image/webp"
    if data[:6] in (b"GIF87a", b"GIF89a"):
        return "image/gif"
    raise LabelError("Not a JPEG, PNG, WebP or GIF image")


def build_messages(image: bytes, detail: str | None = None) -> list[dict]:
    url = f"data:{sniff_mime(image)};base64,{base64.b64encode(image).decode()}"
    image_part: dict = {"type": "image_url", "image_url": {"url": url}}
    if detail:
        image_part["image_url"]["detail"] = detail
    return [
        {"role": "system", "content": SYSTEM_PROMPT},
        {"role": "user", "content": [{"type": "text", "text": "Label this photo."}, image_part]},
    ]


def build_judge_messages(image: bytes, votes: dict[str, "Label"], detail: str | None = None) -> list[dict]:
    """For a disputed photo: the image plus each model's answer, asking for one final label."""
    msgs = build_messages(image, detail)
    opinions = "\n".join(f"- {m}: {json.dumps(l.to_dict())}" for m, l in votes.items())
    msgs[1]["content"][0]["text"] = (
        "Other labellers disagreed about this photo:\n" + opinions +
        "\nLook carefully, decide for yourself, and give the final label in the same JSON format."
    )
    return msgs


_JSON_BLOCK = re.compile(r"\{.*\}", re.DOTALL)


def _as_bool(v) -> bool:
    if isinstance(v, bool):
        return v
    if isinstance(v, str) and v.strip().lower() in ("true", "yes", "1"):
        return True
    if isinstance(v, str) and v.strip().lower() in ("false", "no", "0"):
        return False
    if isinstance(v, (int, float)):
        return bool(v)
    raise LabelError(f"Not a true/false value: {v!r}")


def parse_label(text: str) -> Label:
    """Parse and validate one model answer. Tolerates code fences and chatter around the JSON."""
    match = _JSON_BLOCK.search(text or "")
    if not match:
        raise LabelError("No JSON object in the answer")
    try:
        d = json.loads(match.group(0))
    except json.JSONDecodeError as e:
        raise LabelError(f"Bad JSON: {e}") from None
    if not isinstance(d, dict):
        raise LabelError("The answer is not a JSON object")
    try:
        usable = _as_bool(d.get("image_usable", True))
        present = _as_bool(d["crack_present"])
    except KeyError:
        raise LabelError("crack_present is missing") from None

    pattern = str(d.get("crack_pattern") or "none").strip().lower()
    if pattern not in PATTERNS:
        pattern = "branching" if present else "none"
    surface = str(d.get("surface") or "other").strip().lower()
    if surface not in SURFACES:
        surface = "other"
    try:
        severity = int(round(float(d.get("severity") or 0)))
    except (TypeError, ValueError):
        severity = 0
    severity = min(5, max(0, severity))
    try:
        confidence = float(d.get("confidence", 0.5))
    except (TypeError, ValueError):
        confidence = 0.5
    confidence = min(1.0, max(0.0, confidence))

    bbox = None
    raw_box = d.get("bbox")
    if present and isinstance(raw_box, (list, tuple)) and len(raw_box) == 4:
        try:
            x0, y0, x1, y1 = (float(v) for v in raw_box)
        except (TypeError, ValueError):
            x0 = y0 = x1 = y1 = 0.0
        if max(x0, y0, x1, y1) > 1.0:  # some models answer in percent
            x0, y0, x1, y1 = (v / 100.0 for v in (x0, y0, x1, y1))
        x0, x1 = sorted((min(1.0, max(0.0, x0)), min(1.0, max(0.0, x1))))
        y0, y1 = sorted((min(1.0, max(0.0, y0)), min(1.0, max(0.0, y1))))
        if x1 - x0 > 0.005 and y1 - y0 > 0.005:
            bbox = (round(x0, 4), round(y0, 4), round(x1, 4), round(y1, 4))

    if not present:
        pattern, severity, bbox = "none", 0, None
    elif pattern == "none":
        pattern = "hairline" if severity == 0 else "branching"
    return Label(usable, present, pattern, severity, surface, bbox, round(confidence, 3))
