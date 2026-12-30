"""Writes a small file that turns one APK of the app into the next.

    python3 tools/make_patch.py old.apk new.apk out.patch

Most of an APK, such as the models and the libraries, is the same in every version. The patch says which
stretches of the old file to copy and holds only the bytes that are new. update/Patch.kt puts the new
file together on the phone. The result is the published APK, byte for byte, so its signature stays valid.

Format, numbers big-endian: "MBP1", SHA-256 of the old file, SHA-256 of the new file, then gzipped steps:
0x01 + offset (8 bytes) + length (8 bytes) copies from the old file, 0x02 + length (8 bytes) + bytes adds
new ones, 0x00 ends it.
"""
import gzip
import hashlib
import struct
import sys
import zipfile
from io import BytesIO
from pathlib import Path


def stretches(apk: bytes):
    """Where the packed content of every file in the APK lies, by what identifies it."""
    with zipfile.ZipFile(BytesIO(apk)) as archive:
        for entry in archive.infolist():
            name, extra = struct.unpack_from("<HH", apk, entry.header_offset + 26)
            start = entry.header_offset + 30 + name + extra
            yield (entry.CRC, entry.file_size, entry.compress_size), start, entry.compress_size


def copies(old: bytes, new: bytes):
    """Stretches of the new file that the old one has too: (offset in new, offset in old, length)."""
    known = {what: start for what, start, _ in stretches(old)}
    end = 0
    for what, start, size in sorted(stretches(new), key=lambda stretch: stretch[1]):
        source = known.get(what)
        if not size or source is None or start < end or old[source:source + size] != new[start:start + size]:
            continue
        # The headers around it are often the same as well.
        while start > end and source > 0 and new[start - 1] == old[source - 1]:
            start, source, size = start - 1, source - 1, size + 1
        while start + size < len(new) and source + size < len(old) and new[start + size] == old[source + size]:
            size += 1
        yield start, source, size
        end = start + size


def make(old: bytes, new: bytes) -> bytes:
    steps = BytesIO()
    done = 0
    for start, source, size in copies(old, new):
        if start > done:
            steps.write(struct.pack(">BQ", 2, start - done) + new[done:start])
        steps.write(struct.pack(">BQQ", 1, source, size))
        done = start + size
    if done < len(new):
        steps.write(struct.pack(">BQ", 2, len(new) - done) + new[done:])
    steps.write(b"\0")
    return b"MBP1" + hashlib.sha256(old).digest() + hashlib.sha256(new).digest() + gzip.compress(steps.getvalue(), 9, mtime=0)


def apply(old: bytes, patch: bytes) -> bytes:
    """The same as the phone does, to check a patch before it is published."""
    steps, out = BytesIO(gzip.decompress(patch[68:])), bytearray()
    while (step := steps.read(1)) != b"\0":
        if step == b"\x01":
            source, size = struct.unpack(">QQ", steps.read(16))
            out += old[source:source + size]
        else:
            out += steps.read(struct.unpack(">Q", steps.read(8))[0])
    return bytes(out)


if __name__ == "__main__":
    old_file, new_file, out_file = map(Path, sys.argv[1:])
    old, new = old_file.read_bytes(), new_file.read_bytes()
    patch = make(old, new)
    if apply(old, patch) != new:
        sys.exit("The patch doesn't lead to the new file")
    out_file.write_bytes(patch)
    print(f"{out_file.name}: {len(patch):,} bytes instead of {len(new):,}")
