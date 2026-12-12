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
NO_ENTRY16 = 0xFFFF
APP_PACKAGE_ID = 0x7F
FLAG_SPARSE = 0x01
FLAG_OFFSET16 = 0x02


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


def _read_len_raw(data: bytes, pos: int, utf8: bool) -> Tuple[int, int]:
    if utf8:
        first = data[pos]
        if first & 0x80:
            return ((first & 0x7F) << 8) | data[pos + 1], pos + 2
        return first, pos + 1
    first = struct.unpack_from("<H", data, pos)[0]
    if first & 0x8000:
        second = struct.unpack_from("<H", data, pos + 2)[0]
        return ((first & 0x7FFF) << 16) | second, pos + 4
    return first, pos + 2


def _read_pool_strings_raw(data: bytes, pool_at: int) -> List[str]:
    kind, header_size, _size = struct.unpack_from("<HHI", data, pool_at)
    if kind != RES_STRING_POOL:
        return []
    count, _sc, flags, strings_start, _styles = struct.unpack_from("<5I", data, pool_at + 8)
    utf8 = bool(flags & UTF8_FLAG)
    offsets = struct.unpack_from("<%dI" % count, data, pool_at + header_size)
    base = pool_at + strings_start
    out: List[str] = []
    for off in offsets:
        p = base + off
        if utf8:
            _chars, p = _read_len_raw(data, p, True)
            nbytes, p = _read_len_raw(data, p, True)
            out.append(data[p : p + nbytes].decode("utf-8", "replace"))
        else:
            nchars, p = _read_len_raw(data, p, False)
            out.append(data[p : p + nchars * 2].decode("utf-16-le", "replace"))
    return out


def _find_package_span(data: bytes, package_id: int) -> Optional[Tuple[int, int, int]]:
    kind, header_size, total_size = struct.unpack_from("<HHI", data, 0)
    if kind != RES_TABLE:
        return None
    pos = header_size
    limit = min(len(data), total_size)
    while pos + 8 <= limit:
        ctype, chdr, csize = struct.unpack_from("<HHI", data, pos)
        if csize < 8:
            break
        if ctype == RES_TABLE_PACKAGE and pos + 268 <= limit:
            pid = struct.unpack_from("<I", data, pos + 8)[0]
            if pid == package_id:
                return pos, chdr, csize
        pos += csize
    return None


def _type_spec_count(pkg_bytes: bytes, pkg_hdr: int, type_id: int) -> Optional[int]:
    sub = pkg_hdr
    limit = len(pkg_bytes)
    while sub + 16 <= limit:
        st, _shdr, ssize = struct.unpack_from("<HHI", pkg_bytes, sub)
        if ssize < 8:
            break
        if st == RES_TABLE_TYPE_SPEC and pkg_bytes[sub + 8] == type_id:
            return struct.unpack_from("<I", pkg_bytes, sub + 12)[0]
        sub += ssize
    return None


def plan_app_package_ids(data: bytes, package_id: int = APP_PACKAGE_ID) -> Optional[Tuple[int, int, int, int]]:
    """Return `(drawable_type_id, drawable_count, mipmap_type_id, mipmap_count)` in package `0x7F`."""
    span = _find_package_span(data, package_id)
    if span is None:
        return None
    pos, chdr, csize = span
    pkg = data[pos : pos + csize]
    type_strings_off, _lpt, _kso, _lpk = struct.unpack_from("<4I", pkg, 268)
    if not type_strings_off:
        return None
    type_names = _read_pool_strings_raw(pkg, type_strings_off)
    try:
        drawable_tid = type_names.index("drawable") + 1
        mipmap_tid = type_names.index("mipmap") + 1
    except ValueError:
        return None
    d_count = _type_spec_count(pkg, chdr, drawable_tid)
    m_count = _type_spec_count(pkg, chdr, mipmap_tid)
    if d_count is None or m_count is None:
        return None
    if d_count > 0xFFFF or m_count > 0xFFFF:
        return None
    return drawable_tid, d_count, mipmap_tid, m_count


def _config_matches(chunk: bytes, density: int, sdk: int) -> bool:
    if len(chunk) < 26:
        return False
    cfg_size = struct.unpack_from("<I", chunk, 20)[0]
    if cfg_size < 26 or 20 + cfg_size > len(chunk):
        return False
    cfg = chunk[20 : 20 + cfg_size]
    if struct.unpack_from("<H", cfg, 14)[0] != density:
        return False
    if struct.unpack_from("<H", cfg, 24)[0] != sdk:
        return False
    # All config bytes outside size[0..4], density[14..16], sdkVersion[24..26] must be 0
    for idx in range(4, len(cfg)):
        if idx in (14, 15, 24, 25):
            continue
        if cfg[idx] != 0:
            return False
    return True


def _extend_existing_type_chunk(
    chunk: bytes,
    old_spec_count: int,
    new_items: List[Tuple[int, Optional[int]]],
) -> bytes:
    """Append `(key_index, global_string_index_or_None)` entries to an existing RES_TABLE_TYPE chunk.

    Handles standard 32-bit offsets, FLAG_OFFSET16 (upgraded safely to 32-bit), and FLAG_SPARSE.
    """
    _ctype, hdr_size, _csize = struct.unpack_from("<HHI", chunk, 0)
    type_id = chunk[8]
    flags = chunk[9]
    res0 = struct.unpack_from("<H", chunk, 10)[0]
    old_count, entries_start = struct.unpack_from("<II", chunk, 12)
    header_prefix = bytearray(chunk[:hdr_size])
    entries_data = bytearray(chunk[entries_start:])
    while len(entries_data) % 4:
        entries_data.append(0)

    if flags & FLAG_SPARSE:
        pairs: List[Tuple[int, int]] = [
            struct.unpack_from("<HH", chunk, hdr_size + i * 4)
            for i in range(old_count)
        ]
        can_stay_sparse = True
        new_pairs: List[Tuple[int, int]] = []
        temp_entries = bytearray(entries_data)
        for offset_i, (key_idx, str_idx) in enumerate(new_items):
            if str_idx is None:
                continue
            entry_id = old_spec_count + offset_i
            div4 = len(temp_entries) // 4
            if entry_id >= 0x10000 or div4 >= 0xFFFF:
                can_stay_sparse = False
                break
            new_pairs.append((entry_id, div4))
            temp_entries.extend(struct.pack("<HHI", 8, 0, key_idx))
            temp_entries.extend(struct.pack("<HBBI", 8, 0, TYPE_STRING, str_idx))

        if can_stay_sparse:
            all_pairs = pairs + new_pairs
            new_offsets = bytearray()
            for idx_p, off_d4 in all_pairs:
                new_offsets.extend(struct.pack("<HH", idx_p, off_d4))
            new_entries_start = hdr_size + len(new_offsets)
            out = bytearray(header_prefix)
            struct.pack_into("<I", out, 4, new_entries_start + len(temp_entries))
            out[8] = type_id
            out[9] = flags
            struct.pack_into("<H", out, 10, res0)
            struct.pack_into("<II", out, 12, len(all_pairs), new_entries_start)
            out.extend(new_offsets)
            out.extend(temp_entries)
            return bytes(out)

        # Fallback: convert dense 32-bit if offset > 256 KB
        off_list: List[int] = [NO_ENTRY32] * old_spec_count
        for idx_p, off_d4 in pairs:
            if idx_p < old_spec_count:
                off_list[idx_p] = off_d4 * 4
        flags &= ~FLAG_SPARSE
    elif flags & FLAG_OFFSET16:
        raw16 = struct.unpack_from("<%dH" % old_count, chunk, hdr_size)
        off_list = [NO_ENTRY32 if v == NO_ENTRY16 else v * 4 for v in raw16]
        if len(off_list) < old_spec_count:
            off_list.extend([NO_ENTRY32] * (old_spec_count - len(off_list)))
        flags &= ~FLAG_OFFSET16
    else:
        off_list = list(struct.unpack_from("<%dI" % old_count, chunk, hdr_size))
        if len(off_list) < old_spec_count:
            off_list.extend([NO_ENTRY32] * (old_spec_count - len(off_list)))

    for key_idx, str_idx in new_items:
        if str_idx is None:
            off_list.append(NO_ENTRY32)
        else:
            off_list.append(len(entries_data))
            entries_data.extend(struct.pack("<HHI", 8, 0, key_idx))
            entries_data.extend(struct.pack("<HBBI", 8, 0, TYPE_STRING, str_idx))

    new_offsets = struct.pack("<%dI" % len(off_list), *off_list)
    new_entries_start = hdr_size + len(new_offsets)
    out = bytearray(header_prefix)
    struct.pack_into("<I", out, 4, new_entries_start + len(entries_data))
    out[8] = type_id
    out[9] = flags
    struct.pack_into("<H", out, 10, res0)
    struct.pack_into("<II", out, 12, len(off_list), new_entries_start)
    out.extend(new_offsets)
    out.extend(entries_data)
    return bytes(out)


def _build_full_type_chunk(
    type_id: int,
    old_spec_count: int,
    new_items: List[Tuple[int, Optional[int]]],
    density: int,
    sdk: int,
) -> bytes:
    """Create a brand new RES_TABLE_TYPE chunk padded with NO_ENTRY32 for prior entries."""
    prefix_none: List[Optional[int]] = [None] * old_spec_count
    prefix_keys: List[int] = [0] * old_spec_count
    all_strs: List[Optional[int]] = prefix_none + [s for _k, s in new_items]
    all_keys: List[int] = prefix_keys + [k for k, _s in new_items]
    return _type(len(all_strs), all_strs, sdk=sdk, type_id=type_id, key_indexes=all_keys, density=density)


def add_adaptive_into_app_package(
    data: bytes,
    layer_entries: List[tuple],
    adaptive_entries: List[tuple],
    package_id: int = APP_PACKAGE_ID,
) -> Tuple[bytes, List[int], List[int]]:
    """Append adaptive icon drawables and mipmaps directly into TikTok's own `0x7F` package.

    Preserves every existing resource ID and config chunk in `0x7F`, merging new configs
    into matching existing `RES_TABLE_TYPE` chunks or inserting missing config chunks cleanly.
    Returns `(new_arsc_bytes, mipmap_res_ids, layer_res_ids)`.
    """
    kind, header, _size = struct.unpack_from("<HHI", data, 0)
    if kind != RES_TABLE or not layer_entries or not adaptive_entries:
        raise ValueError("not a resource table or missing entries")
    plan = plan_app_package_ids(data, package_id)
    if plan is None:
        raise ValueError("package 0x%02X missing drawable/mipmap types" % package_id)
    drawable_tid, old_d_count, mipmap_tid, old_m_count = plan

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

    # 1. Append paths to global string pool (moves all packages by delta, package bytes intact)
    grown, first_str = _append_strings(data, header, all_paths)
    struct.pack_into("<I", grown, 4, len(grown))
    nl = len(norm_layers)
    na = len(adaptive_entries)
    layer_str_idxs = list(range(first_str, first_str + nl))
    legacy_str_idxs = list(range(first_str + nl, first_str + nl + na))
    xml_str_idxs = list(range(first_str + nl + na, first_str + nl + 2 * na))

    # 2. Extract target package chunk and locate its offsets
    span = _find_package_span(grown, package_id)
    assert span is not None
    pkg_pos, pkg_hdr, pkg_size = span
    pkg = bytearray(grown[pkg_pos : pkg_pos + pkg_size])

    type_strings_off, last_pub_type, key_strings_off, last_pub_key = struct.unpack_from("<4I", pkg, 268)
    old_key_pool_size = struct.unpack_from("<I", pkg, key_strings_off + 4)[0]
    new_keys = [n for n, _p, _v in norm_layers] + [r[0] for r in adaptive_entries]

    # Grow keyStrings inside pkg
    pkg_grown_keys, first_key = _append_strings(bytes(pkg), key_strings_off, new_keys)
    new_key_pool_size = struct.unpack_from("<I", pkg_grown_keys, key_strings_off + 4)[0]
    key_delta = new_key_pool_size - old_key_pool_size
    if type_strings_off > key_strings_off:
        type_strings_off += key_delta
    if last_pub_key:
        last_pub_key = first_key + len(new_keys)

    layer_key_idxs = list(range(first_key, first_key + nl))
    mipmap_key_idxs = list(range(first_key + nl, first_key + nl + na))

    # 3. Walk type/typeSpec subchunks of pkg_grown_keys (they all come after typeStrings and keyStrings)
    type_end = type_strings_off + struct.unpack_from("<I", pkg_grown_keys, type_strings_off + 4)[0]
    key_end = key_strings_off + new_key_pool_size
    first_sub = max(pkg_hdr, type_end, key_end)

    has_vectors = any(is_vec for _n, _p, is_vec in norm_layers)
    layer_default_items: List[Tuple[int, Optional[int]]] = [
        (layer_key_idxs[i], layer_str_idxs[i] if norm_layers[i][2] else None)
        for i in range(nl)
    ]
    layer_xxxhdpi_items: List[Tuple[int, Optional[int]]] = [
        (layer_key_idxs[i], None if norm_layers[i][2] else layer_str_idxs[i])
        for i in range(nl)
    ]
    mipmap_mdpi_items: List[Tuple[int, Optional[int]]] = [
        (mipmap_key_idxs[i], legacy_str_idxs[i]) for i in range(na)
    ]
    mipmap_anydpi_items: List[Tuple[int, Optional[int]]] = [
        (mipmap_key_idxs[i], xml_str_idxs[i]) for i in range(na)
    ]

    targets: Dict[Tuple[int, int, int], Tuple[int, List[Tuple[int, Optional[int]]]]] = {}
    if has_vectors:
        targets[(drawable_tid, 0, 0)] = (old_d_count, layer_default_items)
    targets[(drawable_tid, DENSITY_XXXHIGH, 4)] = (old_d_count, layer_xxxhdpi_items)
    targets[(mipmap_tid, DENSITY_MDPI, 4)] = (old_m_count, mipmap_mdpi_items)
    targets[(mipmap_tid, DENSITY_ANY, 26)] = (old_m_count, mipmap_anydpi_items)

    # Parse all sub-chunks into list so we can update in place and insert missing configs in canonical type order
    subchunks: List[Tuple[int, bytes]] = []  # (type_id_or_0, chunk_bytes)
    pos = first_sub
    limit = len(pkg_grown_keys)
    matched_targets: Set[Tuple[int, int, int]] = set()

    while pos + 8 <= limit:
        st, _shdr, ssize = struct.unpack_from("<HHI", pkg_grown_keys, pos)
        if ssize < 8:
            break
        raw_chunk = bytes(pkg_grown_keys[pos : pos + ssize])
        tid = raw_chunk[8] if st in (RES_TABLE_TYPE, RES_TABLE_TYPE_SPEC) else 0
        if st == RES_TABLE_TYPE_SPEC:
            if tid == drawable_tid:
                c = bytearray(raw_chunk)
                struct.pack_into("<I", c, 4, len(c) + 4 * nl)
                struct.pack_into("<I", c, 12, old_d_count + nl)
                flag = ACONFIGURATION_DENSITY
                c.extend(struct.pack("<%dI" % nl, *([flag] * nl)))
                raw_chunk = bytes(c)
            elif tid == mipmap_tid:
                c = bytearray(raw_chunk)
                struct.pack_into("<I", c, 4, len(c) + 4 * na)
                struct.pack_into("<I", c, 12, old_m_count + na)
                flag = ACONFIGURATION_VERSION | ACONFIGURATION_DENSITY
                c.extend(struct.pack("<%dI" % na, *([flag] * na)))
                raw_chunk = bytes(c)
        elif st == RES_TABLE_TYPE:
            for (t_tid, t_den, t_sdk), (t_old_cnt, t_items) in targets.items():
                if tid == t_tid and (t_tid, t_den, t_sdk) not in matched_targets and _config_matches(raw_chunk, t_den, t_sdk):
                    raw_chunk = _extend_existing_type_chunk(raw_chunk, t_old_cnt, t_items)
                    matched_targets.add((t_tid, t_den, t_sdk))
                    break
        subchunks.append((tid, raw_chunk))
        pos += ssize

    # Insert any missing target config chunks right after the last chunk of their type_id
    for (t_tid, t_den, t_sdk), (t_old_cnt, t_items) in targets.items():
        if (t_tid, t_den, t_sdk) in matched_targets:
            continue
        new_chunk = _build_full_type_chunk(t_tid, t_old_cnt, t_items, t_den, t_sdk)
        insert_at = len(subchunks)
        for idx_c in range(len(subchunks) - 1, -1, -1):
            if subchunks[idx_c][0] == t_tid:
                insert_at = idx_c + 1
                break
        subchunks.insert(insert_at, (t_tid, new_chunk))

    new_pkg = bytearray(pkg_grown_keys[:first_sub])
    for _tid, chunk_b in subchunks:
        new_pkg.extend(chunk_b)
    struct.pack_into("<I", new_pkg, 4, len(new_pkg))
    struct.pack_into("<4I", new_pkg, 268, type_strings_off, last_pub_type, key_strings_off, last_pub_key)

    out = bytearray(grown[:pkg_pos])
    out.extend(new_pkg)
    out.extend(grown[pkg_pos + pkg_size :])
    struct.pack_into("<I", out, 4, len(out))

    layer_ids = [(package_id << 24) | (drawable_tid << 16) | (old_d_count + i) for i in range(nl)]
    mipmap_ids = [(package_id << 24) | (mipmap_tid << 16) | (old_m_count + i) for i in range(na)]
    return bytes(out), mipmap_ids, layer_ids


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
