"""Classify observed UI by package and distinctive controls; never assume launch reached home."""
import argparse, collections, json, pathlib, xml.etree.ElementTree as ET
def classify(root, target):
    nodes = [x.attrib for x in root.iter('node')]
    packages = collections.Counter(n.get('package') for n in nodes if n.get('package'))
    labels = {n.get('text','') for n in nodes if n.get('package') == target}
    ids = {n.get('resource-id','').split('/')[-1] for n in nodes if n.get('package') == target}
    if any('permissioncontroller' in package for package in packages):
        kind = 'system_permission_prompt'
    elif target not in packages:
        kind = 'other_surface'
    elif {'ll_FunctionCapture','ll_FunctionRecVideo','ll_FunctionRecAudio'} <= ids or (
        target == 'local.cameradiary' and all(any(v in s for s in labels) for v in ('PHOTOGRAPH','VIDEOTAPE','SOUND RECORD'))):
        kind = 'home'
    elif 'vp_guide_layout' in ids:
        kind = 'guide'
    elif any('隐私' in s for s in labels) and any('同意' in s for s in labels):
        kind = 'consent_prompt'
    else:
        kind = 'app_surface_unclassified'
    return dict(target=target,surface=kind,packages=dict(packages),node_count=len(nodes))
if __name__ == '__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('xml',type=pathlib.Path);parser.add_argument('package')
    args=parser.parse_args()
    print(json.dumps(classify(ET.parse(args.xml).getroot(),args.package),indent=2))
