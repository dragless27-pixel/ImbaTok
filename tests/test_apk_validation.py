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
            ("ic_imbatok_light_bg", "res/imbatok/light_bg.png"),
            ("ic_imbatok_light_fg", "res/imbatok/light_fg.png"),
            ("ic_imbatok_light_mono", "res/imbatok/light_mono.png"),
        ]
        adaptive = [
            ("ic_imbatok_light", "res/imbatok/light.png", "res/imbatok/light_adaptive.xml"),
        ]
        t = resadd.add_adaptive_package(base, 0x30, layers, adaptive, "imbatok")
        res_id = (0x30 << 24) | (2 << 16) | 0
        manifest.add_icon_alias(doc, "com.imbatok.mod.Icon0", target, res_id, "ImbaTok", False)

        buf = _io.BytesIO()
        Image.new("RGBA", (192, 192), (10, 20, 30, 255)).save(buf, "PNG")
        sample_png = buf.getvalue()

        with tempfile.TemporaryDirectory() as td:
            src_zip = os.path.join(td, "src.apk")
            with zipfile.ZipFile(src_zip, "w") as zf:
                zf.writestr("AndroidManifest.xml", b"placeholder")
                zf.writestr("resources.arsc", b"placeholder")

            apk = apkzip.Apk(src_zip)
            apk.replace("AndroidManifest.xml", doc.build())
            apk.replace("resources.arsc", t, apkzip.STORED)
            apk.add("res/imbatok/light.png", sample_png)
            apk.add("res/imbatok/light_bg.png", sample_png)
            apk.add("res/imbatok/light_fg.png", sample_png)
            apk.add("res/imbatok/light_mono.png", sample_png)
            apk.add(
                "res/imbatok/light_adaptive.xml",
                vector.build_adaptive(
                    (0x30 << 24) | (1 << 16) | 0,
                    (0x30 << 24) | (1 << 16) | 1,
                    (0x30 << 24) | (1 << 16) | 2,
                ),
            )
            out_apk = os.path.join(td, "out.apk")
            apk.write(out_apk)
            apk.close()

            report = validate.validate_apk(out_apk, require_signature_block=False)
            self.assertTrue(any("0x30" in r for r in report), report)

            aapt2 = shutil.which("aapt2") or r"C:\Users\Legion\AppData\Local\Android\Sdk\build-tools\37.0.0\aapt2.exe"
            if os.path.isfile(aapt2):
                res = subprocess.run([aapt2, "dump", "resources", out_apk], capture_output=True, text=True, check=True)
                out = res.stdout
                self.assertIn("0x30020000", out)
                self.assertIn("xxxhdpi", out)
                self.assertIn("anydpi-v26", out)
                self.assertIn("res/imbatok/light_adaptive.xml", out)
                self.assertIn("res/imbatok/light.png", out)


if __name__ == "__main__":
    unittest.main()
