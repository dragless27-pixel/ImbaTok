"""Post-build APK structure, manifest, resource table, alignment, and signature checks."""

from __future__ import annotations

import os
import struct
from typing import Dict, List, Set, Tuple

from .apkzip import Apk, LOCAL_SIG, STORED, ALIGNMENT, PAGE_ALIGNMENT
from .arsc import (
    Arsc,
    RES_TABLE,
    RES_TABLE_PACKAGE,
    RES_TABLE_TYPE,
    RES_TABLE_TYPE_SPEC,
    RES_STRING_POOL,
    TYPE_STRING,
)
from .axml import Axml, TYPE_REFERENCE


def _data_offset(handle, entry) -> int:
    handle.seek(entry.source_offset)
    head = handle.read(30)
    sig, _ver, _flag, _method, _t, _d, _crc, _cs, _us, name_len, extra_len = struct.unpack(
        "<IHHHHHIIIHH", head
    )
    if sig != LOCAL_SIG:
        raise RuntimeError("invalid local ZIP header for %s" % entry.name)
    return entry.source_offset + 30 + name_len + extra_len


def _scan_arsc(arsc_bytes: bytes, apk_names: Set[str]) -> Tuple[Set[int], Dict[int, Set[int]]]:
    """Verify unique package IDs/names, valid entry keys, and existing file targets."""
    kind, header_size, total_size = struct.unpack_from("<HHI", arsc_bytes, 0)
    if kind != RES_TABLE:
        raise RuntimeError("resources.arsc does not start with RES_TABLE")

    arsc = Arsc(arsc_bytes)
    global_count = len(arsc.strings)

    seen_ids: Set[int] = set()
    seen_names: Set[str] = set()
    res_ids: Dict[int, Set[int]] = {}

    pos = header_size
    limit = min(len(arsc_bytes), total_size)
    while pos + 8 <= limit:
        ctype, chdr, csize = struct.unpack_from("<HHI", arsc_bytes, pos)
        if csize < 8:
            raise RuntimeError("corrupt chunk in resources.arsc at %d" % pos)
        if ctype == RES_TABLE_PACKAGE:
            pkg_id = struct.unpack_from("<I", arsc_bytes, pos + 8)[0]
            pkg_name = (
                arsc_bytes[pos + 12 : pos + 268]
                .decode("utf-16-le", "replace")
                .split("\x00", 1)[0]
            )
            if pkg_id in seen_ids:
                raise RuntimeError(
                    "duplicate package ID 0x%02X (%s) in resources.arsc" % (pkg_id, pkg_name)
                )
            if pkg_name and pkg_name in seen_names:
                raise RuntimeError(
                    "duplicate package name %r (0x%02X) in resources.arsc" % (pkg_name, pkg_id)
                )
            seen_ids.add(pkg_id)
            if pkg_name:
                seen_names.add(pkg_name)

            # Deep-check custom ImbaTok packages (0x30..0x3F) AND validate 0x7F entries
            if (0x30 <= pkg_id <= 0x3F) or pkg_id == 0x7F:
                type_strings_off, _last_pub_type, key_strings_off, _last_pub_key = (
                    struct.unpack_from("<4I", arsc_bytes, pos + 268)
                )
                key_pool_count = struct.unpack_from("<I", arsc_bytes, pos + key_strings_off + 8)[0] if key_strings_off else 0
                if 0x30 <= pkg_id <= 0x3F:
                    key_pool = _read_pool_strings(arsc_bytes, pos + key_strings_off)
                    if len(set(key_pool)) != len(key_pool):
                        raise RuntimeError(
                            "duplicate resource key names in package 0x%02X (%s)" % (pkg_id, pkg_name)
                        )

                p_end = min(limit, pos + csize)
                sub = pos + chdr
                pkg_entry_ids: Set[int] = set()
                while sub + 8 <= p_end:
                    st, shdr, ssize = struct.unpack_from("<HHI", arsc_bytes, sub)
                    if ssize < 8:
                        break
                    if st == RES_TABLE_TYPE:
                        type_id = arsc_bytes[sub + 8]
                        tflags = arsc_bytes[sub + 9]
                        entry_count, entries_start = struct.unpack_from("<II", arsc_bytes, sub + 12)
                        if tflags & 0x01:  # FLAG_SPARSE
                            idx_off_pairs = [
                                (idx, off * 4)
                                for idx, off in (
                                    struct.unpack_from("<HH", arsc_bytes, sub + shdr + i * 4)
                                    for i in range(entry_count)
                                )
                            ]
                        elif tflags & 0x02:  # FLAG_OFFSET16
                            raw16 = struct.unpack_from("<%dH" % entry_count, arsc_bytes, sub + shdr)
                            idx_off_pairs = [
                                (idx, off * 4) for idx, off in enumerate(raw16) if off != 0xFFFF
                            ]
                        else:
                            raw32 = struct.unpack_from("<%dI" % entry_count, arsc_bytes, sub + shdr)
                            idx_off_pairs = [
                                (idx, off) for idx, off in enumerate(raw32) if off != 0xFFFFFFFF
                            ]

                        for idx, off in idx_off_pairs:
                            e_at = sub + entries_start + off
                            size_or_key, eflags = struct.unpack_from("<HH", arsc_bytes, e_at)
                            if eflags & 0x0008:  # ENTRY_FLAG_COMPACT
                                ekey = size_or_key
                                vtype = eflags >> 8
                                vdata = struct.unpack_from("<I", arsc_bytes, e_at + 4)[0]
                            else:
                                ekey = struct.unpack_from("<I", arsc_bytes, e_at + 4)[0]
                                if not (eflags & 0x0001):
                                    _vsize, _res0, vtype, vdata = struct.unpack_from(
                                        "<HBBI", arsc_bytes, e_at + size_or_key
                                    )
                                else:
                                    vtype, vdata = 0, 0
                            if key_pool_count and ekey >= key_pool_count:
                                raise RuntimeError(
                                    "package 0x%02X entry %d has invalid key index %d"
                                    % (pkg_id, idx, ekey)
                                )
                            rid = (pkg_id << 24) | (type_id << 16) | idx
                            pkg_entry_ids.add(rid)
                            if vtype == TYPE_STRING:
                                if vdata >= global_count:
                                    raise RuntimeError(
                                        "resource 0x%08X string index %d out of range"
                                        % (rid, vdata)
                                    )
                                target_path = arsc.strings.get(vdata)
                                if target_path and target_path.startswith("res/") and target_path not in apk_names:
                                    if pkg_id != 0x7F or "/ic_imbatok_" in target_path:
                                        raise RuntimeError(
                                            "resource 0x%08X points to missing APK file %s"
                                            % (rid, target_path)
                                        )
                    sub += ssize
                res_ids[pkg_id] = pkg_entry_ids
        pos += csize
    return seen_ids, res_ids


def _read_pool_strings(data: bytes, pool_at: int) -> List[str]:
    kind, header_size, _size = struct.unpack_from("<HHI", data, pool_at)
    if kind != RES_STRING_POOL:
        return []
    count, _sc, flags, strings_start, _styles = struct.unpack_from("<5I", data, pool_at + 8)
    utf8 = bool(flags & (1 << 8))
    offsets = struct.unpack_from("<%dI" % count, data, pool_at + header_size)
    base = pool_at + strings_start
    out = []
    for off in offsets:
        p = base + off
        if utf8:
            c_len = data[p]
            p += 2 if (c_len & 0x80) else 1
            b_len = data[p]
            if b_len & 0x80:
                b_len = ((b_len & 0x7F) << 8) | data[p + 1]
                p += 2
            else:
                p += 1
            out.append(data[p : p + b_len].decode("utf-8", "replace"))
        else:
            c_len = struct.unpack_from("<H", data, p)[0]
            p += 4 if (c_len & 0x8000) else 2
            if c_len & 0x8000:
                c_len = ((c_len & 0x7FFF) << 16) | struct.unpack_from("<H", data, p - 2)[0]
            out.append(data[p : p + c_len * 2].decode("utf-16-le", "replace"))
    return out


def validate_apk(apk_path: str, require_signature_block: bool = True) -> List[str]:
    """Validate APK zip alignment, signature block, resources.arsc, and AndroidManifest.xml."""
    report: List[str] = []
    apk = Apk(apk_path)
    try:
        names = set(apk.names())
        if "resources.arsc" not in names:
            raise RuntimeError("missing resources.arsc in APK")
        if "AndroidManifest.xml" not in names:
            raise RuntimeError("missing AndroidManifest.xml in APK")

        # 1. Check alignment of resources.arsc and stored native .so libraries
        arsc_entry = apk.index["resources.arsc"]
        if arsc_entry.method != STORED:
            raise RuntimeError("resources.arsc must be STORED (uncompressed)")
        arsc_off = _data_offset(apk.file, arsc_entry)
        if arsc_off % ALIGNMENT != 0:
            raise RuntimeError("resources.arsc offset %d is not 4-byte aligned" % arsc_off)

        stored_so = 0
        misaligned_so: List[str] = []
        for entry in apk.entries:
            if entry.method == STORED and entry.name.endswith(".so"):
                stored_so += 1
                off = _data_offset(apk.file, entry)
                if off % PAGE_ALIGNMENT != 0:
                    misaligned_so.append("%s@%d" % (entry.name, off))
        if misaligned_so:
            raise RuntimeError(
                "stored native libraries not 16 KB aligned: %s" % ", ".join(misaligned_so[:5])
            )
        report.append("alignment ok (resources.arsc 4B, %d stored .so 16KB)" % stored_so)

        # 2. Check APK Signing Block v2/v3 magic before central directory
        if require_signature_block:
            apk_size = os.path.getsize(apk_path)
            apk.file.seek(0)
            tail_read = apk.file.read(min(apk_size, 256))
            # Check CD start - 16 bytes for APK Sig Block 42 magic
            from .apkzip import EOCD_SIG
            apk.file.seek(max(0, apk_size - 66000))
            blob = apk.file.read(min(apk_size, 66000))
            eocd_at = blob.rfind(struct.pack("<I", EOCD_SIG))
            cd_offset = struct.unpack_from("<I", blob, eocd_at + 16)[0]
            if cd_offset < 16:
                raise RuntimeError("APK has no APK Signing Block v2/v3")
            apk.file.seek(cd_offset - 16)
            magic = apk.file.read(16)
            if magic != b"APK Sig Block 42":
                raise RuntimeError("APK Signing Block 42 missing before central directory (v2/v3 required)")
            report.append("APK Signing Block v2/v3 present")

        # 3. Validate resources.arsc chunks, package IDs, keys, and res file references
        arsc_bytes = apk.read("resources.arsc")
        seen_ids, pkg_entries = _scan_arsc(arsc_bytes, names)
        report.append(
            "resources.arsc ok (%d packages: %s)"
            % (len(seen_ids), ", ".join("0x%02X" % pid for pid in sorted(seen_ids) if pid >= 0x30) or "base")
        )

        # 4. Validate AndroidManifest.xml and activity-aliases
        manifest = Axml.parse(apk.read("AndroidManifest.xml"))
        app_el = manifest.elements("application")
        if app_el:
            for attr_name in ("icon", "roundIcon"):
                app_attr = manifest.attr(app_el[0], attr_name)
                if app_attr is not None and app_attr.kind == TYPE_REFERENCE:
                    pkg = (app_attr.data >> 24) & 0xFF
                    if pkg in pkg_entries and app_attr.data not in pkg_entries[pkg]:
                        raise RuntimeError(
                            "<application> android:%s points to missing resource 0x%08X"
                            % (attr_name, app_attr.data)
                        )
        activities = set()
        seen_components: Set[str] = set()
        for act in manifest.elements("activity"):
            cname = manifest.attr_string(act, "name")
            if cname:
                activities.add(cname)
                seen_components.add(cname)

        alias_count = 0
        for alias in manifest.elements("activity-alias"):
            alias_count += 1
            aname = manifest.attr_string(alias, "name")
            target = manifest.attr_string(alias, "targetActivity")
            if not aname:
                raise RuntimeError("<activity-alias> is missing android:name")
            if aname in seen_components:
                raise RuntimeError("duplicate component name %s in manifest" % aname)
            seen_components.add(aname)
            if not target or target not in activities:
                raise RuntimeError(
                    "<activity-alias> %s has invalid targetActivity=%r (not a declared <activity>)"
                    % (aname, target)
                )
            exp = manifest.attr(alias, "exported")
            if exp is None or exp.data == 0:
                raise RuntimeError("<activity-alias> %s is not android:exported=true" % aname)
            for attr_name in ("icon", "roundIcon"):
                icon_attr = manifest.attr(alias, attr_name)
                if icon_attr is None:
                    if aname.startswith("com.imbatok.mod.Icon"):
                        raise RuntimeError("<activity-alias> %s is missing android:%s reference" % (aname, attr_name))
                    continue
                if icon_attr.kind == TYPE_REFERENCE:
                    pkg = (icon_attr.data >> 24) & 0xFF
                    if pkg in pkg_entries and icon_attr.data not in pkg_entries[pkg]:
                        raise RuntimeError(
                            "<activity-alias> %s android:%s points to missing icon resource 0x%08X"
                            % (aname, attr_name, icon_attr.data)
                        )
                elif aname.startswith("com.imbatok.mod.Icon"):
                    raise RuntimeError("<activity-alias> %s android:%s is not a resource reference" % (aname, attr_name))
        report.append("manifest ok (%d activities, %d activity-aliases)" % (len(activities), alias_count))
        return report
    finally:
        apk.close()
