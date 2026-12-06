#!/usr/bin/env python3
"""
H4.S1.M2 — DoD estructural de inventario/propuesta.md (lote C). SOLO LECTURA.

    cd <raiz del repo> && python3 -I docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H4.S1.M2-chequeo.py

1. Cada candidato (secciones "## C<n> —" y "## F —") tiene veredicto en negrita y evaluación 98.7.
2. El servicio propuesto (C1) tiene framework, nivel, contrato, eventos, dependencias, expand→contract, Kong y saga.
3. La lista corta final existe.
4. Guardas de la ronda 2: las afirmaciones refutadas por el revisor (F1–F4) no vuelven a aparecer como hecho
   (se ignoran cuando están citadas entre comillas dobles, que es como se documenta la corrección).
Sale 1 si algo falta.
"""
import pathlib
import re
import sys

P = pathlib.Path("docs/trabajo/2026-12-02-kong-capturas-microservicios/inventario/propuesta.md")
M = pathlib.Path("docs/trabajo/2026-12-02-kong-capturas-microservicios/inventario/matriz.md")
txt = P.read_text(encoding="utf-8")
mat = M.read_text(encoding="utf-8")
secs = re.split(r"^## ", txt, flags=re.M)
cands = [s for s in secs if re.match(r"(C\d|F) — ", s)]
falta = 0
for s in cands:
    titulo = s.splitlines()[0]
    tiene_987 = "98.7" in s
    tiene_ver = "**" in titulo
    ok = tiene_987 and tiene_ver
    falta += not ok
    print(f"{'OK   ' if ok else 'FALTA'} {titulo}  (98.7={tiene_987}, veredicto={tiene_ver})")
c1 = next(s for s in cands if s.startswith("C1"))
for k in ("Framework", "Nivel ADR-037", "Contrato OpenAPI", "Eventos", "Dependencias sincrónicas", "expand", "Kong", "saga"):
    ok = k in c1
    falta += not ok
    print(f"  C1 contiene {k!r}: {ok}")
lista = "Lista corta" in txt
falta += not lista
print(f"lista corta final presente: {lista}")

print("guardas ronda 2 (deben ser False):")
GUARDAS = [
    ("F1 webhook 'ya aislado en comun-web' como hecho", r"(?<!\")ya est[áa] aislado en `comun-web`|(?<!\")ya es común, en biblioteca|RM-04 pone el ingreso común", txt + mat),
    ("F2 nivel 'ya replicado'", r"nivel ya replicado|leen el nivel replicado", txt + mat),
    ("F3 disputa_pago 'sin uso'", r"disputa_pago`[^|\n]{0,40}sin uso", txt + mat),
    ("C3/C5 tablas en uso dadas 'sin uso' (cesion_derecho, descargo_participante, sancion_organizador)", r"`(?:cesion_derecho|descargo_participante|apelacion_sancion_org)`, [^\n]{0,60}\*\*sin uso", txt + mat),
    ("F4 borrador_onboarding como 'Deriva modelo'", r"\*\*Deriva modelo", mat),
    ("número de usos sin respaldo ('9 usos' / '6 usos')", r"(?<!\")\b[96] usos\b", txt + mat),
]
for nombre, patron, donde in GUARDAS:
    hay = re.search(patron, donde) is not None
    falta += hay
    print(f"  {nombre}: {hay}")
print(f"candidatos: {len(cands)}")
sys.exit(1 if falta else 0)
