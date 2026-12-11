"""Verify CameraDiary's own first-run flow on the dedicated disposable test AVD."""
import os, subprocess, sys, pathlib, re, json, xml.etree.ElementTree as ET
adb=os.path.join(os.environ["ANDROID_HOME"],"platform-tools","adb")
def d(*args):
    return subprocess.check_output([adb,"-s","emulator-5584",*args],text=True).strip()
assert d("emu","avd","name").splitlines()[0]=="CameraDiaryQA"
pkg="local.cameradiary"
out=pathlib.Path(sys.argv[2]);out.mkdir(parents=True,exist_ok=True)
d("install","-r",sys.argv[1]);assert d("shell","pm","clear",pkg)=="Success"
def launch(): d("shell","am","start","-W","-n",pkg+"/.Home")
def surface(name):
    d("shell","uiautomator","dump","/sdcard/intro-test.xml")
    data=d("shell","cat","/sdcard/intro-test.xml")
    (out/(name+".xml")).write_text(data)
    return [n.attrib for n in ET.fromstring(data).iter("node")]
def click(nodes,label):
    n=next(n for n in nodes if n["package"]==pkg and n["text"]==label)
    x,y,X,Y=map(int,re.findall(r"\d+",n["bounds"]))
    d("shell","input","tap",str((x+X)//2),str((y+Y)//2))
def home(nodes):
    return any("PHOTOGRAPH" in n["text"] and n["package"]==pkg for n in nodes)
launch();click(surface("01-new"),"不同意")
assert not any(n["package"]==pkg for n in surface("02-exit"))
launch();click(surface("03-prompt-again"),"同意并继续")
assert home(surface("04-home"))
d("shell","am","force-stop",pkg);launch();assert home(surface("05-restart"))
print("PASS: decline exits, decline does not persist acceptance, continue enters home, cold restart remembers.")
