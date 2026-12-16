"""Lists the text and descriptions on screen, with where they are, from a `uiautomator dump` file.

usage: screen-text.py ui.xml
Get the file with `adb shell uiautomator dump /sdcard/ui.xml` and `adb pull /sdcard/ui.xml`.
"""
import re
import sys

sys.stdout.reconfigure(encoding='utf-8')
dump = open(sys.argv[1], encoding='utf-8').read()
for node in re.findall(r'<node [^>]*>', dump):
    text = re.search(r' text="([^"]*)"', node).group(1)
    description = re.search(r'content-desc="([^"]*)"', node).group(1)
    bounds = re.search(r'bounds="([^"]*)"', node).group(1)
    if text or description:
        print(repr(text), repr(description), bounds)
