#!/usr/bin/env python3
"""Hide the typed phone number in a screenshot.

Usage: mask_screen.py DUMP_FILE IN_PNG OUT_PNG
Reads the uiautomator screen dump to find every control that holds the number (the number box, and any
text with a phone-like run of digits), then draws black boxes over those controls in a copy of the screenshot.
Exits 0 when the masked copy was written, 1 otherwise. The original screenshot is never changed.
"""
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

BOUNDS = re.compile(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]")
PHONE_LIKE = re.compile(r"\+?\d[\d ]{6,}\d")


def hidden_boxes(dump_path):
    boxes = []
    root = ET.parse(dump_path).getroot()
    for node in root.iter("node"):
        text = node.get("text") or ""
        is_number_box = node.get("class") == "android.widget.EditText"
        if not (is_number_box or PHONE_LIKE.search(text)):
            continue
        match = BOUNDS.fullmatch(node.get("bounds") or "")
        if not match:
            continue
        x1, y1, x2, y2 = map(int, match.groups())
        if x2 > x1 and y2 > y1:
            boxes.append((x1, y1, x2, y2))
    return boxes


def main() -> int:
    dump_path, in_png, out_png = sys.argv[1], sys.argv[2], sys.argv[3]
    boxes = hidden_boxes(dump_path)
    cmd = ["convert", in_png]
    for x1, y1, x2, y2 in boxes:
        cmd += ["-fill", "black", "-draw", f"rectangle {x1},{y1} {x2},{y2}"]
    cmd.append(out_png)
    try:
        subprocess.run(cmd, check=True, timeout=120)
    except (OSError, subprocess.SubprocessError):
        return 1
    print(f"Hidden areas: {len(boxes)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
