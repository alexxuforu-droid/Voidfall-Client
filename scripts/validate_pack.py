import json, os, sys, zipfile
root = 'voidfall-theme-pack'
errs = 0; checked = 0
for dp, _, fns in os.walk(root):
    for fn in fns:
        p = os.path.join(dp, fn)
        if fn.endswith('.json') or fn.endswith('.mcmeta'):
            checked += 1
            try:
                json.load(open(p, encoding='utf-8'))
            except Exception as e:
                errs += 1; print('FAIL invalid json:', os.path.relpath(p, root), e)
        if fn.endswith('.png.mcmeta'):
            checked += 1
            if not os.path.exists(p[:-7]):
                errs += 1; print('FAIL orphan mcmeta:', os.path.relpath(p, root))
d = json.load(open(os.path.join(root, 'pack.mcmeta'), encoding='utf-8'))
pf = d.get('pack', {}).get('pack_format')
print('json/mcmeta checked:', checked, '| errors:', errs)
print('pack_format:', pf, '->', 'OK for 1.21/1.21.1' if pf == 34 else 'WRONG (need 34)')
zp = os.path.join('build', 'libs', 'voidfall-theme-pack.zip')
z = zipfile.ZipFile(zp)
bs = [n for n in z.namelist() if chr(92) in n]
print('zip entries:', len(z.namelist()), '| backslash entries:', len(bs), '(must be 0)')
# version consistency: marker in folder + zip, stamped in pack.mcmeta
try:
    ver = open(os.path.join(root, 'voidfall.version'), encoding='utf-8').read().strip()
    zver = z.read('voidfall.version').decode('utf-8').strip()
    mc = open(os.path.join(root, 'pack.mcmeta'), encoding='utf-8').read()
    zmc = z.read('pack.mcmeta').decode('utf-8')
except KeyError as e:
    ver = zver = ''; mc = zmc = ''
    errs += 1; print('FAIL missing version artifact:', e)
vmatch = bool(ver) and ver == zver
mcmatch = bool(mc) and mc == zmc.replace('\r\n', '\n')
stamped = bool(ver) and ('v' + ver) in mc
print('version:', ver or 'MISSING',
      '| zip match:', vmatch, '| mcmeta match:', mcmatch, '| stamped:', stamped)
if not vmatch: errs += 1; print('FAIL version mismatch folder vs zip')
if not mcmatch: errs += 1; print('FAIL pack.mcmeta differs folder vs zip')
if not stamped: errs += 1; print('FAIL version not stamped in pack.mcmeta description')
ok = errs == 0 and len(bs) == 0 and pf == 34
print('VALIDATION-PASS' if ok else 'VALIDATION-FAIL')
sys.exit(0 if ok else 1)
