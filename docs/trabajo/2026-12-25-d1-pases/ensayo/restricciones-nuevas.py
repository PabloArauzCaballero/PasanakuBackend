"""Restricciones e indices unicos que <despues> suma o cambia sobre tablas que YA existian en <antes>.
    python restricciones-nuevas.py <commit-antes> <commit-despues>
"""
import re, subprocess, sys
def git(*a): return subprocess.run(['git', *a], capture_output=True, text=True, check=True).stdout
def leer(c):
    r, tablas = {}, set()
    for f in git('ls-tree', '-r', '--name-only', c, 'sql').split():
        if not f.endswith('.sql') or re.search(r'/(5|6)\d_', f): continue
        s = re.sub(r'--.*', '', git('show', f'{c}:{f}'))
        for m in re.finditer(r'CREATE TABLE IF NOT EXISTS (\S+) \((.*?)\n\)', s, re.S):
            tablas.add(m[1])
            for k in re.finditer(r'CONSTRAINT (\w+) (CHECK|UNIQUE|FOREIGN KEY)(.*?)(?=,\n|$)', m[2], re.S): r[k[1]] = (m[1], k[2], ' '.join(k[3].split()), 'en la tabla')
        for m in re.finditer(r'ALTER TABLE (?:ONLY |IF EXISTS )*(\S+)\s+ADD CONSTRAINT (\w+)\s+(CHECK|UNIQUE|FOREIGN KEY)(.*?);', s, re.S): r[m[2]] = (m[1], m[3], ' '.join(m[4].split()), f.split('/')[1])
        for m in re.finditer(r'CREATE UNIQUE INDEX (?:IF NOT EXISTS )?(\w+)\s+ON (\S+)\s*(.*?);', s, re.S): r[m[1]] = (m[2], 'INDICE UNICO', ' '.join(m[3].split()), f.split('/')[1])
        for m in re.finditer(r'ALTER TABLE (\S+) ALTER COLUMN (\w+) SET NOT NULL', s): r[f'{m[1]}.{m[2]}'] = (m[1], 'NOT NULL', '', f.split('/')[1])
    return r, {t.split('.')[-1] for t in tablas}
(a, ta), (b, _) = leer(sys.argv[1]), leer(sys.argv[2])
filas = [('NUEVA' if k not in a else 'CAMBIA', *b[k][:2], k, b[k][3], b[k][2][:230]) for k in b if b[k][0].split('.')[-1] in ta and (k not in a or a[k][2] != b[k][2])]
for f in sorted(filas): print(' | '.join(f))
print(len(filas), 'en total')
