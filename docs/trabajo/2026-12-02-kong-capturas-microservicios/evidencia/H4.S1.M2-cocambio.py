#!/usr/bin/env python3
"""
H4.S1.M2 — co-cambio entre servicios (criterio 98.7 "siempre cambian juntos"). SOLO LECTURA.

    cd <raiz del repo> && python3 -I docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H4.S1.M2-cocambio.py [REF]

Cuenta, por commit sin merges que toca archivos de servicios/<s>/src/main/, qué servicios toca. Jaccard de un par =
commits que tocan los dos / commits que tocan alguno. Se corre dos veces: sin excluir nada y excluyendo los commits que
tocan >= 4 servicios (barridos transversales). Si el clon es superficial lo dice: la historia está truncada.
"""
import collections
import itertools
import subprocess
import sys

ref = sys.argv[1] if len(sys.argv) > 1 else "HEAD"


def git(*a):
    return subprocess.run(["git", *a], capture_output=True, text=True, check=True).stdout


log = git("log", ref, "--no-merges", "--name-only", "--format=@@%h %cs", "--", "servicios")
commits, actual = [], None
for l in log.splitlines():
    if l.startswith("@@"):
        actual = [l[2:].split()[1], set()]
        commits.append(actual)
    elif l.startswith("servicios/") and "/src/main/" in l:
        actual[1].add(l.split("/")[1])
commits = [c for c in commits if c[1]]
print(f"ref: {ref} ({git('rev-parse', '--short=9', ref).strip()}) · clon superficial: {git('rev-parse', '--is-shallow-repository').strip()}")
print(f"commits con código main de servicios: {len(commits)} · más viejo contado: {min(c[0] for c in commits)} · más nuevo: {max(c[0] for c in commits)}")
print("(si el clon es superficial, 'más viejo contado' es el corte del clon, no el primer commit del repo)")

for tope in (None, 4):
    sel = [s for _, s in commits if tope is None or len(s) < tope]
    por = collections.Counter(x for s in sel for x in s)
    juntos = collections.Counter(p for s in sel for p in itertools.combinations(sorted(s), 2))
    filas = []
    for (a, b), n in juntos.items():
        union = sum(1 for s in sel if a in s or b in s)
        filas.append((round(n / union, 2), (a, b), n, por[a], por[b]))
    filas.sort(key=lambda f: (-f[0], f[1]))
    etiqueta = "sin excluir barridos" if tope is None else f"excluyendo commits que tocan >= {tope} servicios"
    print(f"\n== {etiqueta} ==")
    print(f"commits contados: {len(sel)} · excluidos: {len(commits) - len(sel)}")
    print(f"commits por servicio: {dict(por.most_common())}")
    for j, (a, b), n, na, nb in filas[:12]:
        print(f"  {a}+{b}: juntos={n} jaccard={j:.2f} (a={na} b={nb})")
