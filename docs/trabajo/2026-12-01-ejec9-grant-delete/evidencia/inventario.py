"""Inventario B-08: cada DELETE del codigo de produccion contra el privilegio real del svc_* dueño.

    python3 docs/trabajo/2026-12-01-ejec9-grant-delete/evidencia/inventario.py   (base local en PG*)
"""
import glob, os, re, subprocess, sys
sys.path.insert(0, "scripts")
from modelo import APPEND_ONLY  # noqa: E402

PATRONES = [
    (r'deleteFrom\(\s*DSL\.table\(\s*DSL\.name\(\s*"(\w+)"\s*,\s*"(\w+)"\s*\)\s*\)', lambda m, e: f"{m.group(1)}.{m.group(2)}"),
    (r'deleteFrom\(\s*([A-Z_][A-Z0-9_]*)\s*\)', lambda m, e: f"{e}.{m.group(1).lower()}"),
    (r'(?i)\bDELETE\s+FROM\s+([a-z_]+\.[a-z_]+)', lambda m, e: m.group(1).lower()),
    (r'\bDSL\.delete\(|\.delete\(\s*[A-Z_]', lambda m, e: "?"),
]
filas = []
for gradle in sorted(glob.glob("servicios/*/build.gradle.kts")):
    d = os.path.dirname(gradle)
    txt = open(gradle, encoding="utf-8").read()
    esq = re.search(r'esquema\.set\("(\w+)"\)', txt)
    esq = esq.group(1) if esq else None
    for f in sorted(glob.glob(d + "/src/main/**/*.java", recursive=True)) + sorted(glob.glob(d + "/src/main/**/*.kt", recursive=True)):
        src = open(f, encoding="utf-8").read()
        for patron, tabla in PATRONES:
            for m in re.finditer(patron, src):
                filas.append((esq, tabla(m, esq), f, src[:m.start()].count("\n") + 1))
for f in sorted(glob.glob("plataforma/**/src/main/**/*.java", recursive=True)):
    src = open(f, encoding="utf-8").read()
    for patron, tabla in PATRONES:
        for m in re.finditer(patron, src):
            filas.append(("?", tabla(m, "?"), f, src[:m.start()].count("\n") + 1))

consultas = []
for esq, t, f, l in filas:
    rol = f"svc_{esq}"
    consultas.append(
        f"select '{rol}|{t}|{f}:{l}|'||coalesce((select has_table_privilege('{rol}', c.oid, 'DELETE')::text "
        f"from pg_class c join pg_namespace n on n.oid=c.relnamespace where n.nspname||'.'||c.relname='{t}'),'TABLA?')")
out = subprocess.run(["psql", "-At", "-v", "ON_ERROR_STOP=1"], input=";\n".join(consultas) + ";",
                     capture_output=True, text=True)
if out.returncode:
    print(out.stderr); sys.exit(1)
print("rol | tabla | sitio | DELETE hoy | append-only")
for linea in out.stdout.splitlines():
    tabla = linea.split("|")[1].split(".")[-1]
    print(f"{linea} | {'SI' if tabla in APPEND_ONLY else 'no'}")
print(f"\n{len(filas)} sitios de DELETE en codigo de produccion")
