"校验中英文界面文案，防止翻译遗漏或替换参数时发生类型错误。"
from pathlib import Path
import re
import unittest
import xml.etree.ElementTree as ET


RES = Path(__file__).resolve().parents[1] / "lib_base/src/main/res"


def placeholders(folder):
    result = {}
    for name in ("base_actions.xml", "base_ui.xml"):
        for item in ET.parse(RES / folder / name).findall("string"):
            # 翻译可以调换语序，但参数编号和类型必须一致。
            result[item.attrib["name"]] = sorted(re.findall(r"%\d+\$[a-zA-Z]|%%", item.text or ""))
    return result


class UiStringsTest(unittest.TestCase):
    def test_english_matches_default(self):
        default = placeholders("values")
        english = placeholders("values-en")
        self.assertEqual(default.keys(), english.keys())
        for key, args in default.items():
            with self.subTest(resource=key):
                self.assertEqual(args, english[key])
