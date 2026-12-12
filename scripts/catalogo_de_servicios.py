#!/usr/bin/env python3
"""
Catálogo de servicios: la ficha de cada servicio de `servicios/*` que sirve `auditoria` en
GET /indicadores/operacion/servicios/{id} (Sistemas › Servicios y SLO, carril L7 del 2026-12-12).

    python3 -I scripts/catalogo_de_servicios.py --escribir     (regenera el JSON)
    python3 -I scripts/catalogo_de_servicios.py --verificar    (falla si el JSON no está al día)
    python3 -I scripts/catalogo_de_servicios.py --servicio kyc (una ficha, para leerla)

No hay una fuente nueva: cada dato se lee de donde ya está escrito, y cada ficha dice de dónde salió
cada campo (`fuentes`, regla 97.4.2). Un dato que ninguna fuente trae queda ausente, no se inventa.

- `servicios/<id>/README.md`: título, para qué sirve (primer párrafo), esquema, rol de base y prefijos.
- `servicios/<id>/src/main/resources/openapi/<id>.yaml`: el `info` (título, versión, descripción) y las rutas.
- `docs/Arquitectura/ADR-014 Arquitectura de servicios.md`: el módulo de la bóveda y los prefijos (el README los
  completa para los servicios posteriores a la ADR).
- El stack se deriva del build y de la configuración del servicio: Java de la toolchain de `buildSrc`,
  Spring Boot y jOOQ de `gradle/libs.versions.toml`, Outbox→Kafka si su `application.yml` declara
  `aportaya.outbox` y `spring.kafka`. El esquema y el rol caen a `application.yml` si el README no los trae.
"""

import argparse
import json
import pathlib
import re
import sys

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8")

RAIZ = pathlib.Path(__file__).resolve().parent.parent
SERVICIOS = RAIZ / "servicios"
ADR_014 = RAIZ / "docs" / "Arquitectura" / "ADR-014 Arquitectura de servicios.md"
VERSIONES = RAIZ / "gradle" / "libs.versions.toml"
BASE_GRADLE = RAIZ / "buildSrc" / "src" / "main" / "kotlin" / "aportaya.base.gradle.kts"
SALIDA = SERVICIOS / "auditoria" / "src" / "main" / "resources" / "catalogo" / "catalogo-servicios.json"

CODIGO = re.compile(r"`([^`]+)`")
# Los servicios que ADR-014 no lista (posteriores a ella) dicen su módulo en el README: «Modulo 15 de la boveda — X.»
MODULO_README = re.compile(r"^Modulo (\d+) de la boveda — (.+?)\.?$", re.M)
FILA_ADR = re.compile(r"^\| *\d+ *\| *\*{0,2}`([\w-]+)`\*{0,2} *\| *(.+?) *\| *(.+?) *\|$", re.M)


def _limpiar(texto):
    """Markdown en línea a texto: sin negritas, sin enlaces, sin comillas de código, espacios simples."""
    texto = re.sub(r"\[([^\]]+)\]\([^)]*\)", r"\1", texto)
    texto = texto.replace("**", "").replace("`", "")
    return re.sub(r"\s+", " ", texto).strip()


def _fila_del_readme(readme, rotulo):
    """El valor de una fila `| **Rótulo** | valor |` (o sin negrita) de la tabla de datos del README."""
    m = re.search(rf"^\| *\*{{0,2}}{rotulo}\*{{0,2}} *\| *(.+?) *\|$", readme, re.M | re.I)
    return m.group(1) if m else None


def _proposito(readme):
    """El primer párrafo de prosa después del título: ni cita, ni tabla, ni encabezado."""
    for bloque in re.split(r"\n\s*\n", readme.split("\n", 1)[1] if "\n" in readme else ""):
        b = bloque.strip()
        if b and not b.startswith((">", "|", "#", "```", "-")):
            return _limpiar(b)
    return None


def _titulo(readme):
    m = re.match(r"#\s+(.+)", readme)
    return _limpiar(m.group(1)) if m else None


def _info_openapi(yaml):
    """`info.title`, `info.version` y `info.description` sin parser de YAML (el script corre con `-I`, sin pip)."""
    m = re.search(r"^info:\n((?:[ \t]+.*\n|\n)+)", yaml, re.M)
    if not m:
        return {}
    bloque = m.group(1)
    info = {}
    for clave in ("title", "version"):
        c = re.search(rf"^  {clave}: *([^#\n]+)", bloque, re.M)
        if c:
            info[clave] = c.group(1).strip().strip("'\"")
    d = re.search(r"^  description: *(>-|>|\|-|\|)?[ \t]*\n?((?:    .*\n?)*)", bloque, re.M)
    if d:
        info["description"] = re.sub(r"\s+", " ", d.group(2)).strip() or None
    info["rutas"] = len(re.findall(r"^  /\S*:\s*$", yaml, re.M))
    return info


def _adr014():
    """id → (módulo de la bóveda, prefijos) de la tabla de decisión de ADR-014."""
    filas = {}
    for servicio, modulo, prefijos in FILA_ADR.findall(ADR_014.read_text(encoding="utf-8")):
        filas[servicio] = (_limpiar(modulo), CODIGO.findall(prefijos))
    return filas


def _stack(config):
    toml = VERSIONES.read_text(encoding="utf-8")
    version = lambda nombre: re.search(rf'^{nombre}\s*=\s*"([^"]+)"', toml, re.M).group(1)  # noqa: E731
    java = re.search(r"JavaLanguageVersion\.of\((\d+)\)", BASE_GRADLE.read_text(encoding="utf-8")).group(1)
    stack = [f"Java {java}", f"Spring Boot {version('spring-boot')}", f"jOOQ {version('jooq')}"]
    if re.search(r"^  outbox:", config, re.M) and re.search(r"^  kafka:", config, re.M):
        stack.append("Outbox → Kafka")
    return f"Java {java}", stack


def ficha(servicio, adr):
    base = SERVICIOS / servicio
    readme = (base / "README.md").read_text(encoding="utf-8")
    config = (base / "src" / "main" / "resources" / "application.yml").read_text(encoding="utf-8")
    contrato = base / "src" / "main" / "resources" / "openapi" / f"{servicio}.yaml"
    info = _info_openapi(contrato.read_text(encoding="utf-8")) if contrato.exists() else {}
    fuentes = {}

    def tomar(campo, *candidatos):
        for origen, valor in candidatos:
            if valor:
                fuentes[campo] = origen
                return valor
        return None

    leido = lambda rotulo: _fila_del_readme(readme, rotulo)  # noqa: E731
    esquema_rol = leido("Esquema") or ""
    lenguaje, stack = _stack(config)
    salida = {
        "id": servicio,
        "nombre": tomar("nombre", ("README.md", _titulo(readme))),
        "proposito": tomar("proposito", ("README.md", _proposito(readme))),
        "modulo": tomar(
            "modulo",
            ("ADR-014", adr.get(servicio, (None,))[0]),
            ("README.md", next((f"{m[0]} {m[1]}" for m in MODULO_README.findall(readme)), None)),
        ),
        "lenguaje": lenguaje,
        "stack": stack,
        "esquema": tomar(
            "esquema",
            ("README.md", (CODIGO.findall(esquema_rol) or [None])[0]),
            ("application.yml", (re.findall(r"^  esquema: *(\w+)", config, re.M) or [None])[0]),
        ),
        "rolDeBase": tomar(
            "rolDeBase",
            ("README.md", (CODIGO.findall(leido("Rol de base") or "") or [None])[0]),
            ("README.md", next((c for c in CODIGO.findall(esquema_rol) if c.startswith("svc_")), None)),
            ("application.yml", (re.findall(r"^    username: *(\w+)", config, re.M) or [None])[0]),
        ),
        "prefijos": tomar(
            "prefijos",
            ("README.md", [p for p in CODIGO.findall(leido("Prefijos de ruta") or leido("Prefijos") or "") if p.startswith("/")]),
            ("ADR-014", adr.get(servicio, (None, []))[1]),
        )
        or [],
        "contrato": None,
    }
    if info:
        salida["contrato"] = {
            "ruta": contrato.relative_to(RAIZ).as_posix(),
            "titulo": info.get("title"),
            "version": info.get("version"),
            "descripcion": info.get("description"),
            "rutas": info["rutas"],
        }
        fuentes["contrato"] = "openapi info"
    fuentes["lenguaje"] = fuentes["stack"] = "buildSrc + libs.versions.toml + application.yml"
    salida["fuentes"] = dict(sorted(fuentes.items()))
    return {k: v for k, v in salida.items() if v is not None}


def construir():
    adr = _adr014()
    ids = sorted(p.name for p in SERVICIOS.iterdir() if (p / "README.md").exists() and (p / "build.gradle.kts").exists())
    return {"version": 1, "generadoPor": "scripts/catalogo_de_servicios.py", "servicios": [ficha(s, adr) for s in ids]}


def serializar(catalogo):
    return json.dumps(catalogo, ensure_ascii=False, indent=2) + "\n"


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    g = p.add_mutually_exclusive_group(required=True)
    g.add_argument("--escribir", action="store_true")
    g.add_argument("--verificar", action="store_true")
    g.add_argument("--servicio")
    a = p.parse_args()
    catalogo = construir()
    texto = serializar(catalogo)
    if a.servicio:
        f = next((s for s in catalogo["servicios"] if s["id"] == a.servicio), None)
        print(json.dumps(f, ensure_ascii=False, indent=2) if f else f"No hay servicio {a.servicio}")
        return 0 if f else 1
    if a.verificar:
        if not SALIDA.exists() or SALIDA.read_text(encoding="utf-8") != texto:
            print(f"{SALIDA.relative_to(RAIZ)} no está al día: correr --escribir", file=sys.stderr)
            return 1
        print(f"{SALIDA.relative_to(RAIZ)} al día ({len(catalogo['servicios'])} servicios)")
        return 0
    SALIDA.parent.mkdir(parents=True, exist_ok=True)
    cambio = not SALIDA.exists() or SALIDA.read_text(encoding="utf-8") != texto
    SALIDA.write_text(texto, encoding="utf-8")
    print(f"{SALIDA.relative_to(RAIZ)}: {len(catalogo['servicios'])} servicios ({'cambió' if cambio else 'sin cambios'})")
    return 0


if __name__ == "__main__":
    sys.exit(main())
