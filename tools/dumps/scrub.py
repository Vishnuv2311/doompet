#!/usr/bin/env python3
"""Pseudonymise uiautomator dumps before they are committed.

    python3 tools/dumps/scrub.py app/src/test/resources/dumps/new_dump.xml ...

A dump of a reel app holds other people's names, handles, captions and comments. This rewrites the `text` and
`content-desc` attributes in place and leaves everything else (view ids, bounds, classes, node order) byte for byte.

Fail-closed: every run of letters becomes a made-up word of the same length, unless it is part of a phrase in
keep.txt (the reel apps' own labels, which the detectors and tests read). ASCII letters keep their case; other scripts
become lowercase a to z, one letter per code point (combining marks included). Digits, punctuation, spaces, emoji and
XML entities stay. One or two ASCII letters right after a digit stay too ("12.3K", "4u"), so counters still look like
counters.

A word maps to the same made-up word everywhere in one run (HMAC with a random salt that is never saved), so dumps
of the same reel still match each other. Scrub all the dumps a test compares in one run, and never scrub a file twice.
"""

import hashlib
import hmac
import os
import re
import sys
import unicodedata

ENTITY = re.compile(r"&[#A-Za-z0-9]+;")
ATTRIBUTE = re.compile(r'( (?:text|content-desc)=")([^"]*)(")')
KEEP_FILE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "keep.txt")


def is_word(c: str) -> bool:
    return unicodedata.category(c)[0] in "LM"


def kept_spans(value: str, keep: list[str]) -> list[tuple[int, int]]:
    """Where the kept phrases sit in value, longest phrase first, only where they start and end at a word's edge."""
    spans: list[tuple[int, int]] = []
    for phrase in sorted(set(keep), key=len, reverse=True):
        if not phrase:
            continue
        start = value.find(phrase)
        while start != -1:
            end = start + len(phrase)
            left_ok = not is_word(phrase[0]) or start == 0 or not is_word(value[start - 1])
            right_ok = not is_word(phrase[-1]) or end == len(value) or not is_word(value[end])
            free = all(end <= s or start >= e for s, e in spans)
            if left_ok and right_ok and free:
                spans.append((start, end))
            start = value.find(phrase, start + 1)
    return sorted(spans)


def fake_word(run: str, salt: bytes) -> str:
    key = "".join(c.lower() if len(c.lower()) == 1 else c for c in run).encode("utf-8")
    letters: list[str] = []
    block = 0
    while len(letters) < len(run):
        digest = hmac.new(salt, key + b"\x00" + str(block).encode(), hashlib.sha256).digest()
        letters.extend(chr(ord("a") + b % 26) for b in digest)
        block += 1
    out = []
    for original, letter in zip(run, letters):
        out.append(letter.upper() if original.isascii() and original.isupper() else letter)
    return "".join(out)


def scrub_value(value: str, keep: list[str], salt: bytes) -> str:
    out: list[str] = []
    spans = kept_spans(value, keep)
    i = 0
    while i < len(value):
        span = next((s for s in spans if s[0] == i), None)
        if span:
            out.append(value[span[0]:span[1]])
            i = span[1]
            continue
        entity = ENTITY.match(value, i)
        if entity:
            out.append(entity.group())
            i = entity.end()
            continue
        if not is_word(value[i]):
            out.append(value[i])
            i += 1
            continue
        j = i
        while j < len(value) and is_word(value[j]) and not any(s[0] == j for s in spans):
            j += 1
        run = value[i:j]
        counter = i > 0 and value[i - 1].isdigit() and len(run) <= 2 and run.isascii()
        out.append(run if counter else fake_word(run, salt))
        i = j
    return "".join(out)


def xml_forms(phrase: str) -> list[str]:
    escaped = phrase.replace("&", "&amp;").replace('"', "&quot;").replace("<", "&lt;").replace(">", "&gt;")
    return [phrase, escaped]


def load_keep(path: str = KEEP_FILE) -> list[str]:
    keep: list[str] = []
    with open(path, encoding="utf-8") as f:
        for line in f:
            phrase = line.rstrip("\n").strip()
            if phrase and not phrase.startswith("#"):
                keep.extend(xml_forms(phrase))
    return keep


def scrub_file(path: str, keep: list[str], salt: bytes) -> None:
    with open(path, encoding="utf-8", newline="") as f:
        xml = f.read()
    xml = ATTRIBUTE.sub(lambda m: m.group(1) + scrub_value(m.group(2), keep, salt) + m.group(3), xml)
    with open(path, "w", encoding="utf-8", newline="") as f:
        f.write(xml)


def main(paths: list[str]) -> None:
    if not paths:
        sys.exit(__doc__)
    keep = load_keep()
    salt = os.urandom(32)
    for path in paths:
        scrub_file(path, keep, salt)
        print("scrubbed", path)


if __name__ == "__main__":
    main(sys.argv[1:])
