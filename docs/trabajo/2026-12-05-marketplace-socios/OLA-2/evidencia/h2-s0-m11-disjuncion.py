"""Disjuncion de los lotes de la Ola 2 entre si y contra los de la Ola 1 (una ruta con / final es la carpeta entera)."""
import re, pathlib, itertools, sys
B = pathlib.Path("docs/trabajo/2026-12-05-marketplace-socios")
def lotes(f, pre):
    t = (B / f).read_text(encoding="utf-8")
    return {pre + n: [l.strip() for l in c.splitlines() if l.strip()] for n, c in re.findall(r"```archivos (L\d)\n(.*?)```", t, re.S)}
o2 = lotes("OLA-2/LOTES-OLA-2.md", "O2-"); o1 = lotes("LOTES-OLA-1.md", "O1-")
def choca(a, b):
    return a == b or (a.endswith("/") and b.startswith(a)) or (b.endswith("/") and a.startswith(b))
fallas = []
for (x, ax), (y, by) in itertools.combinations(o2.items(), 2):
    fallas += [f"{x}~{y}: {a} | {b}" for a in ax for b in by if choca(a, b)]
for (x, ax), (y, by) in itertools.product(o2.items(), o1.items()):
    fallas += [f"{x}~{y}: {a} | {b}" for a in ax for b in by if choca(a, b)]
for n, ax in o2.items():
    dup = [a for a in set(ax) if ax.count(a) > 1]
    fallas += [f"{n} repetido: {d}" for d in dup]
print(" · ".join(f"{n} {len(a)} entradas" for n, a in o2.items()), "| contra Ola 1:", " · ".join(f"{n} {len(a)}" for n, a in o1.items()))
print(f"choques: {len(fallas)}"); [print("  ", f) for f in fallas]
sys.exit(1 if fallas else 0)
