"""Suma filas a la matriz y recalcula el resumen y el reporte.  python sumar-condicion.py '| 90 | ... |' ['| 91 | ... |']"""
import re, sys, pathlib
D = pathlib.Path(__file__).resolve().parent.parent
p = D / 'MATRIZ-CONDICIONES.md'; m = p.read_text()
for fila in sys.argv[1:]:
    assert fila.count('|') == 7, fila
    ult = [l for l in m.split('\n') if re.match(r'^\| \d+(-[AB])? \|', l)][-1]
    m = m.replace(ult, ult + '\n' + fila, 1)
todas = [l for l in m.split('\n') if re.match(r'^\| \d+(-[AB])? \|', l)]
e = [l.split('|')[3].strip(' *') for l in todas]
n, c, q, a = len(e), sum(x.startswith('Cerrada') for x in e), e.count('Preparada'), e.count('Abierta'); assert n == c + q + a
m = re.sub(r'Resumen de \d+: \d+ cerradas?, \d+ preparadas, \d+ abiertas', f'Resumen de {n}: {c} cerrada, {q} preparadas, {a} abiertas', m)
m = re.sub(r'Las 22 a \d+ se', f"Las 22 a {todas[-1].split('|')[1].strip()} se", m); p.write_text(m)
r = D / 'REPORTE.md'; t, k = re.subn(r'\d+ de las \d+ condiciones', f'{a} de las {n} condiciones', r.read_text()); assert k == 1; r.write_text(t)
print(n, c, q, a)
