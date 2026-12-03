"""Deriva modelo (sql/10_tablas generado desde el .puml) <-> base viva, para un esquema: tabla ausente,
columna ausente/sobrante y nulabilidad divergente (regla 97.2). Solo lectura."""
import re, subprocess, sys, pathlib
esquema, base = sys.argv[1], sys.argv[2]
modelo = {}
for f in pathlib.Path("sql/10_tablas").rglob("*.sql"):
    for m in re.finditer(r"CREATE TABLE IF NOT EXISTS (\w+)\.(\w+) \((.*?)\n\);", f.read_text(), re.S):
        if m.group(1) != esquema: continue
        cols = {}
        for l in m.group(3).splitlines():
            l = l.strip()
            if not l or l.startswith("CONSTRAINT"): continue
            n = l.split()[0]; cols[n] = "NO" if "NOT NULL" in l or "PRIMARY KEY" in l else "YES"
        modelo[m.group(2)] = cols
q = f"select table_name, column_name, is_nullable from information_schema.columns where table_schema='{esquema}'"
out = subprocess.run(["su","postgres","-c",f'psql -d {base} -tA -F"|" -c "{q}"'],capture_output=True,text=True).stdout
viva = {}
for l in out.splitlines():
    t,c,n = l.split("|"); viva.setdefault(t,{})[c]=n
fallas=[]
for t,cols in modelo.items():
    if t not in viva: fallas.append(f"tabla ausente {t}"); continue
    for c,n in cols.items():
        if c not in viva[t]: fallas.append(f"columna ausente {t}.{c}")
        elif viva[t][c]!=n: fallas.append(f"nulabilidad {t}.{c}: modelo {n} base {viva[t][c]}")
print(f"esquema {esquema}: {len(modelo)} tablas del modelo, {sum(map(len,modelo.values()))} columnas comparadas")
print("\n".join(fallas) if fallas else "DERIVA: ninguna")
sys.exit(1 if fallas else 0)
