"""Deriva (regla 97.2) modelo (.puml) <-> base: tabla ausente, columna ausente, columna obligatoria no mapeada, nulabilidad divergente."""
import subprocess, sys
sys.path.insert(0, "scripts")
import modelo
db = sys.argv[1]
mods, _, _ = modelo.cargar()
q = ("SELECT table_schema||'.'||table_name||'.'||column_name||'|'||is_nullable FROM information_schema.columns "
     "WHERE table_schema NOT IN ('pg_catalog','information_schema')")
out = subprocess.run(["psql", "-h", "127.0.0.1", "-p", "5433", "-U", "pasanaku", "-d", db, "-tAc", q],
                     capture_output=True, text=True, env={"PGPASSWORD": "pasanaku", "PATH": "/usr/bin:/bin"}).stdout.split("\n")
dbcols = {}
for l in out:
    if not l: continue
    k, n = l.split("|"); s, t, c = k.split(".")
    dbcols[(t, c)] = (s, n == "YES")
tablas_db = {t for (t, c) in dbcols}
falta_tabla = []; falta_col = []; nulabilidad = []; no_mapeada = []
modelcols = {}
for m in mods.values():
    for e in m["entidades"].values():
        t = e["tabla"]
        for c in e["cols"]:
            modelcols[(t, c["nombre"])] = c
        if t not in tablas_db:
            falta_tabla.append(t)
for (t, c), col in modelcols.items():
    if t not in tablas_db: continue
    if (t, c) not in dbcols:
        falta_col.append(f"{t}.{c}")
    elif not col["pk"] and not col["generated"] and col["nulo"] != dbcols[(t, c)][1]:
        nulabilidad.append(f"{t}.{c} modelo_nulo={col['nulo']} base_nulo={dbcols[(t, c)][1]}")
tablas_modelo = {t for (t, c) in modelcols}
for (t, c), (s, nulo) in dbcols.items():
    if t in tablas_modelo and (t, c) not in modelcols and not nulo:
        no_mapeada.append(f"{s}.{t}.{c} (NOT NULL en la base, sin modelo)")
print(f"base {db}: tablas del modelo={len(tablas_modelo)}")
print("tabla ausente:", falta_tabla or "ninguna")
print("columna ausente:", falta_col or "ninguna")
print("columna obligatoria no mapeada:", no_mapeada or "ninguna")
print("nulabilidad divergente:", nulabilidad or "ninguna")
sys.exit(1 if (falta_tabla or falta_col or no_mapeada or nulabilidad) else 0)
