"""Generate a page inventory from the original compiled resources without running the APK."""
import hashlib, pathlib, re, subprocess, sys
aapt,apk,out=sys.argv[1:]
def dump(*args):
    return subprocess.check_output([aapt,"dump",*args],text=True)
resources=dump("--values","resources",apk)
ids=dict(re.findall(r"spec resource (0x\w+) [^:]+:(\S+): flags=",resources))
values=dict(re.findall(r'resource (0x\w+) [^:]+:string/\S+: t=0x03[^\n]*\n\s*\(string(?:8|16)\) "(.*?)"',resources))
pages=dict(re.findall(r'layout/(activity_\w+): t=0x03[^\n]*\n\s*\(string8\) "(.*?)"',resources))
lines=["# 原包页面资源索引","","原件 SHA-256 为 `"+hashlib.sha256(pathlib.Path(apk).read_bytes()).hexdigest()+"`。仅列举 activity_ 布局的静态默认资源。文本可能是占位内容，不能证明运行时可达性或功能已实现。",""]
for name,path in sorted(pages.items()):
    xml=dump("xmltree",apk,path)
    controls=[ids.get(x,x) for x in re.findall(r"android:id\([^)]*\)=@(0x\w+)",xml)]
    labels=[]
    for literal,ref in re.findall(r'android:text\([^)]*\)=(?:"([^"]*)"|@(0x\w+))',xml):
        label=literal or values.get(ref,"")
        if label and label not in labels:labels.append(label)
    lines.extend(["## "+name,"","资源路径 `"+path+"`。","","控件 "+", ".join(controls),"","文本 "+" · ".join(labels),""])
pathlib.Path(out).write_text("\n".join(lines))
print(len(pages),"pages")
