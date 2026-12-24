"校验中英文界面文案，防止翻译遗漏或替换参数时发生类型错误。"
from pathlib import Path
import re
import unittest
import xml.etree.ElementTree as ET


ROOT = Path(__file__).resolve().parents[1]
FORMAT = re.compile(r"%(?:\d+\$)?(?:\.\d+)?[a-zA-Z%]")


def placeholders(folder):
    result = {}
    for path in ROOT.glob(f"*/src/main/res/{folder}/*.xml"):
        for item in ET.parse(path).getroot().findall("string"):
            if item.get("translatable") == "false":
                continue
            # 不同模块可使用同名资源，加粗标签里的参数也需要检查。
            key = (path.relative_to(ROOT).parts[0], item.attrib["name"])
            text = "".join(item.itertext())
            result[key] = sorted(FORMAT.findall(text))
    return result


class UiStringsTest(unittest.TestCase):
    def test_english_matches_default(self):
        default = placeholders("values")
        english = placeholders("values-en")
        self.assertEqual(default.keys(), english.keys())
        for key, args in default.items():
            with self.subTest(resource=key):
                self.assertEqual(args, english[key])

    def test_error_translations_are_present_and_localized(self):
        for folder in ("values", "values-en"):
            path = ROOT / "lib_base/src/main/res" / folder / "base_messages.xml"
            for item in ET.parse(path).getroot().findall("string"):
                with self.subTest(folder=folder, resource=item.attrib["name"]):
                    text = "".join(item.itertext()).strip()
                    self.assertTrue(text)
                    self.assertEqual(bool(re.search("[一-龥]", text)), folder == "values")
