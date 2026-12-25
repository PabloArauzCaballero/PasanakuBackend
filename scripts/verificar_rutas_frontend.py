#!/usr/bin/env python3
"""Regresión contractual del frontend (H14.S1.M4): cada ruta de red que usan `apps/web`, `apps/backoffice` y `apps/portal-socios` contra los OpenAPI.

Qué hace: lee las fuentes (no las pruebas), extrae las plantillas `${gateway}/...` (y `${this.gateway}`, `${base}`), las normaliza
(`${x}` -> `{x}`) y busca cada una —con su método— entre las rutas de `servicios/*/src/main/resources/openapi/*.yaml`.

Qué prueba: que el cliente no llama a una ruta que ningún contrato declara. Hoy hay huecos CONOCIDOS (pedidos de contrato al backend,
declarados abajo con su motivo). El gate falla si:
  · aparece una ruta SIN contrato que no está en `CONOCIDAS_SIN_CONTRATO` (un cliente nuevo llamando a algo que nadie publicó), o
  · una de las conocidas ya tiene contrato (la lista no se pudre: hay que sacarla de acá).

Uso:  python scripts/verificar_rutas_frontend.py [--tabla] [--app portal-socios]     (sin Docker, sin red; lee archivos)

`--app` acota el barrido a una sola app (el job del portal lo corre así): las rutas sin contrato de las otras apps no
son de ese job, y la lista de conocidas solo se controla por podrida en el barrido completo.
"""
from __future__ import annotations

import pathlib
import re
from pathlib import Path
import sys

R = pathlib.Path(__file__).resolve().parent.parent
METODOS = ("get", "post", "put", "patch", "delete")

# ruta usada -> por qué no tiene contrato todavía (a quién se le pide). Clave: "MÉTODO /ruta/{x}".
CONOCIDAS_SIN_CONTRATO: dict[str, str] = {
    # Tienen contrato, pero la pantalla arma la ruta con una variable y este control no la puede leer. Cada una dice cual es.
    "GET /erp/${tipo()": "/erp/facturas-de-proveedor/{facturaId}/pagos y /erp/cuentas-por-cobrar/{cuentaId}/cobros",
    "POST /erp/{x}": "/erp/terceros, /erp/ordenes-de-compra y /erp/facturas-de-proveedor",
    "POST /erp/{x}/{x}/anulacion": "/erp/<documento>/{id}/anulacion, los cuatro documentos",
    "POST /erp/{x}/{x}/anulacion/resolucion": "/erp/<documento>/{id}/anulacion/resolucion, los cuatro documentos",
    "POST /{x}/resoluciones": "pagos sin aplicar (aportes) y recargas sin acreditar (nucleo-financiero)",
    "POST /resoluciones/{x}/aprobacion": "la misma bandeja, en los dos servicios",
    "POST /resoluciones/{x}/rechazo": "la misma bandeja, en los dos servicios",
    "POST /{x}/copias": "tableros propios (auditoria, CU-240)",
    "PUT /{x}/areas": "tableros propios (auditoria, CU-241)",
    "PUT /{x}/dueno": "tableros propios (auditoria, CU-240)",
}

BASE_LOCAL = re.compile(r"const base = `\$\{[^}]+\}(/[^`]*)`")
PLANTILLA = re.compile(r"`\$\{(?:this\.)?(gateway|base|GW|api)\}(/[^`?\s]*)")
LLAMADA = re.compile(r"\.(get|post|put|patch|delete)\b(?:<[^>]*>)?\(")


def rutas_del_contrato() -> list[tuple[str, str, re.Pattern[str]]]:
    """(método, ruta, regex) de cada operación de cada OpenAPI. Lee el YAML a mano: sin dependencias."""
    salida = []
    for y in sorted((R / "servicios").glob("*/src/main/resources/openapi/*.yaml")):
        en_paths = False
        ruta = None
        for linea in y.read_text(encoding="utf8").splitlines():
            if re.match(r"^paths:\s*$", linea):
                en_paths = True
                continue
            if en_paths and re.match(r"^\S", linea):
                en_paths = False
            if not en_paths:
                continue
            m = re.match(r"^  (/\S*):\s*$", linea)
            if m:
                ruta = m.group(1)
                continue
            m = re.match(r"^    (get|post|put|patch|delete):\s*$", linea)
            if m and ruta:
                rx = "^" + re.sub(r"\\\{[^}]+\\\}", "[^/]+", re.escape(ruta)) + "$"
                salida.append((m.group(1).upper(), ruta, re.compile(rx)))
    return salida


APPS = ("backoffice", "web", "portal-socios")


def apps_pedidas() -> tuple[str, ...]:
    if "--app" in sys.argv:
        i = sys.argv.index("--app")
        if i + 1 < len(sys.argv) and sys.argv[i + 1] in APPS:
            return (sys.argv[i + 1],)
        raise SystemExit(f"--app espera una de {', '.join(APPS)}")
    return APPS


LECTURA_DEL_PORTAL = re.compile(r"this\.url\('([^']*)'")
ESCRITURA_DEL_PORTAL = re.compile(r"\b([sb])\((['`])(.*?)\2\)")
METODO_DEL_PORTAL = re.compile(r"\bhttp\.(get|post|put|patch|delete)\b")
GW_DEL_PORTAL = re.compile(r"`\$\{gw\}(/[^`?\s]*)`")


def usos_del_portal(p: Path, lineas: list[str], usos: dict[tuple[str, str], list[str]]) -> None:
    """El portal arma sus URL con dos constructores (`crearUrlDelSocio` para leer y `s`/`b` en `api-del-socio.ts` para
    escribir): el barrido genérico vería solo la plantilla del constructor. Acá cada uso se resuelve a su ruta real."""
    texto = "\n".join(lineas)
    base = "billeteras-de-socio" if "crearUrlDelSocio('billeteras-de-socio')" in texto else "socios"
    donde = lambda n: f"{p.relative_to(R).as_posix()}:{n}"
    for n, linea in enumerate(lineas, 1):
        if "crearUrlDelSocio(" in texto:
            for m in LECTURA_DEL_PORTAL.finditer(linea):
                usos.setdefault(("GET", f"/{base}/{{x}}" + re.sub(r"\$\{[^}]+\}", "{x}", m.group(1))), []).append(donde(n))
        if p.name != "api-del-socio.ts" or re.search(r"const [sb] =", linea):
            continue
        metodo = METODO_DEL_PORTAL.search(linea)
        for m in ESCRITURA_DEL_PORTAL.finditer(linea):
            raiz = "socios" if m.group(1) == "s" else "billeteras-de-socio"
            usos.setdefault(((metodo.group(1).upper() if metodo else "GET"), f"/{raiz}/{{x}}" + re.sub(r"\$\{[^}]+\}", "{x}", m.group(3))), []).append(donde(n))
        for m in GW_DEL_PORTAL.finditer(linea):
            usos.setdefault(((metodo.group(1).upper() if metodo else "GET"), re.sub(r"\$\{[^}]+\}", "{x}", m.group(1))), []).append(donde(n))


def usos_del_frontend() -> dict[tuple[str, str], list[str]]:
    usos: dict[tuple[str, str], list[str]] = {}
    for app in apps_pedidas():
        for p in (R / "apps" / app / "src").rglob("*.ts"):
            if p.name.endswith((".spec.ts", ".pruebas.ts", ".apoyo.ts")) or "node_modules" in p.parts:
                continue
            lineas = p.read_text(encoding="utf8").splitlines()
            # `const base = `${gateway}/socios`` y despues `${base}/${id}/cribado`: la ruta real lleva la base local.
            base_local = next((m.group(1) for m in map(BASE_LOCAL.search, lineas) if m), "")
            if app == "portal-socios":
                usos_del_portal(p, lineas, usos)
            for n, linea in enumerate(lineas, 1):
                if app == "portal-socios" and p.name == "url-del-socio.ts":
                    continue  # el constructor genérico: sus rutas reales las resuelve `usos_del_portal`
                for m in PLANTILLA.finditer(linea):
                    ruta = re.sub(r"\$\{[^}]+\}", "{x}", (base_local if m.group(1) == "base" else "") + m.group(2))
                    antes = " ".join(lineas[max(0, n - 4) : n])
                    despues = " ".join(lineas[n - 1 : min(len(lineas), n + 4)])
                    metodo = "GET"
                    explicito = re.search(r"method:\s*'(GET|POST|PUT|PATCH|DELETE)'", despues)
                    llamadas = list(LLAMADA.finditer(antes))
                    if explicito:
                        metodo = explicito.group(1)
                    elif llamadas:
                        metodo = llamadas[-1].group(1).upper()
                    usos.setdefault((metodo, ruta), []).append(f"{p.relative_to(R).as_posix()}:{n}")
    return usos


def principal() -> int:
    contrato = rutas_del_contrato()
    usos = usos_del_frontend()
    # Una plantilla de tutoriales usa `${this.base}/${id}`: se resuelve a mano a su ruta real.
    reescritas: dict[tuple[str, str], list[str]] = {}
    for (metodo, ruta), donde in usos.items():
        if ruta == "/{x}" and any("almacen-remoto" in d for d in donde):
            ruta = "/identidad/tutoriales/progreso/{x}"
        if ruta == "/cuenta/recuperaciones/{x}/{x}":
            # `crearDecidirRecuperacion`: el ultimo segmento es la variable `decision` ('aprobacion' | 'rechazo').
            for decision in ("aprobacion", "rechazo"):
                reescritas.setdefault((metodo, f"/cuenta/recuperaciones/{{x}}/{decision}"), []).extend(donde)
            continue
        reescritas.setdefault((metodo, ruta), []).extend(donde)
    sin = {}
    for (metodo, ruta), donde in sorted(reescritas.items(), key=lambda kv: kv[0][1]):
        ejemplo = re.sub(r"\{x\}", "x", ruta)
        if not any(m == metodo and rx.match(ejemplo) for m, _, rx in contrato):
            sin[f"{metodo} {ruta}"] = donde

    if "--tabla" in sys.argv:
        print("| método | ruta | contrato | dónde |")
        print("|---|---|---|---|")
        for (metodo, ruta), donde in sorted(reescritas.items(), key=lambda kv: kv[0][1]):
            ok = f"{metodo} {ruta}" not in sin
            print(f"| {metodo} | `{ruta}` | {'sí' if ok else '**NO**'} | {', '.join(sorted(set(donde)))[:150]} |")
        print()

    nuevas = sorted(k for k in sin if k not in CONOCIDAS_SIN_CONTRATO)
    podridas = sorted(k for k in CONOCIDAS_SIN_CONTRATO if k not in sin) if apps_pedidas() == APPS else []
    print(f"rutas distintas que usa el frontend: {len(reescritas)} · con contrato: {len(reescritas) - len(sin)} · sin contrato: {len(sin)}")
    for k in sorted(sin):
        etiqueta = "conocida" if k in CONOCIDAS_SIN_CONTRATO else "NUEVA"
        print(f"  [{etiqueta}] {k}  ({CONOCIDAS_SIN_CONTRATO.get(k, ', '.join(sorted(set(sin[k])))[:100])})")
    fallo = False
    if not reescritas or not contrato:
        fallo = True
        print(f"FALLA · {len(reescritas)} rutas del frontend y {len(contrato)} del contrato: este control no miró nada")
    if nuevas:
        fallo = True
        print("FALLA · rutas que el frontend llama y ningún contrato declara (y no están en CONOCIDAS_SIN_CONTRATO):")
        for k in nuevas:
            print(f"   - {k}   {', '.join(sorted(set(sin[k])))[:120]}")
    if podridas:
        fallo = True
        print("FALLA · la lista de conocidas se pudrió: estas rutas YA tienen contrato (sacalas de CONOCIDAS_SIN_CONTRATO):")
        for k in podridas:
            print(f"   - {k}")
    print("TODO OK" if not fallo else "FALLAS")
    return 1 if fallo else 0


if __name__ == "__main__":
    sys.exit(principal())
