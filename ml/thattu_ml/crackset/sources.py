"""Openly licensed crack photos, each with its licence and author recorded.

Sources:
  commons    Wikimedia Commons file search. Real-world walls, floors and slabs, licence per file;
             only CC0, public domain, CC BY and CC BY-SA files are kept.
  sdnet2018  SDNET2018 (Utah State University, CC BY 4.0): 56,000+ 256x256 crops of cracked and
             uncracked concrete decks, walls and pavements. Folder names give ground truth, which
             lets us score each model's accuracy.
  folder     A local folder (for example the METU "Concrete Crack Images for Classification" set,
             CC BY 4.0) with a licence.json describing it. crack/ positive/ no_crack/ negative/
             subfolders give ground truth.

Every downloader takes an injectable `fetch(url) -> bytes`, so tests need no network.
"""

from __future__ import annotations

import hashlib
import html
import json
import random
import re
import urllib.parse
import urllib.request
import zipfile
from dataclasses import asdict, dataclass, field
from pathlib import Path
from typing import Callable, Iterator

Fetch = Callable[[str], bytes]

USER_AGENT = "crack-dataset-builder/1.0 (research; python-urllib)"
COMMONS_API = "https://commons.wikimedia.org/w/api.php"
COMMONS_QUERIES = (
    "cracked wall",
    "crack in wall",
    "wall crack plaster",
    "concrete crack",
    "cracked concrete floor",
    "cracked tiles",
    "crack ceiling",
    "masonry crack",
)
SDNET_URL = "https://digitalcommons.usu.edu/context/all_datasets/article/1047/type/native/viewcontent"
SDNET_CITATION = {
    "licence": "CC BY 4.0",
    "licence_url": "https://creativecommons.org/licenses/by/4.0/",
    "author": "Maguire, M., Dorafshan, S., & Thomas, R. J. (2018), Utah State University",
    "source_url": "https://doi.org/10.15142/T3TD19",
}
SDNET_TRUTH = {"CD": True, "CP": True, "CW": True, "UD": False, "UP": False, "UW": False}
FOLDER_TRUTH = {"crack": True, "cracked": True, "positive": True, "no_crack": False, "uncracked": False,
                "negative": False, "nocrack": False}
IMAGE_SUFFIXES = {".jpg", ".jpeg", ".png", ".webp"}
MAX_IMAGE_BYTES = 4_000_000


@dataclass
class ImageItem:
    id: str
    source: str
    title: str
    licence: str
    licence_url: str
    author: str
    source_url: str
    truth: bool | None = None
    data: bytes = field(default=b"", repr=False)

    def manifest(self) -> dict:
        d = asdict(self)
        d.pop("data")
        d["bytes"] = len(self.data)
        return d


def image_id(source: str, data: bytes) -> str:
    return f"{source}-{hashlib.sha1(data).hexdigest()[:12]}"


def default_fetch(url: str, timeout: float = 120.0) -> bytes:
    req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(req, timeout=timeout) as res:
        return res.read()


# ---------- licences ----------

_OPEN = re.compile(r"^(cc0|cc[- ]zero|public domain|pd\b|pd-|cc[- ]by([- ]sa)?([- ]\d(\.\d)?)?( [a-z]{2,})?$)", re.I)
_CLOSED = re.compile(r"\b(nc|nd|non[- ]?commercial|no[- ]?deriv|fair use|all rights reserved)\b", re.I)


def is_open_licence(short_name: str) -> bool:
    """True for CC0, public domain, CC BY and CC BY-SA (any version or port). False for NC, ND and the rest."""
    name = (short_name or "").strip()
    return bool(name) and not _CLOSED.search(name) and bool(_OPEN.match(name))


def strip_html(text: str) -> str:
    return re.sub(r"\s+", " ", html.unescape(re.sub(r"<[^>]+>", " ", text or ""))).strip()


# ---------- Wikimedia Commons ----------

def commons_items(limit: int, fetch: Fetch = default_fetch, queries=COMMONS_QUERIES, thumb_width: int = 768,
                  per_page: int = 50) -> Iterator[ImageItem]:
    seen: set[str] = set()
    yielded = 0
    for query in queries:
        cont: dict = {}
        while yielded < limit:
            params = {
                "action": "query", "format": "json", "formatversion": "2",
                "generator": "search", "gsrsearch": f"filetype:bitmap {query}", "gsrnamespace": "6",
                "gsrlimit": str(per_page), "prop": "imageinfo",
                "iiprop": "url|mime|extmetadata", "iiurlwidth": str(thumb_width),
                "iiextmetadatafilter": "LicenseShortName|LicenseUrl|Artist|Credit",
                **cont,
            }
            data = json.loads(fetch(COMMONS_API + "?" + urllib.parse.urlencode(params)))
            for page in (data.get("query") or {}).get("pages", []):
                title = page.get("title", "")
                info = (page.get("imageinfo") or [{}])[0]
                meta = info.get("extmetadata") or {}
                licence = strip_html((meta.get("LicenseShortName") or {}).get("value", ""))
                if title in seen or info.get("mime") not in ("image/jpeg", "image/png", "image/webp"):
                    continue
                seen.add(title)
                if not is_open_licence(licence):
                    continue
                url = info.get("thumburl") or info.get("url")
                if not url:
                    continue
                try:
                    blob = fetch(url)
                except Exception:  # one broken file never sinks the run
                    continue
                if not blob or len(blob) > MAX_IMAGE_BYTES:
                    continue
                author = strip_html((meta.get("Artist") or {}).get("value", "")) or \
                    strip_html((meta.get("Credit") or {}).get("value", "")) or "Unknown"
                yield ImageItem(
                    id=image_id("commons", blob), source="commons", title=title, licence=licence,
                    licence_url=(meta.get("LicenseUrl") or {}).get("value", ""), author=author[:200],
                    source_url=info.get("descriptionurl", ""), truth=None, data=blob,
                )
                yielded += 1
                if yielded >= limit:
                    return
            if "continue" not in data:
                break
            cont = {k: v for k, v in data["continue"].items()}


# ---------- SDNET2018 ----------

def sdnet_truth(path: str) -> bool | None:
    for part in reversed(Path(path).parts[:-1]):
        if part.upper() in SDNET_TRUTH:
            return SDNET_TRUTH[part.upper()]
    return None


def ensure_download(url: str, dest: Path, fetch: Fetch = default_fetch) -> Path:
    if dest.exists() and dest.stat().st_size > 0:
        return dest
    dest.parent.mkdir(parents=True, exist_ok=True)
    tmp = dest.with_suffix(dest.suffix + ".part")
    tmp.write_bytes(fetch(url))
    tmp.replace(dest)
    return dest


def balanced_sample(entries: list[tuple[str, bool | None]], limit: int, seed: int) -> list[tuple[str, bool | None]]:
    """Half cracked, half not (when both exist), in a seeded, repeatable order."""
    rng = random.Random(seed)
    pos = sorted(e for e in entries if e[1] is True)
    neg = sorted(e for e in entries if e[1] is False)
    rng.shuffle(pos)
    rng.shuffle(neg)
    half = limit // 2
    take_pos = min(len(pos), max(half, limit - len(neg)))
    picked = pos[:take_pos] + neg[: limit - take_pos]
    rng.shuffle(picked)
    return picked


def zip_items(zip_path: Path, source: str, citation: dict, truth_of, limit: int, seed: int) -> Iterator[ImageItem]:
    with zipfile.ZipFile(zip_path) as zf:
        entries = [(n, truth_of(n)) for n in zf.namelist()
                   if Path(n).suffix.lower() in IMAGE_SUFFIXES and not n.startswith("__MACOSX")]
        for name, truth in balanced_sample([e for e in entries if e[1] is not None], limit, seed):
            blob = zf.read(name)
            yield ImageItem(id=image_id(source, blob), source=source, title=name, truth=truth, data=blob, **citation)


def sdnet_items(limit: int, cache_dir: Path, seed: int = 7, fetch: Fetch = default_fetch,
                url: str = SDNET_URL) -> Iterator[ImageItem]:
    path = ensure_download(url, Path(cache_dir) / "SDNET2018.zip", fetch)
    if not zipfile.is_zipfile(path):
        path.unlink()  # a login page or a cut-off download: never cache it
        raise zipfile.BadZipFile(f"{url} did not return the SDNET2018 zip")
    yield from zip_items(path, "sdnet2018", SDNET_CITATION, sdnet_truth, limit, seed)


# ---------- local folder ----------

def folder_truth(path: Path) -> bool | None:
    for part in reversed(path.parts[:-1]):
        key = part.lower().replace("-", "_").replace(" ", "_")
        if key in FOLDER_TRUTH:
            return FOLDER_TRUTH[key]
    return None


def folder_items(root: Path, limit: int, seed: int = 7) -> Iterator[ImageItem]:
    root = Path(root)
    meta_file = root / "licence.json"
    if not meta_file.exists():
        raise FileNotFoundError(
            f"{meta_file} is missing: say which open licence the folder is under "
            '({"licence": "CC BY 4.0", "licence_url": ..., "author": ..., "source_url": ...})'
        )
    meta = json.loads(meta_file.read_text())
    if not is_open_licence(meta.get("licence", "")):
        raise ValueError(f"{meta.get('licence')!r} is not an open licence this dataset accepts")
    citation = {k: str(meta.get(k, "")) for k in ("licence", "licence_url", "author", "source_url")}
    files = [p for p in sorted(root.rglob("*")) if p.suffix.lower() in IMAGE_SUFFIXES]
    entries = [(str(p), folder_truth(p.relative_to(root))) for p in files]
    known = [e for e in entries if e[1] is not None]
    if known:
        chosen = balanced_sample(known, limit, seed)
    else:
        rng = random.Random(seed)
        chosen = entries[:]
        rng.shuffle(chosen)
        chosen = chosen[:limit]
    for name, truth in chosen:
        blob = Path(name).read_bytes()
        if len(blob) > MAX_IMAGE_BYTES:
            continue
        yield ImageItem(id=image_id("folder", blob), source="folder", title=str(Path(name).relative_to(root)),
                        truth=truth, data=blob, **citation)
