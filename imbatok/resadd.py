"""Add resources to somebody else's resource table.

Everything else this build does to `resources.arsc` is an overwrite: a colour
becomes another colour of the same width, a path becomes a path of the same
length. Nothing grows, which is why nothing has to be moved.

An icon you can choose is different. Android decides an app's launcher icon
from the manifest, one icon per component, so offering eight of them means
eight `activity-alias` entries and eight icons for them to point at -- and
those icons do not exist in TikTok's table. They have to be added.

Two things grow, then. The table's string pool gains the paths of the new
files, and the table gains a package of its own to hold the entries. A new
package is used rather than a new type inside TikTok's, because a package is a
self-contained chunk that can simply be appended: nothing inside anybody
else's chunk moves, and if the id is wrong the worst case is that eight
resources do not resolve rather than that eight thousand shift.
"""

from __future__ import annotations

import struct
from typing import Dict, List, Optional, Set, Tuple

RES_TABLE = 0x0002
RES_STRING_POOL = 0x0001
RES_TABLE_PACKAGE = 0x0200
RES_TABLE_TYPE = 0x0201
RES_TABLE_TYPE_SPEC = 0x0202

TYPE_STRING = 0x03
UTF8_FLAG = 1 << 8
ACONFIGURATION_DENSITY = 0x0100
ACONFIGURATION_VERSION = 0x0400
DENSITY_MDPI = 160
DENSITY_XXXHIGH = 640
DENSITY_ANY = 0xFFFE
NO_ENTRY32 = 0xFFFFFFFF


def _existing_packages(data: bytes) -> Tuple[Set[int], Set[str]]:
    """Return all package IDs and package names currently inside `resources.arsc`."""
    kind, header_size, total_size = struct.unpack_from("<HHI", data, 0)
    if kind != RES_TABLE:
        raise ValueError("not a resource table")
    ids: Set[int] = set()
    names: Set[str] = set()
    pos = header_size
    limit = min(len(data), total_size)
    while pos + 8 <= limit:
        ctype, _chdr, csize = struct.unpack_from("<HHI", data, pos)
        if csize < 8:
            break
        if ctype == RES_TABLE_PACKAGE and pos + 268 <= limit:
            pkg_id = struct.unpack_from("<I", data, pos + 8)[0]
            raw_name = data[pos + 12 : pos + 268]
            pkg_name = raw_name.decode("utf-16-le", "replace").split("\x00", 1)[0]
            ids.add(pkg_id)
            if pkg_name:
                names.add(pkg_name)
        pos += csize
    return ids, names


def add_files(data: bytes, package_id: int, type_name: str,
              names_and_paths: List[tuple], package_name: str = "imbatok") -> bytes:
    """Add one package holding a file resource per (name, path) given.

    The ids handed out are `package_id<<24 | 1<<16 | n`, in the order given.
    A second package added to the same table is given a name of its own:
    the system keeps a list of packages by name as well as by number.
    """
    table_kind, table_header, table_size = struct.unpack_from("<HHI", data, 0)
    if table_kind != RES_TABLE:
        raise ValueError("not a resource table")
    existing_ids, existing_names = _existing_packages(data)
    if package_id in existing_ids:
        raise ValueError("duplicate package id 0x%02X in resources.arsc" % package_id)
    if package_name in existing_names:
        raise ValueError("duplicate package name %r in resources.arsc" % package_name)
    package_count = struct.unpack_from("<I", data, 8)[0]

    paths = [path for _name, path in names_and_paths]
    grown, first_string = _append_strings(data, table_header, paths)

    package = _package(package_id, type_name,
                       [name for name, _path in names_and_paths],
                       list(range(first_string, first_string + len(paths))),
                       package_name)

    out = bytearray(grown)
    out.extend(package)
    struct.pack_into("<I", out, 8, package_count + 1)
    struct.pack_into("<I", out, 4, len(out))
    return bytes(out)


def add_adaptive_icons(data: bytes, package_id: int,
                       names_and_paths: List[tuple], package_name: str = "imbatok") -> bytes:
    """Add mipmaps with a PNG default and an adaptive XML value on API 26+.

    Each tuple is (resource name, legacy PNG path, adaptive XML or PNG path).
    Layer resources can use the same PNG in both configurations.
    """
    kind, header, _size = struct.unpack_from("<HHI", data, 0)
    if kind != RES_TABLE or not names_and_paths:
        raise ValueError("not a resource table or no icons")
    existing_ids, existing_names = _existing_packages(data)
    if package_id in existing_ids:
        raise ValueError("duplicate package id 0x%02X in resources.arsc" % package_id)
    if package_name in existing_names:
        raise ValueError("duplicate package name %r in resources.arsc" % package_name)
    package_count = struct.unpack_from("<I", data, 8)[0]
    paths = [row[1] for row in names_and_paths] + [row[2] for row in names_and_paths]
    grown, first = _append_strings(data, header, paths)
    count = len(names_and_paths)
    package = _package_adaptive(
        package_id, [row[0] for row in names_and_paths],
        list(range(first, first + count)),
        list(range(first + count, first + 2 * count)),
        package_name=package_name,
    )
    out = bytearray(grown)
    out.extend(package)
    struct.pack_into("<I", out, 8, package_count + 1)
    struct.pack_into("<I", out, 4, len(out))
    return bytes(out)


def _package_adaptive(package_id: int, keys: List[str], legacy: List[int],
                      adaptive: List[int], package_name: str = "imbatok") -> bytes:
    type_pool = _pool(["mipmap"])
    key_pool = _pool(keys)
    body = type_pool + key_pool + _spec(len(keys), flags=ACONFIGURATION_VERSION | ACONFIGURATION_DENSITY, type_id=1)
    body += _type(len(keys), legacy, type_id=1, density=DENSITY_XXXHIGH)
    body += _type(len(keys), adaptive, type_id=1, density=DENSITY_ANY, sdk=26)
    header_size = 288
    head = bytearray(header_size)
    struct.pack_into("<HHI", head, 0, RES_TABLE_PACKAGE, header_size,
                     header_size + len(body))
    struct.pack_into("<I", head, 8, package_id)
    name = package_name.encode("utf-16-le")
    head[12:12 + len(name)] = name
    struct.pack_into("<4I", head, 268,
                     header_size, 1, header_size + len(type_pool), len(keys))
    return bytes(head) + body


def add_adaptive_package(data: bytes, package_id: int,
                         layer_entries: List[tuple],
                         adaptive_entries: List[tuple],
                         package_name: str = "imbatok") -> bytes:
    """Add drawable layers (0xPP01xxxx) and adaptive mipmaps (0xPP02xxxx) in ONE package.

    Matching Android 17 aapt2 layout cleanly:
    - Vector XML layers (is_vector=True) go into the default (density=0) drawable config,
      while raster PNG layers go into drawable-xxxhdpi. Sparse NO_ENTRY (0xFFFFFFFF) keeps
      all drawable entry IDs contiguous and valid.
    - Mipmap icons write only `mdpi` (48px rounded fallback) and `anydpi-v26` adaptive XML,
      never shipping competing `xxxhdpi` square mipmap PNGs that launchers like MagicOS pick
      instead of adaptive XML.
    """
    kind, header, _size = struct.unpack_from("<HHI", data, 0)
    if kind != RES_TABLE or not layer_entries or not adaptive_entries:
        raise ValueError("not a resource table or missing entries")
    existing_ids, existing_names = _existing_packages(data)
    if package_id in existing_ids:
        raise ValueError("duplicate package id 0x%02X in resources.arsc" % package_id)
    if package_name in existing_names:
        raise ValueError("duplicate package name %r in resources.arsc" % package_name)
    package_count = struct.unpack_from("<I", data, 8)[0]

    norm_layers = []
    for item in layer_entries:
        if len(item) == 2:
            norm_layers.append((item[0], item[1], False))
        else:
            norm_layers.append((item[0], item[1], bool(item[2])))

    layer_paths = [p for _n, p, _v in norm_layers]
    legacy_paths = [r[1] for r in adaptive_entries]
    xml_paths = [r[2] for r in adaptive_entries]
    all_paths = layer_paths + legacy_paths + xml_paths
    grown, first = _append_strings(data, header, all_paths)

    nl = len(norm_layers)
    na = len(adaptive_entries)
    layer_str_idxs = list(range(first, first + nl))
    legacy_str_idxs = list(range(first + nl, first + nl + na))
    xml_str_idxs = list(range(first + nl + na, first + nl + 2 * na))

    all_keys = [n for n, _p, _v in norm_layers] + [r[0] for r in adaptive_entries]
    type_pool = _pool(["drawable", "mipmap"])
    key_pool = _pool(all_keys)

    body = type_pool + key_pool
    # Type 1: drawable — default config for vector XMLs (e.g. amoled_bg) + xxxhdpi for PNG layers
    has_vectors = any(is_vec for _n, _p, is_vec in norm_layers)
    body += _spec(nl, flags=ACONFIGURATION_DENSITY, type_id=1)
    if has_vectors:
        vec_idxs: List[Optional[int]] = [layer_str_idxs[i] if norm_layers[i][2] else None for i in range(nl)]
        png_idxs: List[Optional[int]] = [None if norm_layers[i][2] else layer_str_idxs[i] for i in range(nl)]
        body += _type(nl, vec_idxs, type_id=1, key_indexes=list(range(nl)), density=0, sdk=0)
        body += _type(nl, png_idxs, type_id=1, key_indexes=list(range(nl)), density=DENSITY_XXXHIGH, sdk=0)
    else:
        body += _type(nl, list(layer_str_idxs), type_id=1,
                      key_indexes=list(range(nl)), density=DENSITY_XXXHIGH, sdk=0)
    # Type 2: mipmap (mdpi 48px rounded PNG fallback ONLY + anydpi-v26 adaptive XML)
    mipmap_keys = list(range(nl, nl + na))
    body += _spec(na, flags=ACONFIGURATION_VERSION | ACONFIGURATION_DENSITY, type_id=2)
    body += _type(na, list(legacy_str_idxs), type_id=2,
                  key_indexes=mipmap_keys, density=DENSITY_MDPI, sdk=0)
    body += _type(na, list(xml_str_idxs), type_id=2,
                  key_indexes=mipmap_keys, density=DENSITY_ANY, sdk=26)

    header_size = 288
    head = bytearray(header_size)
    struct.pack_into("<HHI", head, 0, RES_TABLE_PACKAGE, header_size, header_size + len(body))
    struct.pack_into("<I", head, 8, package_id)
    enc_name = package_name.encode("utf-16-le")
    head[12:12 + len(enc_name)] = enc_name
    struct.pack_into("<4I", head, 268,
                     header_size, 2, header_size + len(type_pool), len(all_keys))

    out = bytearray(grown)
    out.extend(bytes(head) + body)
    struct.pack_into("<I", out, 8, package_count + 1)
    struct.pack_into("<I", out, 4, len(out))
    return bytes(out)


def _append_strings(data: bytes, pool_at: int, strings: List[str]):
    """Put new strings at the end of the table's own pool.

    A pool is laid out as its header, the offsets of every string, the offsets
    of every style, the string data, and then the style data. Adding a string
    therefore moves three of those five: the style offsets and both blocks of
    data slide along, and the two pointers in the header that say where the
    data begins have to be moved with them. The offsets already written stay
    exactly as they are -- they are counted from the start of the data, and the
    data has not moved relative to itself.
    """
    kind, header_size, size = struct.unpack_from("<HHI", data, pool_at)
    if kind != RES_STRING_POOL:
        raise ValueError("the table does not start with its string pool")
    count, style_count, flags, strings_start, styles_start = struct.unpack_from(
        "<5I", data, pool_at + 8)
    utf8 = bool(flags & UTF8_FLAG)

    string_offsets_at = pool_at + header_size
    style_offsets_at = string_offsets_at + 4 * count
    strings_at = pool_at + strings_start
    styles_at = pool_at + styles_start if styles_start else pool_at + size
    end_of_pool = pool_at + size

    strings_length = styles_at - strings_at

    encoded = bytearray()
    added = []
    for text in strings:
        added.append(strings_length + len(encoded))
        encoded.extend(_encode(text, utf8))
    while (strings_length + len(encoded)) % 4:
        encoded.append(0)

    out = bytearray()
    out.extend(data[:style_offsets_at])                  # header + string offsets
    for offset in added:
        out.extend(struct.pack("<I", offset))            # ...and the new ones
    out.extend(data[style_offsets_at:strings_at])        # the style offsets
    out.extend(data[strings_at:styles_at])               # the strings that were there
    out.extend(encoded)                                  # ...and the new ones
    out.extend(data[styles_at:end_of_pool])              # the styles
    out.extend(data[end_of_pool:])                       # everything after the pool

    moved = 4 * len(strings)
    struct.pack_into("<I", out, pool_at + 8, count + len(strings))
    struct.pack_into("<I", out, pool_at + 20, strings_start + moved)
    if styles_start:
        struct.pack_into("<I", out, pool_at + 24, styles_start + moved + len(encoded))
    struct.pack_into("<I", out, pool_at + 4, size + moved + len(encoded))
    return out, count


def _encode(text: str, utf8: bool) -> bytes:
    if utf8:
        raw = text.encode("utf-8")
        if len(raw) > 0x7F:
            raise ValueError("a path that long needs the two-byte form")
        # utf-8 pools write the length in characters and then in bytes
        return bytes([len(text), len(raw)]) + raw + b"\x00"
    raw = text.encode("utf-16-le")
    if len(text) > 0x7FFF:
        raise ValueError("too long")
    return struct.pack("<H", len(text)) + raw + b"\x00\x00"


def _package(package_id: int, type_name: str, keys: List[str],
             string_indexes: List[int], package_name: str = "imbatok") -> bytes:
    """A whole package chunk: its two pools, a type spec, and one type."""
    type_pool = _pool([type_name])
    key_pool = _pool(keys)

    count = len(keys)
    spec = _spec(count)
    entries = _type(count, string_indexes)

    header_size = 288
    body = type_pool + key_pool + spec + entries
    head = bytearray(header_size)
    struct.pack_into("<HHI", head, 0, RES_TABLE_PACKAGE, header_size,
                     header_size + len(body))
    struct.pack_into("<I", head, 8, package_id)
    name = package_name.encode("utf-16-le")
    head[12:12 + len(name)] = name
    # typeStrings, lastPublicType, keyStrings, lastPublicKey
    struct.pack_into("<4I", head, 268,
                     header_size, 1, header_size + len(type_pool), count)
    return bytes(head) + body


def _pool(strings: List[str]) -> bytes:
    """A little utf-8 string pool, the shape aapt writes."""
    offsets = bytearray()
    body = bytearray()
    for text in strings:
        offsets.extend(struct.pack("<I", len(body)))
        body.extend(_encode(text, True))
    while len(body) % 4:
        body.append(0)

    header_size = 28
    strings_start = header_size + len(offsets)
    size = strings_start + len(body)
    head = bytearray(header_size)
    struct.pack_into("<HHI", head, 0, RES_STRING_POOL, header_size, size)
    struct.pack_into("<5I", head, 8, len(strings), 0, UTF8_FLAG, strings_start, 0)
    return bytes(head) + bytes(offsets) + bytes(body)


def _spec(count: int, flags: int = 0, type_id: int = 1) -> bytes:
    header_size = 16
    size = header_size + 4 * count
    out = bytearray(size)
    struct.pack_into("<HHI", out, 0, RES_TABLE_TYPE_SPEC, header_size, size)
    out[8] = type_id
    struct.pack_into("<I", out, 12, count)
    for i in range(count):
        struct.pack_into("<I", out, header_size + 4 * i, flags)
    return bytes(out)


def _type(count: int, string_indexes: List[Optional[int]], sdk: int = 0,
          type_id: int = 1, key_indexes: Optional[List[int]] = None,
          density: int = 0) -> bytes:
    """One ResTable_type chunk matching Android aapt2 ResTable_config byte offsets."""
    config = bytearray(64)
    struct.pack_into("<I", config, 0, 64)
    if density:
        struct.pack_into("<H", config, 14, density)
    if sdk:
        struct.pack_into("<H", config, 24, sdk)

    entries = bytearray()
    offsets = bytearray()
    for pos, index in enumerate(string_indexes):
        if index is None:
            offsets.extend(struct.pack("<I", NO_ENTRY32))
            continue
        key_idx = key_indexes[pos] if key_indexes is not None else pos
        offsets.extend(struct.pack("<I", len(entries)))
        entries.extend(struct.pack("<HHI", 8, 0, key_idx))   # size, flags, key
        entries.extend(struct.pack("<HBBI", 8, 0, TYPE_STRING, index))

    header_size = 20 + len(config)
    entries_start = header_size + len(offsets)
    size = entries_start + len(entries)

    out = bytearray(header_size)
    struct.pack_into("<HHI", out, 0, RES_TABLE_TYPE, header_size, size)
    out[8] = type_id
    struct.pack_into("<II", out, 12, count, entries_start)
    out[20:20 + len(config)] = config
    return bytes(out) + bytes(offsets) + bytes(entries)
