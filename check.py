"""Runs a finished installer against a made-up Minecraft folder and checks what it did. Usage: check.py <program>"""
import json, os, pathlib, shutil, subprocess, sys, zipfile
exe = pathlib.Path(sys.argv[1]).resolve(); root = pathlib.Path('check'); shutil.rmtree(root, ignore_errors=True)
mod = lambda v: json.dumps({'schemaVersion': 1, 'id': 'brokken-utility', 'version': v})
root.mkdir()
with zipfile.ZipFile(root / 'new.jar', 'w') as z: z.writestr('fabric.mod.json', mod('9.9.9'))
data = (root / 'new.jar').read_bytes()
if exe.parent.name == 'MacOS':
    (exe.parent.parent / 'Resources' / 'brokken.dat').write_bytes(data); test = exe
else:
    test = root / ('test.exe' if os.name == 'nt' else 'test')
    test.write_bytes(exe.read_bytes() + data + len(data).to_bytes(8, 'little') + b'BROKKEN-PAYLOAD1'); test.chmod(0o755)
def run(*a, ok=True):
    r = subprocess.run([str(test.resolve()), *map(str, a)], capture_output=True, text=True, timeout=300)
    print(a, r.returncode, r.stdout.split('\n'), r.stderr.strip()); assert (r.returncode == 0) == ok
mc = root / 'minecraft'; (mc / 'mods').mkdir(parents=True)
before = {'profiles': {'abc': {'name': 'Mine', 'javaArgs': '-Xmx4G'}}, 'settings': {'x': 1}, 'version': 3}
(mc / 'launcher_profiles.json').write_text(json.dumps(before))
with zipfile.ZipFile(mc / 'mods' / 'brokken-client-utility-1.2.1.jar', 'w') as z: z.writestr('fabric.mod.json', mod('1.2.1'))
with zipfile.ZipFile(mc / 'mods' / 'other.jar', 'w') as z: z.writestr('fabric.mod.json', '{"id":"other","version":"1"}')
run('--install', mc); run('--install', mc)
mods = sorted(p.name for p in (mc / 'mods').iterdir()); print(mods)
assert 'Brokken Client.jar' in mods and 'other.jar' in mods and 'brokken-client-utility-1.2.1.jar' not in mods and len([m for m in mods if m.startswith('fabric-api')]) == 1 and len(mods) == 3
assert (mc / 'mods' / 'Brokken Client.jar').read_bytes() == data
now = json.loads((mc / 'launcher_profiles.json').read_text()); mine = now['profiles']['brokken-client']
assert now['profiles']['abc'] == before['profiles']['abc'] and now['settings'] == before['settings']
version = json.loads((mc / 'versions' / mine['lastVersionId'] / (mine['lastVersionId'] + '.json')).read_text())
print(mine['name'], mine['lastVersionId'], version['id'], version['inheritsFrom'], version['mainClass'], mine['lastUsed'])
assert version['id'] == mine['lastVersionId'] and version['inheritsFrom'] == '26.4.1'
run('--remove', mc)
assert not (mc / 'mods' / 'Brokken Client.jar').exists() and (mc / 'mods' / 'other.jar').exists() and 'brokken-client' not in json.loads((mc / 'launcher_profiles.json').read_text())['profiles']
other = root / 'instance'; other.mkdir(); run('--install', other); assert (other / 'mods' / 'Brokken Client.jar').exists() and not (other / 'versions').exists()
run('--install', root / 'missing', ok=False)
print('ALL PASS')
