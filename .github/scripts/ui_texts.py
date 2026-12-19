#!/usr/bin/env python3
"""Print the visible text on a uiautomator screen dump, with phone-like numbers hidden.

Usage: ui_texts.py DUMP_FILE
Prints one line per distinct non-empty text, in screen order. Any run of digits that looks like a
phone number (with or without spaces or a plus sign) is replaced with [number], so the output is
safe to keep in the test results.
"""
import re
import sys
import xml.etree.ElementTree as ET

PHONE_LIKE = re.compile(r"\+?\d[\d ]{6,}\d")


def main() -> int:
    root = ET.parse(sys.argv[1]).getroot()
    seen = set()
    for node in root.iter("node"):
        text = (node.get("text") or "").strip()
        if not text or text in seen:
            continue
        seen.add(text)
        print(PHONE_LIKE.sub("[number]", text))
    return 0


if __name__ == "__main__":
    sys.exit(main())
