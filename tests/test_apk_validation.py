import os
import pathlib
import struct
import sys
import tempfile
import unittest
import zipfile

ROOT = pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))

from imbatok import apkzip, axml, manifest, resadd, validate, vector, widget


def _minimal_arsc() -> bytes:
    """Construct a valid minimal RES_TABLE with one empty string pool and no packages."""
    pool = resadd._pool([])
    header = struct.pack("<HHII", resadd.RES_TABLE, 12, 12 + len(pool), 0)
    return header + pool


def _minimal_manifest() -> axml.Axml:
    doc = axml.Axml(axml.StringPool([], axml.StringPool.UTF8, b"", []), [], [])
    m = doc.make_element("manifest")
    app = doc.make_element("application")
    doc.set_attr_string(app, "label", "ImbaTok")
    act = doc.make_element("activity")
    doc.set_attr_string(act, "name", "com.test.imbatok.MainActivity")
    doc.set_attr_bool(act, "exported", True)
    filt = doc.make_element("intent-filter")
    action = doc.make_element("action")
    doc.set_attr_string(action, "name", manifest.MAIN_ACTION)
    cat = doc.make_element("category")
    doc.set_attr_string(cat, "name", manifest.LAUNCHER_CATEGORY)
    doc.nodes = [
        m,
        app,
        act,
        filt,
        action,
        doc.close_element(action),
        cat,
        doc.close_element(cat),
        doc.close_element(filt),
        doc.close_element(act),
        doc.close_element(app),
        doc.close_element(m),
    ]
    doc.pending = []
    return doc


class ApkValidationTests(unittest.TestCase):
    def test_resadd_rejects_duplicate_package_id_or_name(self):
        base = _minimal_arsc()
        t = resadd.add_files(base, 0x33, "drawable", [("a_bg", "res/a.png")], "imbatok.layers")
        with self.assertRaises(ValueError):
            resadd.add_files(t, 0x33, "xml", [("w", "res/w.xml")], "imbatok.xml")
        with self.assertRaises(ValueError):
            resadd.add_files(t, 0x34, "xml", [("w", "res/w.xml")], "imbatok.layers")

    def test_launcher_entry_resolves_alias_chain_to_real_activity(self):
        doc = _minimal_manifest()
        alias = doc.make_element("activity-alias")
        doc.set_attr_string(alias, "name", "com.test.imbatok.SplashAlias")
        doc.set_attr_string(alias, "targetActivity", "com.test.imbatok.MainActivity")
        doc.set_attr_bool(alias, "exported", True)
        filt = doc.make_element("intent-filter")
        action = doc.make_element("action")
        doc.set_attr_string(action, "name", manifest.MAIN_ACTION)
        cat = doc.make_element("category")
        doc.set_attr_string(cat, "name", manifest.LAUNCHER_CATEGORY)
        app = manifest.application(doc)
        idx = doc.nodes.index(app) + 1
        doc.nodes[idx:idx] = [
            alias,
            filt,
            action,
            doc.close_element(action),
            cat,
            doc.close_element(cat),
            doc.close_element(filt),
            doc.close_element(alias),
        ]
        doc.pending = []
        entry, target = manifest.launcher_entry(doc)
        self.assertEqual(entry, "com.test.imbatok.SplashAlias")
        self.assertEqual(target, "com.test.imbatok.MainActivity")

    def test_full_package_ids_alignment_and_validate(self):
        base = _minimal_arsc()
        doc = _minimal_manifest()
        _entry, target = manifest.launcher_entry(doc)

        layers = [
            ("classic_bg", "res/imbatok/classic_bg.png"),
            ("classic_fg", "res/imbatok/classic_fg.png"),
            ("classic_mono", "res/imbatok/classic_mono.png"),
        ]
        t = resadd.add_files(base, 0x33, "drawable", layers, "imbatok.layers")
        t = resadd.add_adaptive_icons(
            t, 0x30, [("classic", "res/imbatok/classic.png", "res/imbatok/classic_adaptive.xml")]
        )
        t = resadd.add_files(t, widget.LAYOUT_PACKAGE, "layout", [("imbatok_widget", widget.LAYOUT_PATH)], "imbatok.layout")
        t = resadd.add_files(t, widget.XML_PACKAGE, "xml", [("imbatok_widget_info", widget.XML_PATH)], "imbatok.xml")

        res_id = (0x30 << 24) | (1 << 16) | 0
        manifest.add_icon_alias(doc, "com.imbatok.mod.Icon0", target, res_id, "ImbaTok", False)
        manifest.add_widget(doc, "com.imbatok.mod.CatWidget", widget.XML_ID)

        with tempfile.TemporaryDirectory() as td:
            src_zip = os.path.join(td, "src.apk")
            with zipfile.ZipFile(src_zip, "w") as zf:
                zf.writestr("AndroidManifest.xml", b"placeholder")
                zf.writestr("resources.arsc", b"placeholder")

            apk = apkzip.Apk(src_zip)
            apk.replace("AndroidManifest.xml", doc.build())
            apk.replace("resources.arsc", t, apkzip.STORED)
            apk.add("res/imbatok/classic.png", b"\x89PNG\r\n\x1a\n")
            apk.add("res/imbatok/classic_bg.png", b"\x89PNG\r\n\x1a\n")
            apk.add("res/imbatok/classic_fg.png", b"\x89PNG\r\n\x1a\n")
            apk.add("res/imbatok/classic_mono.png", b"\x89PNG\r\n\x1a\n")
            apk.add(
                "res/imbatok/classic_adaptive.xml",
                vector.build_adaptive((0x33 << 24) | (1 << 16), (0x33 << 24) | (1 << 16) | 1, (0x33 << 24) | (1 << 16) | 2),
            )
            apk.add(widget.LAYOUT_PATH, widget.layout_xml())
            apk.add(widget.XML_PATH, widget.info_xml())
            apk.add("lib/arm64-v8a/libtest.so", b"\x7fELF" + b"\x00" * 60, apkzip.STORED)

            out_apk = os.path.join(td, "out.apk")
            apk.write(out_apk)
            apk.close()

            report = validate.validate_apk(out_apk, require_signature_block=False)
            self.assertTrue(any("1 stored .so 16KB" in r for r in report), report)
            self.assertTrue(any("0x30, 0x31, 0x32, 0x33" in r for r in report), report)

    def test_single_package_adaptive_icons_aapt2_dump(self):
        import shutil
        import subprocess
        from PIL import Image
        import io as _io

        base = _minimal_arsc()
        doc = _minimal_manifest()
        _entry, target = manifest.launcher_entry(doc)

        layers = [
            ("ic_imbatok_classic_bg", "res/imbatok/classic_bg.png", False),
            ("ic_imbatok_classic_fg", "res/imbatok/classic_fg.png", False),
            ("ic_imbatok_classic_mono", "res/imbatok/classic_mono.png", False),
            ("ic_imbatok_amoled_bg", "res/imbatok/amoled_bg.xml", True),
            ("ic_imbatok_amoled_fg", "res/imbatok/amoled_fg.png", False),
            ("ic_imbatok_amoled_mono", "res/imbatok/amoled_mono.png", False),
        ]
        adaptive = [
            ("ic_imbatok_classic", "res/imbatok/classic_mdpi.png", "res/imbatok/classic_adaptive.xml"),
            ("ic_imbatok_amoled", "res/imbatok/amoled_mdpi.png", "res/imbatok/amoled_adaptive.xml"),
        ]
        t = resadd.add_adaptive_package(base, 0x30, layers, adaptive, "imbatok")
        classic_id = (0x30 << 24) | (2 << 16) | 0
        amoled_id = (0x30 << 24) | (2 << 16) | 1
        manifest.set_app_icons(doc, classic_id)
        manifest.add_icon_alias(doc, "com.imbatok.mod.Icon0", target, classic_id, "ImbaTok", False)
        manifest.add_icon_alias(doc, "com.imbatok.mod.Icon1", target, amoled_id, "ImbaTok", False)
        native_alias = doc.make_element("activity-alias")
        doc.set_attr_string(native_alias, "name", "com.ss.android.ugc.aweme.splash.ApplinkHookActivity")
        doc.set_attr_string(native_alias, "targetActivity", target)
        doc.set_attr_bool(native_alias, "exported", True)
        doc.insert_into(manifest.application(doc), [native_alias, doc.close_element(native_alias)])

        buf = _io.BytesIO()
        Image.new("RGBA", (192, 192), (10, 20, 30, 255)).save(buf, "PNG")
        sample_png = buf.getvalue()
        vec_xml = vector.build(108, [(0xFF000000, "M0,0H108V108H0Z")])

        with tempfile.TemporaryDirectory() as td:
            src_zip = os.path.join(td, "src.apk")
            with zipfile.ZipFile(src_zip, "w") as zf:
                zf.writestr("AndroidManifest.xml", b"placeholder")
                zf.writestr("resources.arsc", b"placeholder")

            apk = apkzip.Apk(src_zip)
            apk.replace("AndroidManifest.xml", doc.build())
            apk.replace("resources.arsc", t, apkzip.STORED)
            for key in ("classic", "amoled"):
                apk.add(f"res/imbatok/{key}_mdpi.png", sample_png)
                apk.add(f"res/imbatok/{key}_fg.png", sample_png)
                apk.add(f"res/imbatok/{key}_mono.png", sample_png)
            apk.add("res/imbatok/classic_bg.png", sample_png)
            apk.add("res/imbatok/amoled_bg.xml", vec_xml)
            apk.add(
                "res/imbatok/classic_adaptive.xml",
                vector.build_adaptive(
                    (0x30 << 24) | (1 << 16) | 0,
                    (0x30 << 24) | (1 << 16) | 1,
                    (0x30 << 24) | (1 << 16) | 2,
                ),
            )
            apk.add(
                "res/imbatok/amoled_adaptive.xml",
                vector.build_adaptive(
                    (0x30 << 24) | (1 << 16) | 3,
                    (0x30 << 24) | (1 << 16) | 4,
                    (0x30 << 24) | (1 << 16) | 5,
                ),
            )
            out_apk = os.path.join(td, "out.apk")
            apk.write(out_apk)
            apk.close()

            report = validate.validate_apk(out_apk, require_signature_block=False)
            self.assertTrue(any("0x30" in r for r in report), report)

            aapt2 = shutil.which("aapt2")
            if not aapt2:
                for cand in (
                    r"C:\Users\Legion\AppData\Local\Android\Sdk\build-tools\35.0.0\aapt2.exe",
                    r"C:\Users\Legion\AppData\Local\Android\Sdk\build-tools\37.0.0\aapt2.exe",
                ):
                    if os.path.isfile(cand):
                        aapt2 = cand
                        break
            if aapt2 and os.path.isfile(aapt2):
                res = subprocess.run([aapt2, "dump", "resources", out_apk], capture_output=True, text=True, check=True)
                out = res.stdout
                self.assertIn("0x30020000", out)
                self.assertIn("0x30020001", out)
                self.assertIn("anydpi-v26", out)
                self.assertIn("res/imbatok/classic_adaptive.xml", out)
                self.assertIn("res/imbatok/amoled_adaptive.xml", out)
                self.assertIn("res/imbatok/amoled_bg.xml", out)
                self.assertIn("mdpi", out)
                self.assertIn("res/imbatok/classic_mdpi.png", out)
                self.assertNotIn("res/imbatok/classic_mdpi.png\" (xxxhdpi", out)

                tree = subprocess.run([aapt2, "dump", "xmltree", "--file", "AndroidManifest.xml", out_apk],
                                      capture_output=True, text=True, check=True).stdout
                self.assertIn("android:icon", tree)
                self.assertIn("android:roundIcon", tree)
                self.assertIn("@0x30020000", tree)
                self.assertIn("@0x30020001", tree)

    def test_native_0x7f_package_adaptive_icons_aapt2_roundtrip(self):
        import io as _io
        import shutil
        import subprocess
        from PIL import Image

        aapt2 = shutil.which("aapt2")
        if not aapt2:
            for cand in (
                r"C:\Users\Legion\AppData\Local\Android\Sdk\build-tools\35.0.0\aapt2.exe",
                r"C:\Users\Legion\AppData\Local\Android\Sdk\build-tools\37.0.0\aapt2.exe",
            ):
                if os.path.isfile(cand):
                    aapt2 = cand
                    break
        android_jar = r"C:\Users\Legion\AppData\Local\Android\Sdk\platforms\android-35\android.jar"
        if not aapt2 or not os.path.isfile(aapt2) or not os.path.isfile(android_jar):
            self.skipTest("Android SDK aapt2 / android.jar not available")

        buf = _io.BytesIO()
        Image.new("RGBA", (192, 192), (10, 20, 30, 255)).save(buf, "PNG")
        sample_png = buf.getvalue()
        small_buf = _io.BytesIO()
        Image.new("RGBA", (48, 48), (10, 20, 30, 255)).save(small_buf, "PNG")
        mdpi_png = small_buf.getvalue()
        vec_xml = vector.build(108, [(0xFF000000, "M0,0H108V108H0Z")])

        keys = ("classic", "light", "material_you", "liquid_glass", "amoled", "neon_pulse")

        for sparse in (False, True):
            with self.subTest(sparse=sparse):
                with tempfile.TemporaryDirectory() as td:
                    res_dir = os.path.join(td, "res")
                    for d in ("drawable", "drawable-xxxhdpi", "mipmap-mdpi", "mipmap-anydpi-v26"):
                        os.makedirs(os.path.join(res_dir, d), exist_ok=True)
                    with open(os.path.join(res_dir, "drawable-xxxhdpi", "ic_orig_bg.png"), "wb") as f:
                        f.write(sample_png)
                    with open(os.path.join(res_dir, "drawable", "ic_orig_vec.xml"), "w", encoding="utf-8") as f:
                        f.write('<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24"><path android:fillColor="#FF000000" android:pathData="M0,0h24v24h-24z"/></vector>')
                    with open(os.path.join(res_dir, "mipmap-mdpi", "ic_launcher.png"), "wb") as f:
                        f.write(mdpi_png)
                    with open(os.path.join(res_dir, "mipmap-anydpi-v26", "ic_launcher.xml"), "w", encoding="utf-8") as f:
                        f.write('<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android"><background android:drawable="@drawable/ic_orig_bg"/><foreground android:drawable="@drawable/ic_orig_vec"/></adaptive-icon>')

                    man_xml = os.path.join(td, "AndroidManifest.xml")
                    with open(man_xml, "w", encoding="utf-8") as f:
                        f.write(
                            '<manifest xmlns:android="http://schemas.android.com/apk/res/android" '
                            'package="com.zhiliaoapp.musically" android:versionCode="1" android:versionName="1.0">'
                            '<uses-sdk android:minSdkVersion="24" android:targetSdkVersion="35"/>'
                            '<application android:label="TikTok" android:icon="@mipmap/ic_launcher" android:roundIcon="@mipmap/ic_launcher">'
                            '<activity android:name="com.ss.android.ugc.aweme.main.MainActivity" android:exported="true">'
                            '<intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>'
                            '</activity></application></manifest>'
                        )
                    flat = os.path.join(td, "compiled.zip")
                    subprocess.run([aapt2, "compile", "--dir", res_dir, "-o", flat], check=True)
                    base_apk = os.path.join(td, "base.apk")
                    link_cmd = [aapt2, "link", "-I", android_jar, "--manifest", man_xml, "-o", base_apk, flat]
                    if sparse:
                        link_cmd.append("--enable-sparse-encoding")
                    subprocess.run(link_cmd, check=True)

                    apk = apkzip.Apk(base_apk)
                    try:
                        doc = axml.Axml.parse(apk.read("AndroidManifest.xml"))
                        _entry, target = manifest.launcher_entry(doc)
                        arsc_bytes = apk.read("resources.arsc")

                        plan = resadd.plan_app_package_ids(arsc_bytes, resadd.APP_PACKAGE_ID)
                        self.assertIsNotNone(plan)
                        drawable_tid, old_d_count, mipmap_tid, old_m_count = plan

                        layer_entries = []
                        adaptive_entries = []
                        layer_idx = 0
                        for key in keys:
                            legacy_path = f"res/mipmap-mdpi-v4/ic_imbatok_{key}.png"
                            apk.add(legacy_path, mdpi_png)
                            if key == "amoled":
                                bg_path = "res/drawable/ic_imbatok_amoled_bg.xml"
                                apk.add(bg_path, vec_xml)
                                layer_entries.append(("ic_imbatok_amoled_bg", bg_path, True))
                            else:
                                bg_path = f"res/drawable-xxxhdpi-v4/ic_imbatok_{key}_bg.png"
                                apk.add(bg_path, sample_png)
                                layer_entries.append((f"ic_imbatok_{key}_bg", bg_path, False))
                            for suffix in ("_fg.png", "_mono.png"):
                                lp = f"res/drawable-xxxhdpi-v4/ic_imbatok_{key}{suffix}"
                                apk.add(lp, sample_png)
                                layer_entries.append((f"ic_imbatok_{key}{suffix[:-4]}", lp, False))

                            bg_id = (0x7F << 24) | (drawable_tid << 16) | (old_d_count + layer_idx)
                            fg_id = (0x7F << 24) | (drawable_tid << 16) | (old_d_count + layer_idx + 1)
                            mono_id = (0x7F << 24) | (drawable_tid << 16) | (old_d_count + layer_idx + 2)
                            layer_idx += 3

                            xml_path = f"res/mipmap-anydpi-v26/ic_imbatok_{key}.xml"
                            apk.add(xml_path, vector.build_adaptive(bg_id, fg_id, mono_id))
                            adaptive_entries.append((f"ic_imbatok_{key}", legacy_path, xml_path))

                        extended, mipmap_ids, _layer_ids = resadd.add_adaptive_into_app_package(
                            arsc_bytes, layer_entries, adaptive_entries, package_id=0x7F
                        )
                        self.assertEqual(len(mipmap_ids), 6)
                        for idx_m, rid in enumerate(mipmap_ids):
                            self.assertEqual((rid >> 24) & 0xFF, 0x7F)
                            self.assertEqual((rid >> 16) & 0xFF, mipmap_tid)
                            self.assertEqual(rid & 0xFFFF, old_m_count + idx_m)

                        manifest.set_app_icons(doc, mipmap_ids[0])
                        for idx_m, rid in enumerate(mipmap_ids):
                            manifest.add_icon_alias(doc, f"com.imbatok.mod.Icon{idx_m}", target, rid, "ImbaTok", False)

                        apk.replace("AndroidManifest.xml", doc.build())
                        apk.replace("resources.arsc", extended, apkzip.STORED)
                        out_apk = os.path.join(td, "out.apk")
                        apk.write(out_apk)
                    finally:
                        apk.close()

                    report = validate.validate_apk(out_apk, require_signature_block=False)
                    self.assertTrue(any("resources.arsc ok" in r for r in report), report)

                    res_dump = subprocess.run([aapt2, "dump", "resources", out_apk], capture_output=True, text=True, check=True).stdout
                    for key, rid in zip(keys, mipmap_ids):
                        self.assertIn(f"0x{rid:08x}", res_dump)
                        self.assertIn(f"res/mipmap-anydpi-v26/ic_imbatok_{key}.xml", res_dump)
                        self.assertIn(f"res/mipmap-mdpi-v4/ic_imbatok_{key}.png", res_dump)

                    badging = subprocess.run([aapt2, "dump", "badging", out_apk], capture_output=True, text=True, check=True).stdout
                    self.assertIn("application-icon-", badging)

                    tree = subprocess.run([aapt2, "dump", "xmltree", "--file", "AndroidManifest.xml", out_apk], capture_output=True, text=True, check=True).stdout
                    self.assertIn(f"@0x{mipmap_ids[0]:08x}", tree)
                    self.assertIn(f"@0x{mipmap_ids[4]:08x}", tree)


if __name__ == "__main__":
    unittest.main()
