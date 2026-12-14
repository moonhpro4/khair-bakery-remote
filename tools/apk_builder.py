"""Makes apk_app.apk from the blank phone-app template - on this PC, no internet, no Android tools.

It copies assets/apk_template.apk and changes only:
  * assets/brand.json        - everything chosen in the Admin Panel (colours, texts, sections, language, service)
  * res/.../logo.jpg         - the logo (also the icon on the phone's home screen)
  * resources.arsc           - the app name under the icon (written over a fixed placeholder)
then signs it (APK Signature Scheme v2) with the key in assets/apk_sign_key.json, so every apk_app made here
installs over the previous one and keeps the phone's shops.
Pure Python (no extra packages).
"""
import base64
import hashlib
import json
import os
import struct
import zipfile
import zlib

PLACEHOLDER = b"APPNAME_PLACEHOLDER_0123456789012345678901234567890123456789012"


# ----------------------------------------------------------------------------------------------- zip helpers
def _read_entries(path):
    """[(ZipInfo, raw_bytes_as_stored)] - data is copied without re-compressing."""
    out = []
    with open(path, "rb") as f, zipfile.ZipFile(path) as z:
        for info in z.infolist():
            f.seek(info.header_offset)
            h = f.read(30)
            if h[:4] != b"PK\x03\x04":
                raise ValueError("bad zip entry " + info.filename)
            nlen, elen = struct.unpack("<HH", h[26:30])
            f.seek(info.header_offset + 30 + nlen + elen)
            out.append((info, f.read(info.compress_size)))
    return out


def _deflate(data):
    c = zlib.compressobj(9, zlib.DEFLATED, -15)
    return c.compress(data) + c.flush()


class _Entry:
    def __init__(self, name, raw, method, crc, size, dos_time=0, dos_date=(2026 - 1980) << 9 | 1 << 5 | 1):
        self.name, self.raw, self.method, self.crc, self.size = name, raw, method, crc, size
        self.time, self.date = dos_time, dos_date


def _new_entry(name, data, compress=True):
    crc = zlib.crc32(data) & 0xFFFFFFFF
    if compress:
        return _Entry(name, _deflate(data), 8, crc, len(data))
    return _Entry(name, data, 0, crc, len(data))


def _write_zip(entries):
    """Zip bytes with stored entries 4-byte aligned (.so 4096), as Android needs. -> (bytes, cd_offset)"""
    body = bytearray()
    central = bytearray()
    for e in entries:
        name = e.name.encode("utf-8")
        offset = len(body)
        extra = b""
        if e.method == 0:
            align = 4096 if e.name.endswith(".so") else 4
            data_start = offset + 30 + len(name)
            pad = (-data_start) % align
            if pad:
                extra = b"\x00" * pad
        flags = 0x800 if any(ord(c) > 127 for c in e.name) else 0
        body += struct.pack("<IHHHHHIIIHH", 0x04034B50, 20, flags, e.method, e.time, e.date, e.crc,
                            len(e.raw), e.size, len(name), len(extra)) + name + extra + e.raw
        central += struct.pack("<IHHHHHHIIIHHHHHII", 0x02014B50, 20, 20, flags, e.method, e.time, e.date, e.crc,
                               len(e.raw), e.size, len(name), 0, 0, 0, 0, 0, offset) + name
    cd_offset = len(body)
    eocd = struct.pack("<IHHHHIIH", 0x06054B50, 0, 0, len(entries), len(entries), len(central), cd_offset, 0)
    return bytes(body), bytes(central), eocd


# ----------------------------------------------------------------------------------------------- v2 signing
def _lp(b):
    return struct.pack("<I", len(b)) + b


def _chunk_digest(parts):
    chunks = []
    for part in parts:
        for i in range(0, len(part), 1 << 20):
            c = part[i:i + (1 << 20)]
            chunks.append(hashlib.sha256(b"\xa5" + struct.pack("<I", len(c)) + c).digest())
    return hashlib.sha256(b"\x5a" + struct.pack("<I", len(chunks)) + b"".join(chunks)).digest()


def _rsa_sign(key, data):
    n, d = int(key["n"], 16), int(key["d"], 16)
    k = (n.bit_length() + 7) // 8
    digest_info = bytes.fromhex("3031300d060960864801650304020105000420") + hashlib.sha256(data).digest()
    em = b"\x00\x01" + b"\xff" * (k - len(digest_info) - 3) + b"\x00" + digest_info
    return pow(int.from_bytes(em, "big"), d, n).to_bytes(k, "big")


def _sign_v2(body, central, eocd, key):
    ALG = 0x0103                                     # RSASSA-PKCS1-v1_5 with SHA2-256
    digest = _chunk_digest([body, central, eocd])    # EOCD's CD offset = start of the signing block = len(body)
    cert = base64.b64decode(key["cert"])
    spki = base64.b64decode(key["spki"])
    signed_data = _lp(_lp(struct.pack("<I", ALG) + _lp(digest))) + _lp(_lp(cert)) + _lp(b"")
    sig = _rsa_sign(key, signed_data)
    signer = _lp(signed_data) + _lp(_lp(struct.pack("<I", ALG) + _lp(sig))) + _lp(spki)
    value = _lp(_lp(signer))
    pair = struct.pack("<Q", 4 + len(value)) + struct.pack("<I", 0x7109871A) + value
    size = len(pair) + 8 + 16
    block = struct.pack("<Q", size) + pair + struct.pack("<Q", size) + b"APK Sig Block 42"
    new_eocd = eocd[:16] + struct.pack("<I", len(body) + len(block)) + eocd[20:]
    return body + block + central + new_eocd


# ----------------------------------------------------------------------------------------------- app name
def _patch_name(arsc, name):
    """Writes the app name over the placeholder string in resources.arsc (same byte size, so nothing moves)."""
    name = (name or "apk_app").strip()[:40] or "apk_app"
    i = arsc.find(PLACEHOLDER)
    if i >= 2 and arsc[i - 2] == len(PLACEHOLDER) and arsc[i - 1] == len(PLACEHOLDER):     # UTF-8 string pool
        nb = name.encode("utf-8")
        while len(nb) > len(PLACEHOLDER) - 2:
            name = name[:-1]
            nb = name.encode("utf-8")
        room = len(PLACEHOLDER) - len(nb)
        zw3, rest = divmod(room, 3)                  # fill with invisible characters: U+200B (3 bytes), U+034F (2)
        pad = "\u200b" * zw3
        if rest == 2:
            pad += "\u034f"
        elif rest == 1:
            pad = ("\u200b" * (zw3 - 1) + "\u034f\u034f") if zw3 else " "
        full = (name + pad).encode("utf-8")
        assert len(full) == len(PLACEHOLDER)
        chars = len((name + pad).encode("utf-16-le")) // 2
        return arsc[:i - 2] + bytes([chars, len(full)]) + full + arsc[i + len(PLACEHOLDER):]
    ph16 = PLACEHOLDER.decode().encode("utf-16-le")                                            # UTF-16 pool
    j = arsc.find(ph16)
    if j >= 2:
        units = len(PLACEHOLDER)
        text = name[:units]
        text = text + "\u200b" * (units - len(text.encode("utf-16-le")) // 2)
        return arsc[:j] + text.encode("utf-16-le") + arsc[j + len(ph16):]
    raise ValueError("this template has no app-name placeholder")


# ----------------------------------------------------------------------------------------------- main
def build_apk(template, out_path, config, key, app_name="apk_app", logo_jpg=None):
    """config: dict saved as assets/brand.json. logo_jpg: picture bytes (JPEG/PNG) or None to keep the template's."""
    entries = []
    have_brand = False
    for info, raw in _read_entries(template):
        n = info.filename
        if n.startswith("META-INF/") and n.rsplit(".", 1)[-1].upper() in ("SF", "RSA", "DSA", "EC", "MF"):
            continue                                 # old signature: replaced below
        method = info.compress_type
        if n == "assets/brand.json":
            have_brand = True
            entries.append(_new_entry(n, json.dumps(config, ensure_ascii=False).encode("utf-8")))
            continue
        if logo_jpg and n.startswith("res/") and n.rsplit("/", 1)[-1] == "logo.jpg":
            entries.append(_new_entry(n, logo_jpg, compress=False))
            continue
        if n == "resources.arsc":
            data = raw if method == 0 else zlib.decompress(raw, -15)
            entries.append(_new_entry(n, _patch_name(data, app_name), compress=False))
            continue
        dt = info.date_time
        e = _Entry(n, raw, method, info.CRC, info.file_size,
                   dt[3] << 11 | dt[4] << 5 | dt[5] // 2, max(dt[0] - 1980, 0) << 9 | dt[1] << 5 | dt[2])
        entries.append(e)
    if not have_brand:
        entries.append(_new_entry("assets/brand.json", json.dumps(config, ensure_ascii=False).encode("utf-8")))
    body, central, eocd = _write_zip(entries)
    apk = _sign_v2(body, central, eocd, key)
    tmp = out_path + ".tmp"
    with open(tmp, "wb") as f:
        f.write(apk)
    os.replace(tmp, out_path)
    return out_path


if __name__ == "__main__":               # used by the GitHub build to check the result with apksigner
    import sys
    tpl, out, keyfile = sys.argv[1:4]
    logo = open(sys.argv[4], "rb").read() if len(sys.argv) > 4 else None
    cfg = {"app_name": "Test Shop", "welcome_text": "Hello test", "color": "#1565C0", "lang": "en"}
    build_apk(tpl, out, cfg, json.load(open(keyfile)), "مخبز تجربة", logo)
    print("built", out)
