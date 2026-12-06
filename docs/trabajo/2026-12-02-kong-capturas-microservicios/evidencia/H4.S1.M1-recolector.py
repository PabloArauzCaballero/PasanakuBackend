#!/usr/bin/env python3
"""
H4.S1.M1 — recolector de SOLO LECTURA para la matriz contextos x servicios (lote C).

    cd <raiz del repo> && python3 -I docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H4.S1.M1-recolector.py

No escribe nada: imprime a stdout. Cruza:
  1. el MODELO (docs/entidades/*.puml via scripts/modelo.py, la fuente de verdad del esquema, ADR-017)
  2. el ESQUEMA APLICABLE (sql/**: CREATE TABLE <esquema>.<tabla>)
  3. por servicio: descriptor.yml (nivel ADR-037), build.gradle.kts (esquema jOOQ), openapi/*.yaml
     (operaciones), literales de evento `<esquema>.<hecho>` (productor), @KafkaListener (consumidor),
     clientes `*PorHttp*` (llamadas sincronicas salientes) y casos de uso por modulo (tag del CU).
Sale 1 si el conteo de tablas del modelo (+ infraestructura inyectada por modelo.INFRA_* y por las funciones
escribir_infra_* de scripts/generar_ddl.py) no es igual al del SQL.
"""
import collections
import pathlib
import re
import sys

RAIZ = pathlib.Path.cwd()
sys.path.insert(0, str(RAIZ / "scripts"))
import modelo  # noqa: E402  (scripts/modelo.py: el mismo modelo que usan generar_ddl.py y generar_boveda.py)
import yaml  # noqa: E402

SERV = RAIZ / "servicios"


def rel(p):
    return str(p.relative_to(RAIZ))


def linea_de(path, patron):
    for i, l in enumerate(path.read_text(encoding="utf-8", errors="replace").splitlines(), 1):
        if re.search(patron, l):
            return i
    return 0


# ---------------------------------------------------------------- 1. modelo
mods, registro, _ = modelo.cargar()
modelo_por_esquema = collections.defaultdict(list)
for k, d in mods.items():
    for alias in d["orden"]:
        t = d["entidades"][alias]["tabla"]
        modelo_por_esquema[modelo.esquema_de(t, k)].append((t, k))
infra_por_esquema = {e: sorted(modelo.tablas_infra_de(e)) for e in modelo.esquemas_de_servicio()}
# Infraestructura que emite scripts/generar_ddl.py fuera de modelo.INFRA_* (p. ej. escribir_infra_borradores:
# "Infraestructura del servicio, como la mensajeria: no es una entidad del modelo"). Se lee el texto del generador
# (no se importa: importar generar_ddl no es de solo lectura garantizada) y se toma el nombre calificado de cada
# funcion escribir_infra_*. Se reporta aparte para que no se confunda con deriva.
_gen = (RAIZ / "scripts" / "generar_ddl.py").read_text(encoding="utf-8")
infra_generador = {}
for _m in re.finditer(r"^def (escribir_infra_[a-z_]+)\(\):\n(.*?)(?=^def )", _gen, re.S | re.M):
    for _q in re.findall(r'"([a-z_]+)\.([a-z_0-9]+)"', _m.group(2)):
        if _q[0] in modelo.esquemas_de_servicio():
            _ln = _gen[: _m.start()].count("\n") + 1
            infra_generador.setdefault(_q, f"scripts/generar_ddl.py:{_ln} {_m.group(1)}")
for (_e, _t) in infra_generador:
    infra_por_esquema.setdefault(_e, [])
    if _t not in infra_por_esquema[_e]:
        infra_por_esquema[_e] = sorted(infra_por_esquema[_e] + [_t])

# ---------------------------------------------------------------- 2. sql
sql_por_esquema = collections.defaultdict(dict)
particiones = []
RE_CT = re.compile(r"create\s+table\s+(?:if\s+not\s+exists\s+)?([a-z_]+)\.([a-z_0-9]+)", re.I)
for f in sorted((RAIZ / "sql").rglob("*.sql")):
    lineas = f.read_text(encoding="utf-8", errors="replace").splitlines()
    for i, l in enumerate(lineas, 1):
        for m in RE_CT.finditer(l):
            e, t = m.group(1).lower(), m.group(2).lower()
            # Una particion (PARTITION OF, PARTICIONADAS en scripts/modelo.py) no es una tabla del modelo:
            # es almacenamiento de la tabla padre. Se cuenta aparte.
            if "PARTITION OF" in (l + " " + (lineas[i] if i < len(lineas) else "")).upper():
                particiones.append(f"{e}.{t} ({rel(f)}:{i})")
                continue
            sql_por_esquema[e].setdefault(t, f"{rel(f)}:{i}")

print("== 1. CONTEO DE TABLAS: modelo (+infra inyectada) vs sql/ ==")
tot_mod = tot_inf = tot_sql = 0
difs = []
esquemas = sorted(set(modelo_por_esquema) | set(sql_por_esquema))
print(f"{'esquema':20} {'modelo':>6} {'infra':>5} {'esperado':>8} {'sql':>5}")
for e in esquemas:
    nm = {t for t, _ in modelo_por_esquema.get(e, [])}
    ni = set(infra_por_esquema.get(e, []))
    ns = set(sql_por_esquema.get(e, {}))
    tot_mod += len(nm); tot_inf += len(ni); tot_sql += len(ns)
    print(f"{e:20} {len(nm):>6} {len(ni):>5} {len(nm | ni):>8} {len(ns):>5}")
    for t in sorted((nm | ni) - ns):
        difs.append(f"  FALTA EN SQL   {e}.{t}")
    for t in sorted(ns - (nm | ni)):
        difs.append(f"  SOLO EN SQL    {e}.{t}  ({sql_por_esquema[e][t]})")
print(f"{'TOTAL':20} {tot_mod:>6} {tot_inf:>5} {tot_mod + tot_inf:>8} {tot_sql:>5}")
print("diferencias:" if difs else "diferencias: ninguna")
print("\n".join(difs))
n_modelo = sum(len(d["entidades"]) for d in mods.values())
print(f"tablas de dominio en los .puml: {n_modelo} (15 modulos)")
print(f"particiones excluidas del conteo ({len(particiones)}): " + "; ".join(particiones))
print(f"infra emitida por el generador fuera de modelo.INFRA_* ({len(infra_generador)}): "
      + ("; ".join(f"{e}.{t} ({w})" for (e, t), w in sorted(infra_generador.items())) or "ninguna"))

# ---------------------------------------------------------------- 3. por servicio
print("\n== 2. POR SERVICIO ==")
cu_por_modulo = collections.Counter()
for f in (RAIZ / "docs" / "CasosDeUso").glob("CU-*.md"):
    m = re.search(r"modulo/(\d\d)-", f.read_text(encoding="utf-8", errors="replace"))
    cu_por_modulo[m.group(1) if m else "??"] += 1
mod_de_esquema = {v: k for k, v in modelo.ESQUEMA.items()}
esquemas_srv = modelo.esquemas_de_servicio()
pref = "|".join(re.escape(e) for e in esquemas_srv)
RE_EVT = re.compile(r'"((?:%s)\.[a-z][a-z0-9_]*)"' % pref)

consumos_todos = []
ops_total = 0
duenos_prefijo = collections.defaultdict(set)
producidos_todos = set()
for s in sorted(p for p in SERV.iterdir() if p.is_dir()):
    esq = s.name.replace("-", "_")
    desc = s / "descriptor.yml"
    d = yaml.safe_load(desc.read_text()) if desc.exists() else {}
    bg = s / "build.gradle.kts"
    m = re.search(r'esquema\.set\("([a-z_]+)"\)', bg.read_text()) if bg.exists() else None
    print(f"\n### {s.name}")
    print(f"nivel: {d.get('nivel')} ({rel(desc)}:{linea_de(desc, r'^nivel:')}) — {d.get('nivel_porque')}")
    print(f"replicas: {d.get('replicas')} · esquema jOOQ: {m.group(1) if m else '?'} ({rel(bg)}:{linea_de(bg, 'esquema.set')})")
    k = mod_de_esquema.get(esq)
    print(f"modulo del modelo: {k} · tablas de dominio: {len(modelo_por_esquema.get(esq, []))} · CU con tag del modulo: {cu_por_modulo.get(k, 0)}")
    ajenas = [t for t, mk in modelo_por_esquema.get(esq, []) if mk != k]
    if ajenas:
        print(f"  tablas de otro modulo que viven en este esquema: {ajenas}")
    # openapi
    ops = []
    for y in sorted((s / "src" / "main" / "resources" / "openapi").glob("*.y*ml")):
        doc = yaml.safe_load(y.read_text())
        lines = y.read_text().splitlines()
        info = doc.get("info", {})
        for path, item in (doc.get("paths") or {}).items():
            ln = next((i for i, l in enumerate(lines, 1) if l.rstrip() == f"  {path}:" or l.rstrip() == f"  '{path}':" or l.rstrip() == f'  "{path}":'), 0)
            for verb in ("get", "post", "put", "patch", "delete"):
                if verb in (item or {}):
                    ops.append((verb.upper(), path, item[verb].get("operationId"), f"{rel(y)}:{ln}"))
        print(f"openapi: {rel(y)} version {info.get('version')} · operaciones: {len(ops)}")
    prefijos = sorted({"/" + p.strip('/').split('/')[0] for _, p, _, _ in ops})
    ops_total += len(ops)
    for pf in prefijos:
        duenos_prefijo[pf].add(s.name)
    print(f"  prefijos usados: {prefijos} · reservados (scripts/modelo.py PREFIJOS): {modelo.PREFIJOS.get(esq)}")
    for o in ops:
        print(f"  {o[0]:6} {o[1]}  [{o[2]}]  {o[3]}")
    # eventos producidos / consumidos / http
    main = s / "src" / "main" / "java"
    prod, cons, http = {}, [], []
    for f in sorted(main.rglob("*.java")):
        txt = f.read_text(encoding="utf-8", errors="replace").splitlines()
        for i, l in enumerate(txt, 1):
            for ev in RE_EVT.findall(l):
                if ev.startswith(esq + ".") and "KafkaListener" not in l and "topics" not in l:
                    prod.setdefault(ev, f"{rel(f)}:{i}")
            if "@KafkaListener" in l:
                blk = " ".join(txt[i - 1:i + 12])
                tops = re.findall(r'"aportaya\.([a-z_.]+)"', blk) or re.findall(r'topicPattern\s*=\s*"([^"]+)"', blk)
                if not tops and "PATRON" in blk:
                    tops = ["(patron) " + next((re.search(r'"(.+)"', x).group(1) for x in txt if "PATRON =" in x), "?")]
                cons.append((tops, f"{rel(f)}:{i}"))
        if "PorHttp" in f.name:
            j = "\n".join(txt)
            dest = re.findall(r"\$\{aportaya\.servicios\.([a-z\-_]+)", j)
            rutas = sorted(set(re.findall(r'"(/[a-z][^"]*)"', j)))
            http.append((f.name, dest, rutas, f"{rel(f)}:{linea_de(f, 'aportaya.servicios')}"))
    # el relevo publica indicador_calculado en todo servicio con calculador (scripts/listar_topicos.py)
    for f in main.rglob("*.java"):
        if "implements CalculadorDeIndicadores" in f.read_text(encoding="utf-8", errors="replace"):
            prod.setdefault(esq + ".indicador_calculado", f"{rel(f)}:{linea_de(f, 'implements CalculadorDeIndicadores')}")
    producidos_todos.update(prod)
    print(f"eventos producidos ({len(prod)}):")
    for ev, w in sorted(prod.items()):
        print(f"  aportaya.{ev}  {w}")
    print(f"consumidores ({len(cons)}):")
    for tops, w in cons:
        print(f"  {tops}  {w}")
        consumos_todos.append((s.name, tops, w))
    print(f"clientes http salientes ({len(http)}):")
    for h in http:
        print(f"  {h[0]} -> {h[1]} rutas {h[2]}  {h[3]}")

print("\n== 2a. RESUMEN ==")
print(f"operaciones OpenAPI en total: {ops_total}")
compartidos = {k: sorted(v) for k, v in duenos_prefijo.items() if len(v) > 1}
print(f"prefijos de ruta con mas de un servicio dueño: {compartidos or 'ninguno'}")
consumidos = set()
for _, tops, _ in consumos_todos:
    for t in tops:
        if t.startswith("(patron)") or "\\" in t:
            pat = re.compile(t.replace("(patron) ", "").replace("\\\\", "\\"))
            consumidos.update(e for e in producidos_todos if pat.fullmatch("aportaya." + e))
        else:
            consumidos.add(t)
print(f"tipos de evento producidos: {len(producidos_todos)} · con al menos un consumidor en servicios/: {len(producidos_todos & consumidos)}")
print(f"consumidos sin productor encontrado: {sorted(consumidos - producidos_todos) or 'ninguno'}")

print("\n== 2b. USO DE TABLAS EN CODIGO main (name(\"esquema\", \"tabla\") de jOOQ y SQL literal) ==")
RE_NAME = re.compile(r'name\(\s*"([a-z_]+)"\s*,\s*"([a-z_0-9]+)"\s*\)')
RE_SQL = re.compile(r'\b(?:from|join|into|update)\s+([a-z_]+)\.([a-z_0-9]+)', re.I)
for s in sorted(p for p in SERV.iterdir() if p.is_dir()):
    esq = s.name.replace("-", "_")
    usadas, ajenas = set(), collections.defaultdict(set)
    for f in (s / "src" / "main" / "java").rglob("*.java"):
        for i, l in enumerate(f.read_text(encoding="utf-8", errors="replace").splitlines(), 1):
            for e, t in RE_NAME.findall(l) + RE_SQL.findall(l):
                e = e.lower(); t = t.lower()
                if e not in sql_por_esquema:
                    continue
                if e == esq:
                    usadas.add(t)
                else:
                    ajenas[f"{e}.{t}"].add(f"{rel(f)}:{i}")
    propias = {t for t, _ in modelo_por_esquema.get(esq, [])}
    sin_uso = sorted(propias - usadas)
    print(f"{s.name}: tablas de dominio {len(propias)} · usadas en main {len(propias & usadas)} · sin uso {len(sin_uso)}")
    print(f"  sin uso: {sin_uso}")
    for k, v in sorted(ajenas.items()):
        print(f"  [{s.name}] REFERENCIA A OTRO ESQUEMA {k}: {sorted(v)[:3]}{' ...' if len(v) > 3 else ''}")

print("\n== 3. TABLAS DE CATALOGO / COMUN (sin servicio dueño de dominio) ==")
for e in ("catalogo", "comun"):
    print(e, sorted(sql_por_esquema.get(e, {})))
print("escritor de catalogo (scripts/modelo.py CATALOGO_ESCRITOR):", modelo.CATALOGO_ESCRITOR)
sys.exit(0 if tot_mod + tot_inf == tot_sql and not difs else 1)
