#!/usr/bin/env python3
"""Notara 2.4: gabungkan daftar domain dewasa jadi assets/blocklist/domains.bin.

Format: b"NTB1" + jumlah (int32 big-endian) + hash FNV-1a 64-bit (int64 big-endian,
terurut naik sebagai bilangan bertanda), sama dengan BlockMatcher.fnv64 di aplikasi.
Pemakaian: blocklist.py OUTPUT INPUT...
Input boleh format hosts ("0.0.0.0 domain"), satu domain per baris, adblock ("||domain^"),
atau wildcard ("*.domain").
"""
import re
import struct
import sys

SAFE = {
    "google.com", "google.co.id", "googleapis.com", "gstatic.com", "youtube.com", "googlevideo.com",
    "wikipedia.org", "wikimedia.org", "reddit.com", "redd.it", "x.com", "twitter.com", "instagram.com",
    "facebook.com", "fbcdn.net", "tiktok.com", "whatsapp.com", "whatsapp.net", "telegram.org", "t.me",
    "discord.com", "github.com", "microsoft.com", "bing.com", "apple.com", "amazon.com", "cloudflare.com",
    "brainly.co.id", "ruangguru.com", "zenius.net", "quipper.com", "kompas.com", "detik.com",
    "tokopedia.com", "shopee.co.id", "gojek.com", "grab.com", "duckduckgo.com", "yahoo.com", "spotify.com",
}
VALID = re.compile(r"^[a-z0-9_-]+(\.[a-z0-9_-]+)+$")
MASK = (1 << 64) - 1


def fnv64(text):
    h = 0xCBF29CE484222325
    for b in text.encode("utf-8"):
        h ^= b
        h = (h * 0x100000001B3) & MASK
    return h - (1 << 64) if h >= (1 << 63) else h


def safe(host):
    parts = host.split(".")
    return any(".".join(parts[i:]) in SAFE for i in range(len(parts)))


def parse(path, out):
    with open(path, encoding="utf-8", errors="ignore") as f:
        for raw in f:
            line = raw.split("#", 1)[0].strip().lower()
            if not line or line.startswith("!") or line.startswith("["):
                continue
            parts = line.split()
            cand = parts[1] if len(parts) >= 2 and parts[0] in ("0.0.0.0", "127.0.0.1", "::", "::1") else parts[0]
            cand = cand.removeprefix("||").removeprefix("*.").removeprefix("://")
            cand = cand.split("^", 1)[0].split("/", 1)[0].rstrip(".")
            for pre in ("www.", "m."):
                if cand.startswith(pre):
                    cand = cand[len(pre):]
            if len(cand) > 253 or not VALID.match(cand) or cand in ("localhost", "localhost.localdomain"):
                continue
            if safe(cand):
                continue
            out.add(cand)


def main():
    if len(sys.argv) < 3:
        print(__doc__)
        sys.exit(2)
    domains = set()
    for path in sys.argv[2:]:
        before = len(domains)
        try:
            parse(path, domains)
        except OSError as e:
            print(f"Lewati {path}: {e}")
            continue
        print(f"{path}: +{len(domains) - before} domain")
    hashes = sorted({fnv64(d) for d in domains})
    with open(sys.argv[1], "wb") as f:
        f.write(b"NTB1")
        f.write(struct.pack(">i", len(hashes)))
        for h in hashes:
            f.write(struct.pack(">q", h))
    print(f"Total {len(hashes)} domain unik -> {sys.argv[1]}")


if __name__ == "__main__":
    main()
