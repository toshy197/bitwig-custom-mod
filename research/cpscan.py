"""Scan class files in a jar for constant-pool strings / class refs matching a regex.
usage: python cpscan.py <jar> <regex> [--refs]   (--refs also matches class/member names)
"""
import re, struct, sys, zipfile

def parse_cp(data):
    if data[:4] != b'\xca\xfe\xba\xbe':
        return [], []
    n = struct.unpack('>H', data[8:10])[0]
    i, idx = 10, 1
    utf8 = {}
    strings, classes = [], []
    tags = {}
    while idx < n:
        t = data[i]
        if t == 1:
            ln = struct.unpack('>H', data[i+1:i+3])[0]
            utf8[idx] = data[i+3:i+3+ln].decode('utf-8', 'replace'); i += 3 + ln
        elif t in (3, 4): i += 5
        elif t in (5, 6): i += 9; tags[idx] = t; idx += 1
        elif t == 7: tags[idx] = (7, struct.unpack('>H', data[i+1:i+3])[0]); i += 3
        elif t == 8: tags[idx] = (8, struct.unpack('>H', data[i+1:i+3])[0]); i += 3
        elif t in (9, 10, 11, 12, 17, 18): i += 5
        elif t == 15: i += 4
        elif t == 16: i += 3
        elif t in (19, 20): i += 3
        else: raise ValueError('bad tag %d' % t)
        idx += 1
    for k, v in tags.items():
        if isinstance(v, tuple):
            if v[0] == 8: strings.append(utf8.get(v[1], ''))
            elif v[0] == 7: classes.append(utf8.get(v[1], ''))
    return strings, list(utf8.values())

def main():
    jar, pat = sys.argv[1], re.compile(sys.argv[2])
    refs = '--refs' in sys.argv
    z = zipfile.ZipFile(jar)
    for name in z.namelist():
        if not name.endswith('.class'): continue
        s, allu = parse_cp(z.read(name))
        pool = allu if refs else s
        hits = sorted({x for x in pool if pat.search(x)})
        if hits:
            print(name[:-6], '|', ' || '.join(h[:120] for h in hits[:8]))

main()
