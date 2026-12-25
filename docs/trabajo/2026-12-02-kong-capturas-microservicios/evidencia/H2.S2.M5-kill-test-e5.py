#!/usr/bin/env python3
"""Kill-test ampliado de H2.S2.M4: ninguna referencia viva a una ruta vieja de la raíz.

VARIANTE EJEC-E5 (rama claude/kong-e-seeders, H2.S2.M5). Copia de H2.S2.M4-kill-test-e4.py con un solo cambio:
  E5-1. N vuelve a incluir `seeders` (ya movido a infra/seeders/). Solo quedan excluidos `sql` y `despliegue`
        (AMB-E3, AMB-E6), y `seeders` cuenta tambien en las relativas `../seeders` de falsos().

VARIANTE EJEC-E4 (rama claude/kong-e-movimientos). Copia de H2.S2.M4-kill-test.py con estos ajustes, y solo estos:
  1. N sin `sql`, `despliegue` ni `seeders`: no se mueven en este PR (AMB-E3, AMB-E6, #588).
  2. Sin el patron «Gradle :bd»: por AMB-E2 el proyecto conserva el nombre `:bd` y `bd:<tarea>` sigue valido.
  3. Falsos positivos (falsos()): `docs\\X` de Windows se lee como `docs/X`; `carga` que no es `carga/k6` («carga/vacio/error»), `tools` que no es
     `tools/extraer_anexos` (skills de terceros), y `evidencia/` anclado que no nombra una entrada de la vieja
     `evidencia/` de la raiz (es la de un trabajo). `$RAIZ/evidencia` y `../evidencia` siguen contando.
  4. Un `../X` que, resuelto desde la carpeta del archivo, EXISTE en el arbol es un enlace valido y no cuenta.
  5. Historicos: ademas de los de la original, toda `*/evidencia/*` (salidas literales) y la foto con SHA-256
     `docs/auditoria-recursos/01-comparacion-archivos.md`.
  6. `--raiz DIR`: corre contra otro arbol git (p. ej. un export de origin/dev) para probar que no esta ciego.

Uso (desde la raíz del repo):
    python3 docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H2.S2.M4-kill-test.py
    python3 .../H2.S2.M4-kill-test.py --simular-infra   # parte B como si despliegue/ etc. ya estuvieran en infra/
    python3 .../H2.S2.M4-kill-test.py --autotest        # testigos sinteticos en un repo temporal (no toca este repo)

Hoy (antes de H2.S2) TIENE que fallar (exit 1) y nombrar cada caso testigo. Despues de H2.S2 tiene que
dar exit 0: cero lineas en la parte A fuera de docs historicos y de rutas de contenedor, y ninguna
linea `MAL` en la parte B.

Parte A: rutas que NOMBRAN una carpeta que se mueve (con barra, sin barra, desde variable, relativas,
         ancladas, origenes de COPY/ADD, `cd`/`working-directory`/`context:`/`cwd:`/`--project-dir`/`-f`
         y lineas propias).
Parte B: lineas DENTRO de una carpeta que se mueve (o de su destino) que suben niveles (`..`,
         `.parent` con `__file__`). Cada ascenso se clasifica por DONDE aterriza, desde el directorio del
         archivo: dentro de su carpeta tope (interno, se mueve con ella), en la raiz (OK) o en otro
         lado (MAL: tipicamente `infra/` despues de mover sin reescribir).
Solo lectura.
"""
import os
import re
import subprocess
import sys
import tempfile

# EJEC-E4 (1): sin sql, despliegue ni seeders, que no se mueven en este PR.
# EJEC-E5 (E5-1): seeders vuelve a contar.
N = "(planes|entregables|evidencia|bd|carga|tools|seeders)"
P = r"(^|[^/[:alnum:]_.-])"
PATRONES_A = {
    "con barra": P + N + "/",
    "PROGRESO/PENDIENTES": r"(^|[^/[:alnum:]_.-])(PROGRESO|PENDIENTES)\.md",
    "nombre suelto": r"""(resolve\(|Path\(|Path\.of\(|Paths\.get\(|/ *)["']""" + N + r"""["']""",
    "desde variable": r"(\$[{]?[[:alnum:]_]+[}]?|[{][[:alnum:]_]+[}]|\))/" + N + r"([^[:alnum:]_-]|$)",
    "relativa ../": r"\.\./" + N + r"([^[:alnum:]_-]|$)",
    "anclada /x/": r"""(^|[[:space:]"'`(])/""" + N + r"(/|[[:space:]]|$)",
    "COPY/ADD": r"(COPY|ADD)[[:space:]](.*[[:space:]])?" + N + r"([[:space:]/]|$)",
    # Ronda 3: tambien `context: ./sql`, `cwd: seeders`, `--project-dir carga`, `--directory`, `chdir(`.
    "directorio de trabajo (cd, context:, cwd:, --project-dir, -f…)":
        r"""((working-directory|working_dir|workdir|context|cwd)[[:space:]]*[:=]|chdir\(|(^|[[:space:]])(cd|pushd|-f|--file|-C|--project-dir|--directory)([[:space:]]+|=))[[:space:]]*["']?(\./)?"""
        + N + r"""([[:space:]"'&;),]|/?$)""",
    "linea propia": r"^[[:space:]]*!?/?" + N + r"/?[[:space:]]*$",
}
# Lo que no se reescribe nunca: docs historicos y evidencia de la raiz (que se mueve a docs/).
HISTORICO = ("docs/trabajo/", "evidencia/", "docs/evidencia/",
             "docs/auditoria-recursos/01-comparacion-archivos.md")  # EJEC-E4 (5)
# Rutas DENTRO de un contenedor o claves de JSON: no son rutas del repo. Ronda 3: ya no hay excepcion
# para COPY/ADD; ahi solo se descarta el ULTIMO argumento (el destino), ver sin_destino().
CONTENEDOR = re.compile(r'(-f /sql/|"/sql/aplicar|:/repo/sql|"/carga)')
COPY = re.compile(r"^(\s*(?:COPY|ADD)\b.*?)\s+\S+\s*$")

# Casos testigo: cada uno TIENE que aparecer hoy. Si uno no aparece, el kill-test esta ciego.
TESTIGOS = [
    ("F1 cd sql en ci.yml", "A", ".github/workflows/ci.yml", r"cd sql &&"),
    ("F2 compose ../..", "B", "despliegue/compose/base.yml", r"\.\./\.\."),
    ("F2 crear-topicos ../..", "B", "despliegue/host/crear-topicos.sh", r"/\.\./\.\."),
    ("resolve(\"sql\") raiz por carpeta", "A", "plataforma/comun-pruebas/src/main/java/bo/aportaya/plataforma/pruebas/BaseDePrueba.java", r'resolve\("sql"\)'),
    ("Path.of(\"seeders\")", "A", "servicios/identidad/src/test/java/bo/aportaya/identidad/SegregacionDeFuncionesTest.java", r'Path\.of\("seeders"'),
    ("COPY bd bd", "A", "despliegue/Dockerfile", r"COPY bd bd"),
    ("COPY sql /sql (origen del repo)", "A", "despliegue/Dockerfile.esquema", r"COPY sql /sql"),
    ("CODEOWNERS /sql/", "A", ".github/CODEOWNERS", r"^/sql/"),
    ("$RAIZ/evidencia", "A", "despliegue/ensayos/arranque/lib.sh", r"\$RAIZ/evidencia"),
]

# Carpeta tope de cada grupo, antes y despues de mover. La parte B mira ambas.
TOPES = ["despliegue", "bd", "sql", "seeders", "carga", "tools", "planes", "entregables",
         "infra/despliegue", "infra/bd", "infra/sql", "infra/seeders", "infra/carga",
         "docs/planes", "docs/entregables", "herramientas"]
A_INFRA = ("despliegue", "bd", "sql", "seeders", "carga")
ASCENSO = (r"""((^|[^.[:alnum:]_])\.\.(/|["':[:space:])]|$)|__file__.*\.parent|__file__.*parents\[)""")

RAIZ_GIT = None  # cwd de git; el autotest lo apunta a un repo temporal


def py(regex):
    """Traduce las clases POSIX del ERE de git grep a la sintaxis de `re`."""
    for a, b in (("[:alnum:]", "A-Za-z0-9"), ("[:alpha:]", "A-Za-z"), ("[:space:]", "\\s")):
        regex = regex.replace(a, b)
    return regex


def git(*args):
    return subprocess.run(["git", *args], capture_output=True, text=True, cwd=RAIZ_GIT).stdout.splitlines()


def sin_destino(texto):
    """En COPY/ADD el ultimo argumento es el destino (dentro de la imagen): se descarta."""
    m = COPY.match(texto)
    return m.group(1) if m else texto


def nombres_evidencia():
    raiz = RAIZ_GIT or "."
    for d in ("docs/evidencia", "evidencia"):
        if os.path.isdir(os.path.join(raiz, d)):
            return sorted(os.listdir(os.path.join(raiz, d)))
    return []


def falsos(texto, ruta):
    """EJEC-E4 (3) y (4): quita los fragmentos que no son rutas viejas de la raiz."""
    nombres = "|".join(map(re.escape, nombres_evidencia())) or "(?!)"
    texto = re.sub(r"docs\\", "docs/", texto)  # ruta de Windows (`.\docs\PROGRESO.md`): ya es la nueva
    texto = re.sub(r"carga(?!/k6)", " ", texto)
    texto = re.sub(r"tools(?!/extraer_anexos)", " ", texto)
    texto = re.sub(r"(?<![/\w.-])evidencia/(?!(" + nombres + r")(?![\w.-])|\*)", " ", texto)

    def relativa(m):
        destino = os.path.normpath(os.path.join(os.path.dirname(ruta), m.group(1) + m.group(3)))
        return " " if os.path.exists(os.path.join(RAIZ_GIT or ".", destino)) else m.group(0)
    return re.sub(r"((\.\./)+)(planes|entregables|evidencia|bd|carga|tools|seeders|PROGRESO\.md|PENDIENTES\.md)", relativa, texto)


def es_viva(texto, ruta=""):
    """Queda alguna ruta del repo despues de quitar destinos de COPY y fragmentos de contenedor?"""
    resto = falsos(CONTENEDOR.sub(" ", sin_destino(texto)), ruta)
    return any(re.search(py(r), resto) for r in PATRONES_A.values())


def parte_a():
    vivas, historicas, contenedor = [], 0, []
    vistas = set()
    for nombre, regex in PATRONES_A.items():
        for linea in git("grep", "-n", "-I", "-E", regex, "--", ".",
                         ":!docs/trabajo/2026-12-02-kong-capturas-microservicios"):
            ruta, nro, texto = linea.split(":", 2)
            if (ruta, nro) in vistas:
                continue
            vistas.add((ruta, nro))
            if ruta.startswith(HISTORICO) or "/evidencia/" in ruta:
                historicas += 1
            elif es_viva(texto, ruta):
                vivas.append((nombre, ruta, nro, texto.strip()))
            else:
                contenedor.append(f"{ruta}:{nro}")
    return vivas, historicas, contenedor


def niveles(texto):
    """Niveles que sube la expresion, contados desde el directorio del archivo."""
    m = re.search(r"((?:\.parent)+)", texto)
    if m and "__file__" in texto:
        return m.group(1).count(".parent") - 1  # el primer .parent ES el directorio del archivo
    m = re.search(r"parents\[(\d+)\]", texto)
    if m and "__file__" in texto:
        return int(m.group(1))
    m = re.search(r"(?<![.\w])((?:\.\./)*\.\.)(?=[/\"':\s)]|$)", texto)
    return m.group(1).count("..") if m else None


def tope_de(ruta):
    for t in sorted(TOPES, key=len, reverse=True):
        if ruta.startswith(t + "/"):
            return t
    return None


def parte_b(prefijo):
    filas = []
    existentes = [t for t in TOPES if os.path.isdir(os.path.join(RAIZ_GIT or ".", t))]
    if not existentes:
        return filas
    for linea in git("grep", "-n", "-I", "-E", ASCENSO, "--", *existentes,
                     ":!*.md", ":!*.sql", ":!*.json"):
        ruta, nro, texto = linea.split(":", 2)
        if texto.lstrip().startswith(("#", "//", "--", "*")):
            continue
        sube = niveles(texto)
        if sube is None:
            continue
        tope = tope_de(ruta)
        if prefijo and tope in A_INFRA:
            ruta_n, tope_n = prefijo + ruta, prefijo + tope
        else:
            ruta_n, tope_n = ruta, tope
        prof = ruta_n.count("/")          # componentes del directorio del archivo
        prof_tope = tope_n.count("/") + 1  # componentes de la carpeta tope
        if sube <= prof - prof_tope:
            estado = "INT"  # aterriza dentro de su carpeta tope: se mueve con ella
        elif sube == prof:
            estado = "OK "  # aterriza en la raiz
        else:
            estado = "MAL"
        filas.append((estado, ruta, nro, sube, prof, texto.strip()[:90]))
    return filas


def correr(prefijo, imprimir=True):
    vivas, historicas, contenedor = parte_a()
    filas = parte_b(prefijo)
    malas = [f for f in filas if f[0] == "MAL"]
    if imprimir:
        print(f"== Parte A: referencias vivas a rutas viejas = {len(vivas)} "
              f"(historicas excluidas: {historicas}; solo-contenedor excluidas: {len(contenedor)})")
        por = {}
        for nombre, *_ in vivas:
            por[nombre] = por.get(nombre, 0) + 1
        for k, v in sorted(por.items()):
            print(f"   {k}: {v}")
        print("   solo-contenedor o falso positivo de EJEC-E4 (no se reescriben): " + ", ".join(contenedor))
        print(f"\n== Parte B{' simulando infra/' if prefijo else ''}: {len(filas)} lineas suben niveles; "
              f"{sum(f[0] == 'OK ' for f in filas)} a la raiz, {sum(f[0] == 'INT' for f in filas)} internas, "
              f"{len(malas)} MAL")
        for estado, ruta, nro, sube, prof, texto in filas:
            print(f"   {estado} {ruta}:{nro} sube={sube} profundidad={prof}  {texto}")
    return vivas, filas, malas


def testigos(vivas, filas, lista):
    ciegos = 0
    for nombre, parte, ruta, regex in lista:
        fuente = ([(r, n, t) for _, r, n, t in vivas] if parte == "A"
                  else [(r, n, t) for e, r, n, _s, _p, t in filas if e != "INT"])
        hits = [f"{r}:{n}" for r, n, t in fuente if r == ruta and re.search(regex, t)]
        ciegos += not hits
        print(f"   {'ENCONTRADO' if hits else 'CIEGO     '} [{parte}] {nombre}: {', '.join(hits)}")
    return ciegos


def autotest():
    """Testigos sinteticos en un repo git temporal. No crea nada en este repo."""
    global RAIZ_GIT
    archivos = {
        "despliegue/Dockerfile.esquema": "COPY sql /sql\nCOPY --from=b /capas/app/ ./\nRUN psql -f /sql/aplicar.sql\n",
        "despliegue/compose/t.yml": "    build:\n      context: ./sql\n    working_dir: /app\n    x:\n      cwd: seeders\n"
                                    "      command: k6 --project-dir carga\n      - ../observabilidad/x.yml:/etc/x.yml:ro\n",
        "bd/uno.sh": 'RAIZ="$(cd "$(dirname "$0")/.." && pwd)"\n',
        "bd/dos.sh": 'RAIZ="$(cd "$(dirname "$0")/../.." && pwd)"\n',
        "tools/r.py": 'RAIZ = pathlib.Path(__file__).resolve().parent.parent\n',
        ".github/workflows/ci.yml": "      - run: cd sql && psql -f aplicar.sql\n        working-directory: seeders\n",
        "scripts/a.sh": 'docker run -v "$REPO/sql:/repo/sql:ro" postgres\n',
        "scripts/b.sh": "echo servicios/x/src/main/resources/sql/a.sql\n",
    }
    with tempfile.TemporaryDirectory() as d:
        for ruta, contenido in archivos.items():
            os.makedirs(os.path.join(d, os.path.dirname(ruta)), exist_ok=True)
            with open(os.path.join(d, ruta), "w") as f:
                f.write(contenido)
        subprocess.run(["git", "init", "-q", d], check=True)
        subprocess.run(["git", "-C", d, "add", "-A"], check=True)
        RAIZ_GIT = d
        vivas, filas, _ = correr("", imprimir=False)
        _, filas_infra, _ = correr("infra/", imprimir=False)
        clave_a = {(r, n) for _, r, n, _ in vivas}
        estado = {(r, n): e for e, r, n, *_ in filas}
        estado_infra = {(r, n): e for e, r, n, *_ in filas_infra}
        casos = [
            ("A ve COPY sql /sql (origen)", ("despliegue/Dockerfile.esquema", "1") in clave_a),
            ("A NO cuenta psql -f /sql/ (contenedor)", ("despliegue/Dockerfile.esquema", "3") not in clave_a),
            ("A ve context: ./sql", ("despliegue/compose/t.yml", "2") in clave_a),
            ("A NO cuenta working_dir: /app", ("despliegue/compose/t.yml", "3") not in clave_a),
            ("A ve cwd: seeders", ("despliegue/compose/t.yml", "5") in clave_a),
            ("A ve --project-dir carga", ("despliegue/compose/t.yml", "6") in clave_a),
            ("A ve cd sql &&", (".github/workflows/ci.yml", "1") in clave_a),
            ("A ve working-directory: seeders", (".github/workflows/ci.yml", "2") in clave_a),
            ("A ve $REPO/sql aunque la linea tenga :/repo/sql", ("scripts/a.sh", "1") in clave_a),
            ("A NO cuenta servicios/x/.../sql/", ("scripts/b.sh", "1") not in clave_a),
            ("B: $(dirname $0)/.. en bd/ llega a la raiz hoy", estado.get(("bd/uno.sh", "1")) == "OK "),
            ("B: $(dirname $0)/.. en bd/ es MAL simulando infra/", estado_infra.get(("bd/uno.sh", "1")) == "MAL"),
            ("B: ../.. en bd/ (profundidad 1) es MAL hoy", estado.get(("bd/dos.sh", "1")) == "MAL"),
            ("B: __file__.parent.parent en tools/ llega a la raiz", estado.get(("tools/r.py", "1")) == "OK "),
            ("B: ../observabilidad dentro de despliegue/ es interna", estado.get(("despliegue/compose/t.yml", "7")) == "INT"),
            ("B: ../observabilidad sigue interna simulando infra/", estado_infra.get(("despliegue/compose/t.yml", "7")) == "INT"),
        ]
    RAIZ_GIT = None
    fallas = 0
    for nombre, ok in casos:
        fallas += not ok
        print(f"   {'PASS' if ok else 'FAIL'} {nombre}")
    print(f"AUTOTEST: {len(casos) - fallas}/{len(casos)} PASS")
    return fallas


def main():
    global RAIZ_GIT
    if "--raiz" in sys.argv:
        RAIZ_GIT = sys.argv[sys.argv.index("--raiz") + 1]
    if "--autotest" in sys.argv:
        sys.exit(1 if autotest() else 0)
    prefijo = "infra/" if "--simular-infra" in sys.argv else ""
    vivas, filas, malas = correr(prefijo)
    print("\n== Casos testigo (tienen que aparecer hoy)")
    ciegos = testigos(vivas, filas, TESTIGOS)
    print(f"\nRESULTADO: parteA={len(vivas)} parteB_mal={len(malas)} testigos_ciegos={ciegos}")
    sys.exit(0 if not vivas and not malas else 1)


if __name__ == "__main__":
    main()
