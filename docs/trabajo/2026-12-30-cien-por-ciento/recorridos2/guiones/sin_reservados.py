#!/usr/bin/env python3
"""Cumplimiento y Soporte en los tableros: ningun dato de reportes reservados. Servicios reales, pila desechable.
Decision del dueno (2026-12-30): de los pedidos de autoridades vencidos, solo la cantidad y solo Cumplimiento."""
import json
from comun import c, cierto, fin, preparar, ingresar

prep = preparar({"cum": ("OPRESCUM01", "+59100009301", "OFICIAL_CUMPLIMIENTO"),
                 "sop": ("OPRESSOP01", "+59100009302", "SOPORTE"),
                 "jefe": ("OPRESADM01", "+59100009303", "ADMIN_PLATAFORMA")})
TOK = {a: ingresar(prep, a) for a in prep["ops"]}
RESERVADOS = ("REQUERIMIENTO", "SOSPECH")
ACLARACION = "SIN LOS DE OPERACIÓN SOSPECHOSA"  # la formula dice que los excluye

for alias in ("cum", "sop", "jefe"):
    r = c.http("GET", "/indicadores/disponibles", TOK[alias])
    texto = json.dumps(r.cuerpo, ensure_ascii=False).upper().replace(ACLARACION, "")
    codigos = sorted({x.get("codigo") for x in (r.cuerpo if isinstance(r.cuerpo, list) else r.cuerpo.get("indicadores", r.cuerpo.get("elementos", r.cuerpo.get("items", []))))})
    cierto(f"{alias}: indicadores disponibles", r.estado == 200 and bool(codigos), f"-> {r.estado}, {len(codigos)}: {codigos}")
    cierto(f"{alias}: ninguno de reportes reservados", not any(k in texto for k in RESERVADOS))
    t = c.http("GET", "/indicadores?periodo=2026-12&dimension=GLOBAL", TOK[alias])
    texto = json.dumps(t.cuerpo, ensure_ascii=False).upper().replace(ACLARACION, "")
    cierto(f"{alias}: el tablero publicado no los trae", t.estado == 200 and not any(k in texto for k in RESERVADOS), f"-> {t.estado}")

v = c.http("GET", "/uif/requerimientos/vencidos", TOK["cum"])
cierto("Cumplimiento ve solo la cantidad", v.estado == 200 and set(v.cuerpo) <= {"cantidad", "vencidos", "total", "calculadoEn", "al"}, f"-> {v.estado} campos={sorted(v.cuerpo or {})}")
for alias in ("sop", "jefe"):
    v = c.http("GET", "/uif/requerimientos/vencidos", TOK[alias])
    cierto(f"{alias} no ve la cantidad de pedidos vencidos", v.estado == 403, f"-> {v.estado} {v.get('codigo')}")
r = c.http("GET", "/uif/reportes", TOK["sop"])
cierto("sop no lista reportes regulatorios", r.estado == 403, f"-> {r.estado} {r.get('codigo')}")
fin()
