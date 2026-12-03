"""Genera el JSON del tablero de avance a partir del PLAN.md del trabajo.

Uso: python3 tablero_avance.py <PLAN.md> <salida.json>
Lee las filas de microtareas (| H<n>.S<n>.M<n> | ... | <estado> |) y les asigna lote y gate.
"""
import json
import re
import sys
from pathlib import Path

LOTES = {
    "O": ("Orquestador", "Sesión local: plan, tablero, lanzamiento e integración"),
    "A": ("A · Capturas fuera del árbol", "Corre ya; mergea después de la tanda 2 del MVP"),
    "B": ("B · Kong + balanceo", "Corre ya; mergea después de #562 y la tanda 2 del MVP"),
    "C": ("C · Inventario de microservicios", "Corre ya; termina en tu aprobación"),
    "D": ("D · Observabilidad + ADRs", "Corre ya"),
    "E": ("E · Orden de carpetas", "Espera el merge de #562 y de los lotes A, B y D"),
    "F": ("F · kyc", "Espera la tanda 2 del MVP, el lote B y el lote I"),
    "I": ("I · Correcciones de frontera", "M1–M3 cuando haya cupo; M4–M5 tras la tanda 2; M6 tras EJEC-7"),
    "G": ("G · Schema Registry", "Espera el merge de EJEC-12 (#565)"),
    "H": ("H · Reescritura del historial", "Al final: 0 PRs vivos + tu OK en el momento"),
}


def lote_de(mid: str) -> str:
    h, s = mid.split(".")[0], ".".join(mid.split(".")[:2])
    if h in ("H0", "H6"):
        return "O"
    return {
        "H1.S1": "A", "H1.S2": "A", "H1.S3": "H",
        "H2.S1": "E", "H2.S2": "E", "H2.S3": "E",
        "H4.S1": "C", "H4.S2": "F", "H4.S3": "F", "H4.S4": "C", "H4.S5": "I",
        "H5.S1": "G", "H5.S2": "D", "H5.S3": "D",
    }.get(s, "B" if h == "H3" else "O")


def main(plan: Path, out: Path) -> None:
    texto = plan.read_text(encoding="utf-8")
    hitos = dict(re.findall(r"^## (H\d+) — (.+)$", texto, re.M))
    fila = re.compile(r"^\| (H\d+\.S\d+\.M\d+) \| (.+?) \|.*\| ([^|]+?) \|\s*$", re.M)
    estados = ("EN CURSO", "A MEDIAS", "HECHO", "BLOQUEADO", "DESCARTADO", "TODO")
    rows = []
    for mid, micro, celda in fila.findall(texto):
        estado = next((e for e in estados if celda.strip().startswith(e)), celda.strip())
        h = mid.split(".")[0]
        lote = lote_de(mid)
        rows.append({
            "id": mid,
            "orden": len(rows),
            "hito": h,
            "hito_nombre": re.sub(r"\s*\(.*\)$", "", hitos.get(h, h)),
            "microtarea": micro.replace("`", ""),
            "estado": estado.strip(),
            "lote": lote,
            "lote_nombre": LOTES[lote][0],
            "lote_gate": LOTES[lote][1],
        })
    meta = [
        {"label": "tablero_avance.py", "value": Path(__file__).read_text(encoding="utf-8"), "type": "code", "lang": "python"},
        {"label": "Input", "value": "docs/trabajo/2026-12-02-kong-capturas-microservicios/PLAN.md"},
    ]
    out.write_text(json.dumps({"rows": rows, "meta": meta}, ensure_ascii=False), encoding="utf-8")
    print(f"{len(rows)} microtareas -> {out}")


if __name__ == "__main__":
    main(Path(sys.argv[1]), Path(sys.argv[2]))
