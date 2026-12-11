"""Verify date selection and restore with disposable files on CameraDiaryQA."""
import os
from pathlib import Path
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

adb = Path(os.environ["ANDROID_HOME"]) / "platform-tools/adb"
package = "local.cameradiary"
def device(*args):
    return subprocess.check_output([str(adb), "-s", "emulator-5584", *args], text=True).strip()
assert device("emu", "avd", "name").splitlines()[0] == "CameraDiaryQA"
def click(label):
    device("shell", "uiautomator", "dump", "/sdcard/camera-day.xml")
    tree = ET.fromstring(device("shell", "cat", "/sdcard/camera-day.xml"))
    node = next(n for n in tree.iter("node") if n.get("text") == label and n.get("package") == package)
    x1,y1,x2,y2 = map(int,re.findall(r"\d+",node.get("bounds")))
    device("shell", "input", "tap", str((x1+x2)//2),str((y1+y2)//2))
def files(folder):
    return set(device("shell", "run-as", package, "ls", f"files/{folder}").splitlines())
device("install", "-r", sys.argv[1])
assert device("shell", "pm", "clear", package) == "Success"
device("shell","am","start","-W","-n",package+"/.Home")
click("同意并继续")
device("shell",f"run-as {package} sh -c 'touch -t 202610211215 files/trash/a.jpg files/trash/b.jpg && touch -t 202610201215 files/trash/c.jpg'")
click("回收站")
click("编辑")
click("全选当天")
click("取消当天全选")
click("全选当天")
click("恢复")
click("确定")
device("shell", "uiautomator", "dump", "/sdcard/camera-day-result.xml")
album, trash = files("album"), files("trash")
assert album == {"a.jpg","b.jpg"}, (album, trash)
assert trash == {"c.jpg"}, (album, trash)
print("PASS: select, deselect, and restore two items from one date; another date stays in trash.")
