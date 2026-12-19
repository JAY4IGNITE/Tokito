"""Tokenizers shared (byte for byte) with the Android app: app/src/main/java/.../ml/PhishModel.kt.
Both turn text into hashed n-gram ids so the TFLite model needs no vocabulary file."""
import re

URL_BUCKETS, URL_LEN = 8192, 200
MSG_BUCKETS, MSG_LEN = 16384, 128

def fnv1a(data: bytes) -> int:
    h = 0x811C9DC5
    for b in data:
        h = ((h ^ b) * 0x01000193) & 0xFFFFFFFF
    return h

def url_ids(url: str):
    s = re.sub(r"^https?://", "", url.strip().lower())[:URL_LEN]
    grams = [s[i:i + 3] for i in range(max(0, len(s) - 2))]
    ids = [fnv1a(g.encode("utf-8")) % URL_BUCKETS + 1 for g in grams][:URL_LEN]
    return ids + [0] * (URL_LEN - len(ids))

_WORD = re.compile(r"[a-z0-9\u0900-\u097f\u0c00-\u0c7f]+")

def msg_ids(text: str):
    words = _WORD.findall(text.lower()[:600])
    grams = words + [words[i] + " " + words[i + 1] for i in range(len(words) - 1)]
    ids = [fnv1a(g.encode("utf-8")) % MSG_BUCKETS + 1 for g in grams][:MSG_LEN]
    return ids + [0] * (MSG_LEN - len(ids))
