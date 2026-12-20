import io
import json
import urllib.parse
import zipfile

import pytest

from thattu_ml.crackset import sources

JPEG = b"\xff\xd8\xff\xe0"


def commons_page(title, licence, mime="image/jpeg", artist="<a href='x'>Ravi &amp; Co</a>"):
    return {"title": title, "imageinfo": [{
        "mime": mime, "url": f"https://upload/{title}", "thumburl": f"https://thumb/{title}",
        "descriptionurl": f"https://commons/{title}",
        "extmetadata": {"LicenseShortName": {"value": licence}, "LicenseUrl": {"value": "https://cc/x"},
                        "Artist": {"value": artist}}}]}


def test_commons_keeps_only_open_licences_and_records_them():
    calls = []
    api = {"query": {"pages": [
        commons_page("File:A.jpg", "CC BY-SA 4.0"),
        commons_page("File:B.jpg", "CC BY-NC 2.0"),
        commons_page("File:C.jpg", "Fair use"),
        commons_page("File:D.svg", "CC0", mime="image/svg+xml"),
        commons_page("File:E.jpg", "CC0"),
    ]}}

    def fetch(url):
        calls.append(url)
        if url.startswith(sources.COMMONS_API):
            return json.dumps(api).encode()
        return JPEG + url.encode()

    items = list(sources.commons_items(10, fetch, queries=("cracked wall",)))
    assert [i.title for i in items] == ["File:A.jpg", "File:E.jpg"]
    a = items[0]
    assert (a.licence, a.author, a.source_url, a.truth) == ("CC BY-SA 4.0", "Ravi & Co", "https://commons/File:A.jpg", None)
    assert a.id.startswith("commons-") and a.data.startswith(JPEG)
    query = urllib.parse.parse_qs(urllib.parse.urlparse(calls[0]).query)
    assert query["gsrsearch"] == ["filetype:bitmap cracked wall"] and query["gsrnamespace"] == ["6"]
    assert "https://thumb/File:B.jpg" not in calls  # closed licences are never even downloaded


def test_commons_follows_continuation_and_stops_at_limit():
    pages = [
        {"query": {"pages": [commons_page("File:1.jpg", "CC0")]}, "continue": {"gsroffset": "1", "continue": "x"}},
        {"query": {"pages": [commons_page("File:2.jpg", "CC0"), commons_page("File:3.jpg", "CC0")]}},
    ]

    def fetch(url):
        if url.startswith(sources.COMMONS_API):
            if "gsroffset=1" in url:
                return json.dumps(pages[1]).encode()
            return json.dumps(pages[0]).encode()
        return JPEG + url.encode()

    assert [i.title for i in sources.commons_items(2, fetch, queries=("q",))] == ["File:1.jpg", "File:2.jpg"]


def make_zip(names):
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w") as zf:
        for n in names:
            zf.writestr(n, JPEG + n.encode())
    return buf.getvalue()


def test_sdnet_ground_truth_from_folders_and_balanced_sample(tmp_path):
    names = [f"SDNET2018/W/CW/{i}.jpg" for i in range(10)] + [f"SDNET2018/D/UD/{i}.jpg" for i in range(10)]
    names += ["SDNET2018/ReadMe.txt"]
    fetched = []
    blob = make_zip(names)

    def fetch(url):
        fetched.append(url)
        return blob

    items = list(sources.sdnet_items(6, tmp_path, seed=1, fetch=fetch))
    assert len(items) == 6 and sum(i.truth for i in items) == 3
    assert all(i.licence == "CC BY 4.0" and "Utah State" in i.author for i in items)
    assert all((i.truth is True) == ("/CW/" in i.title) for i in items)
    again = list(sources.sdnet_items(6, tmp_path, seed=1, fetch=fetch))
    assert [i.id for i in again] == [i.id for i in items] and len(fetched) == 1  # cached and repeatable


def test_folder_source_needs_an_open_licence(tmp_path):
    (tmp_path / "Positive").mkdir()
    (tmp_path / "Negative").mkdir()
    (tmp_path / "Positive" / "a.jpg").write_bytes(JPEG + b"a")
    (tmp_path / "Negative" / "b.jpg").write_bytes(JPEG + b"b")
    with pytest.raises(FileNotFoundError):
        list(sources.folder_items(tmp_path, 5))
    (tmp_path / "licence.json").write_text(json.dumps({"licence": "CC BY-NC 4.0"}))
    with pytest.raises(ValueError):
        list(sources.folder_items(tmp_path, 5))
    (tmp_path / "licence.json").write_text(json.dumps({"licence": "CC BY 4.0", "author": "Özgenel (2019)"}))
    items = {i.title: i for i in sources.folder_items(tmp_path, 5)}
    assert items["Positive/a.jpg"].truth is True and items["Negative/b.jpg"].truth is False


@pytest.mark.parametrize("name,ok", [("CC BY-SA 4.0", True), ("CC0", True), ("Public domain", True),
                                     ("CC BY-NC-SA 4.0", False), ("CC BY-ND 2.0", False), ("GFDL", False), ("", False)])
def test_open_licence_filter(name, ok):
    assert sources.is_open_licence(name) is ok
