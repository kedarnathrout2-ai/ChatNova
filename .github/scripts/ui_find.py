#!/usr/bin/env python3
"""Find a control in a uiautomator screen dump.

Usage: ui_find.py DUMP_FILE MODE VALUE
MODE is "text" (exact text), "contains" (text contains VALUE) or "class" (exact class name).
Prints "CENTRE_X CENTRE_Y ENABLED CLICKABLE" for the first match and exits 0.
Exits 1 when nothing matches.
"""
import re
import sys
import xml.etree.ElementTree as ET

BOUNDS = re.compile(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]")


def main() -> int:
    path, mode, value = sys.argv[1], sys.argv[2], sys.argv[3]
    root = ET.parse(path).getroot()
    for node in root.iter("node"):
        text = node.get("text", "")
        if mode == "text" and text != value:
            continue
        if mode == "contains" and value not in text:
            continue
        if mode == "class" and node.get("class", "") != value:
            continue
        match = BOUNDS.fullmatch(node.get("bounds", ""))
        if not match:
            continue
        x1, y1, x2, y2 = map(int, match.groups())
        if x2 <= x1 or y2 <= y1:
            continue
        print((x1 + x2) // 2, (y1 + y2) // 2, node.get("enabled", "?"), node.get("clickable", "?"))
        return 0
    return 1


if __name__ == "__main__":
    sys.exit(main())
