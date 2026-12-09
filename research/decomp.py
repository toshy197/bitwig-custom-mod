"""Extract specific classes (plus inner classes) from bitwig.jar and decompile them with vineflower.
usage: python decomp.py <class1> [class2 ...]
  e.g. python decomp.py com/bitwig/flt/widget/core/timeline/vpK aFe bua
"""
import os, subprocess, sys, zipfile

JAR = r"F:\DAW2\bin\bitwig.jar"
LIBS = r"F:\DAW2\bin\libs.jar"
VF = r"f:\AI STUFF\Cue\tools\vineflower.jar"
OUT_CLS = r"f:\AI STUFF\Cue\research\cls"
OUT_SRC = r"f:\AI STUFF\Cue\research\decomp"

os.makedirs(OUT_CLS, exist_ok=True)
os.makedirs(OUT_SRC, exist_ok=True)

targets = [t.replace('.', '/').removesuffix('.class') for t in sys.argv[1:]]
extracted = []
with zipfile.ZipFile(JAR) as z:
    names = z.namelist()
    for t in targets:
        prefix = t + '$'
        for n in names:
            if n == t + '.class' or (n.startswith(prefix) and n.endswith('.class')):
                dest = os.path.join(OUT_CLS, n)
                os.makedirs(os.path.dirname(dest), exist_ok=True)
                with open(dest, 'wb') as f:
                    f.write(z.read(n))
                extracted.append(dest)

if not extracted:
    print("No matching classes found.")
    sys.exit(1)

print(f"Decompiling {len(extracted)} class file(s)...")
cmd = ["java", "-Xmx2g", "-jar", VF, "-log=ERROR", f"-e={JAR}", f"-e={LIBS}", *extracted, OUT_SRC]
subprocess.run(cmd, check=True)
for t in targets:
    p = os.path.join(OUT_SRC, os.path.basename(t) + ".java")
    print("->", p)
