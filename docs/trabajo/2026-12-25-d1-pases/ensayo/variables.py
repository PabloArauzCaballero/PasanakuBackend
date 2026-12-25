"""Diferencia de variables ${VAR} de docker-compose.coolify.yml entre dos commits, con el servicio que las lee.
    python variables.py <commit-antes> <commit-despues>
"""
import re, subprocess, sys
def leer(c):
    t = subprocess.run(["git", "show", f"{c}:docker-compose.coolify.yml"], capture_output=True, text=True, check=True).stdout
    d, svc = {}, "?"
    for l in t.split("\nservices:\n", 1)[1].splitlines():
        if m := re.match(r"  ([a-z][a-z0-9-]*):$", l): svc = m[1]
        if l.lstrip().startswith("#"): continue
        for n, o in re.findall(r"\$\{([A-Z_0-9]+)((?::?[-?][^}]*)?)\}", l): d.setdefault(n, (set(), set())); d[n][0].add(o); d[n][1].add(svc)
    return d
a, b = leer(sys.argv[1]), leer(sys.argv[2])
f = lambda o: " | ".join(sorted("OBLIGATORIA" if not x else ("omision vacia" if x == ":-" else "omision " + x[2:]) for x in o))
print(f"{len(a)} variables antes, {len(b)} despues")
for t, k in (("NUEVAS", sorted(b.keys() - a.keys())), ("RETIRADAS", sorted(a.keys() - b.keys())), ("CAMBIA LA OMISION", sorted(x for x in a.keys() & b.keys() if a[x][0] != b[x][0]))):
    print(f"\n{t} ({len(k)})")
    for x in k:
        s = sorted((b.get(x) or a[x])[1]); s = f"{len(s)} servicios" if len(s) > 4 else ",".join(s)
        print(f"  {x}  [{s}]  " + (f(b[x][0]) if x not in a else f(a[x][0]) if x not in b else f"{f(a[x][0])} -> {f(b[x][0])}"))
