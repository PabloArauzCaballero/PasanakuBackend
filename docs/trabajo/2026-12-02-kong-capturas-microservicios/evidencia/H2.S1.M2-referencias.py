#!/usr/bin/env python3
"""H2.S1.M2 — referencias por ruta a las entradas de la raíz que el mapa mueve.

Uso (desde la raíz del repo, sobre el árbol de origin/dev):
    python3 docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H2.S1.M2-referencias.py [--lista]

Cada patrón se busca con `git grep -n -I -E` (texto, sin binarios). El prefijo
`(^|[^/[:alnum:]_.-])` exige que la ruta empiece en la raíz: `servicios/x/sql/` o
`docs/trabajo/y/evidencia/` no cuentan, igual que el kill-test de H2.S2.M4.
Solo lectura: no modifica nada.
"""
import collections
import subprocess
import sys

TRABAJO_ACTIVO = "docs/trabajo/2026-12-02-kong-capturas-microservicios/"
P = r"(^|[^/[:alnum:]_.-])"

# Entradas de primer nivel de evidencia/ (raíz): el patrón genérico `evidencia/`
# también nombra la carpeta de evidencia de cada trabajo, y esto la separa.
EVID_RAIZ = subprocess.run(
    ["git", "ls-tree", "--name-only", "HEAD", "evidencia/"],
    capture_output=True, text=True, check=True).stdout.split()
EVID_NOMBRES = "|".join(n.split("/", 1)[1].replace(".", r"\.") for n in EVID_RAIZ)

PATRONES = [
    ("planes/", P + r"planes/"),
    ("entregables/", P + r"entregables/"),
    ("evidencia/ (amplio)", P + r"evidencia/"),
    ("evidencia/ (raíz, por nombre)", P + r"evidencia/(" + EVID_NOMBRES + r")"),
    ("PROGRESO.md", r"PROGRESO\.md"),
    ("PENDIENTES.md", r"PENDIENTES\.md"),
    ("despliegue/", P + r"despliegue/"),
    ("bd/", P + r"bd/"),
    ("bd (proyecto Gradle :bd / bd:tarea)", r"(:bd([^[:alnum:]_-]|$)|(^|[^[:alnum:]_/.:-])bd:[[:alpha:]])"),
    ("sql/", P + r"sql/"),
    ("seeders/", P + r"seeders/"),
    ("carga/", P + r"carga/"),
    ("tools/", P + r"tools/"),
    # Rutas armadas sin barra: RAIZ / "sql", resolve("sql"), Path("seeders").
    ("nombre suelto en construccion de ruta", r"""(resolve\(|Path\(|Path\.of\(|Paths\.get\(|/ *)["'](planes|entregables|evidencia|despliegue|bd|sql|seeders|carga|tools)["']"""),
    # Ruta armada desde una variable de raiz: "$RAIZ/sql", "${REPO}/despliegue", "$(pwd)/carga".
    ("ruta desde variable de raiz", r"(\$[{]?[[:alnum:]_]+[}]?|[{][[:alnum:]_]+[}]|\))/(planes|entregables|evidencia|despliegue|bd|sql|seeders|carga|tools)([^[:alnum:]_-]|$)"),
    # Ruta relativa que sube niveles: '../../sql/...'. Incluye falsos positivos
    # relativos a otra carpeta (p. ej. ../evidencia/ desde docs/auditoria-produccion).
    ("ruta relativa ../", r"\.\./(planes|entregables|evidencia|despliegue|bd|sql|seeders|carga|tools)([^[:alnum:]_-]|$)"),
    # Ruta anclada con barra inicial: CODEOWNERS (/sql/). Tambien trae rutas DENTRO
    # de un contenedor (/sql/aplicar.sql, -v ...:/sql), que no se reescriben.
    ("ruta anclada /x/", r"(^|[[:space:]\"'`(])/(planes|entregables|evidencia|despliegue|bd|sql|seeders|carga|tools)(/|[[:space:]]|$)"),
    # COPY/ADD de Dockerfile con el nombre suelto: `COPY bd bd`, `COPY sql /sql`.
    ("COPY/ADD de Dockerfile con nombre suelto", r"(COPY|ADD)[[:space:]](.*[[:space:]])?(planes|entregables|evidencia|despliegue|bd|sql|seeders|carga|tools)([[:space:]]|$)"),
    # Ronda 2 (F1 de REV-E1): el comando entra a la carpeta sin barra: `cd sql && psql -f aplicar.sql`.
    ("cd/working-directory/-f con nombre suelto", r"""(cd|pushd|working-directory:|-f|--file|-C)[[:space:]]+["']?(\./)?(planes|entregables|evidencia|despliegue|bd|sql|seeders|carga|tools)([[:space:]"'&;)]|$)"""),
    # Ronda 2 (F2 de REV-E1): DENTRO de una carpeta que se mueve, la raiz se calcula subiendo
    # niveles. No nombra la carpeta: se rompe al cambiar la profundidad (infra/despliegue/...).
    ("raiz por profundidad dentro de carpeta que se mueve", r"(\.\./\.\.|parent\.parent|parents\[[0-9]\])",
     ["despliegue", "bd", "sql", "seeders", "carga", "tools", ":!*.md"]),
    # Lineas que son solo el nombre (.dockerignore, .gitignore, listas).
    ("nombre suelto en linea propia", r"^!?/?(planes|entregables|evidencia|despliegue|bd|sql|seeders|carga|tools)/?$"),
]

# Orden de precedencia: lo primero que matchea gana.
def tipo(ruta: str) -> str:
    if ruta.startswith(TRABAJO_ACTIVO):
        return "trabajo-activo"
    # evidencia/ de la raiz es evidencia de trabajos cerrados (carriles D3, K, R):
    # se cuenta como historica igual que docs/trabajo/*.
    if ruta.startswith(("docs/trabajo/", "evidencia/")):
        return "doc-historico"
    if ruta.startswith(".github/"):
        return "CI"
    nombre = ruta.rsplit("/", 1)[-1]
    if ruta in ("settings.gradle.kts", "gradle.properties", "settings-gradle.lockfile") \
            or nombre.startswith("build.gradle") or ruta.startswith(("buildSrc/", "gradle/")):
        return "Gradle"
    if nombre.startswith("docker-compose") or nombre.startswith("Dockerfile") \
            or ruta == ".dockerignore" or (ruta.startswith("despliegue/") and not ruta.endswith(".md")):
        return "compose-coolify-docker"
    if ruta.startswith(".claude/") or ruta.startswith(".agents/") or ruta in ("AGENTS.md", "CLAUDE.md"):
        return "config-agentes"
    if ruta.startswith("scripts/") or nombre.endswith((".sh", ".py", ".mjs")) \
            or ruta in ("package.json", "turbo.json"):
        return "script"
    if ruta.startswith(".") and "/" not in ruta:
        return "config-repo"
    if ruta.startswith(("servicios/", "plataforma/", "apps/", "packages/", "clientes/",
                        "contratos/", "landing/", "herramientas/", "postman/", "bd/")) \
            and not nombre.endswith(".md"):
        return "codigo"
    return "doc-vivo"

# Los archivos del propio lote E no se cuentan: citan las rutas que miden.
_T = "docs/trabajo/2026-12-02-kong-capturas-microservicios/"
PROPIOS = [f":!{_T}inventario/mapa-carpetas.md", f":!{_T}evidencia/H2.S1.M*", f":!{_T}evidencia/H2.S2.M4*",
           f":!{_T}sesiones/entregas/E.md", f":!{_T}sesiones/veredictos/E.md"]

DOCS = {"doc-historico", "doc-vivo", "trabajo-activo"}
# Heurística: una línea que empieza con marca de comentario cita la ruta en prosa.
COMENTARIO = ("//", "#", "*", "/*", "<!--", "--", "rem ", ";")

def main() -> None:
    lista = "--lista" in sys.argv
    total_global = 0
    for etiqueta, regex, *alcance in PATRONES:
        pathspec = ["--", *(alcance[0] if alcance else ["."]), *PROPIOS]
        out = subprocess.run(["git", "grep", "-n", "-I", "-E", regex, *pathspec],
                             capture_output=True, text=True).stdout.splitlines()
        por_tipo = collections.Counter()
        archivos = collections.defaultdict(collections.Counter)
        no_comentario = collections.Counter()
        for linea in out:
            ruta, _, resto = linea.split(":", 2)
            t = tipo(ruta)
            por_tipo[t] += 1
            archivos[t][ruta] += 1
            if t not in DOCS and not ruta.endswith(".md") \
                    and not resto.lstrip().startswith(COMENTARIO):
                no_comentario[t] += 1
        nfiles = sum(len(v) for v in archivos.values())
        print(f"## {etiqueta}  regex={regex if len(regex) < 90 else regex[:87] + '...'}")
        print(f"   lineas={len(out)} archivos={nfiles} | " +
              " ".join(f"{k}={v}" for k, v in sorted(por_tipo.items())))
        print("   fuera de comentario (no .md, no docs): " +
              (" ".join(f"{k}={v}" for k, v in sorted(no_comentario.items())) or "0"))
        if etiqueta != "evidencia/ (amplio)":
            total_global += len(out)
        if lista:
            for t in sorted(archivos):
                if t == "doc-historico":
                    print(f"   [{t}] {len(archivos[t])} archivos (no se listan)")
                    continue
                for ruta, n in sorted(archivos[t].items()):
                    print(f"   [{t}] {n:4d} {ruta}")
    print(f"TOTAL lineas (sin 'evidencia/ amplio'): {total_global}")

if __name__ == "__main__":
    main()
