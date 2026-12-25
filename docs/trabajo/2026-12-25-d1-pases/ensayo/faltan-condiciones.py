"""Compara la matriz con la lista de la orquestadora: que condiciones faltan y cuales cambiaron de destino. Falla si hay alguna.
  git show origin/claude/happy-hopper-tvzma3:<ruta>/REGLAS-SESIONES.md | python faltan-condiciones.py [--filas]   (--filas: las escribe listas para sumar)"""
import re, sys, pathlib
m = (pathlib.Path(__file__).resolve().parent.parent / 'MATRIZ-CONDICIONES.md').read_text(); mal = 0; vistas = 0
mia = {k: l for l, k in re.findall(r'^(\| (\d+(?:-[AB])?) \|.*)$', m, re.M)}
for l in sys.stdin:
    x = re.match(r'\| (\d+(?:-[AB])?) \| ([^|]*(?:test|producci)[^|]*) \| ([^|]+) \| ([^|]+) \|', l, re.I)
    if not x: continue
    k, d, t, o = (y.strip() for y in x.groups()); vistas += 1; test = 'test' in d.lower().split('(')[0]
    if k not in mia and not any(j.startswith(k + '-') for j in mia):
        mal += 1; print(f"| {k} | {t} | Abierta | No lo reproduje | {o} | {'TEST y producción' if test and 'produc' in d.lower() else 'TEST' if test else 'Producción'} |" if '--filas' in sys.argv else f'FALTA {k} ({d}): {t[:110]}')
    elif k in mia and '--filas' not in sys.argv:
        dm = mia[k].rstrip('| ').split('|')[-1].strip().lower()
        if test != dm.startswith('test'): mal += 1; print(f'DESTINO {k}: la lista dice {d}; la matriz, {dm}')
if vistas < 100: sys.exit(f'PARAR: solo lei {vistas} condiciones de la lista')
if '--filas' not in sys.argv: print(f'{vistas} leidas, {mal} con diferencia'); sys.exit(mal > 0)
