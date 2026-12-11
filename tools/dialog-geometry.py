"""Compare actual UIAutomator hit targets for matching dialog actions."""
import pathlib,sys,re,xml.etree.ElementTree as ET
def targets(path):
    nodes=ET.parse(path).iter('node')
    return {n.get('text'):list(map(int,re.findall(r'-?\d+',n.get('bounds')))) for n in nodes if n.get('class')=='android.widget.Button' and n.get('text') in ('不同意','同意并继续')}
for path in sys.argv[1:]:
    boxes=targets(path)
    if len(boxes)!=2: raise SystemExit(f'missing actions in {path}')
    print(pathlib.Path(path).parent.name,[(name,(box[0],box[1]),box[2]-box[0],box[3]-box[1]) for name,box in boxes.items()])
