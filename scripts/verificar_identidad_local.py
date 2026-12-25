#!/usr/bin/env python3
"""
La identidad de la persona vive en la transaccion, nunca en la conexion.

    python3 -I scripts/verificar_identidad_local.py              (falla si algo la fija fuera de la transaccion)
    python3 -I scripts/verificar_identidad_local.py --self-test

PgBouncer reparte las conexiones por transaccion y no las limpia: lo que se fija en la sesion lo hereda quien venga
despues. Por eso, en el codigo principal de servicios y plataforma y en sql/, falla:

  * `set_config(clave, valor, X)` si X no es el literal `true`, tambien partido en varias lineas o con X como parametro;
  * `SET app.x` / `SET SESSION app.x` (y `aportaya.x`): solo vale `SET LOCAL`;
  * `ALTER ROLE ... SET app.x`, y la misma clave como opcion de la conexion (`-c app.x=...`);
  * `SET ROLE` y `SET SESSION AUTHORIZATION` sin `LOCAL`.

`ALTER DATABASE ... SET app.entorno` se permite: marca una base de desarrollo, no a una persona.
Es estatico: no ve una sentencia armada con variables, salvo que `set_config(` quede a la vista (y entonces falla).
"""
import pathlib
import re
import sys

R = pathlib.Path(__file__).resolve().parent.parent
if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8")

CLAVE = r"(?:app|aportaya)\.\w+"
# Un comentario o una cadena, lo que empiece primero: asi `--` o `//` dentro de una cadena no cortan nada.
JAVA = re.compile(r'"""(?:\\.|[^\\])*?"""|"(?:\\.|[^"\\\n])*"|\'(?:\\.|[^\'\\\n])\'|//[^\n]*|/\*.*?\*/', re.S)
SQL = re.compile(r"'(?:''|[^'])*'|--[^\n]*|/\*.*?\*/", re.S)
YAML = re.compile(r'"(?:\\.|[^"\\\n])*"|(?:^|(?<=\s))#[^\n]*', re.M)
REGLAS = (
    (re.compile(rf"\bSET\s+(?:SESSION\s+)?\\?\"?{CLAVE}", re.I), "se fija en la sesion: usa SET LOCAL o set_config(..., true)"),
    (re.compile(r"\bSET\s+(?:SESSION\s+)?ROLE\b(?!\s*=\s*\?)", re.I), "cambia el rol de la sesion: usa SET LOCAL ROLE"),
    (re.compile(r"\bSET\s+SESSION\s+AUTHORIZATION\b", re.I), "cambia el usuario de la sesion"),
    (re.compile(rf"-c(?:\s|%20|\+)*(?:{CLAVE}|role)(?:\s|%20)*(?:=|%3D)", re.I), "la fija al abrir la conexion"),
    # Lo que no se puede leer entero falla: es la unica forma de que nadie lo esconda sin querer.
    (re.compile(r"\bset_config\b(?!\s*\()|\bsetConfig\s*\(", re.I), "set_config que no es la llamada literal: no se puede leer"),
    (re.compile(r'"\s*SET\s+(?:SESSION\s+)?"\s*\+', re.I), "SET con la clave en una variable: no se puede leer"),
    (re.compile(r"'\s*SET\s+(?:SESSION\s+)?%", re.I), "SET armado con format(): no se puede leer"),
    (re.compile(r'\bname\s*\(\s*"(?:app|aportaya)"'), "la clave armada con name(): usa set_config(..., true)"),
)


def sin_comentarios(texto: str, lexico: re.Pattern) -> str:
    """Borra los comentarios y conserva los saltos de linea, para poder decir en cual esta."""
    def cambiar(m: re.Match) -> str:
        t = m.group()
        return re.sub(r"[^\n]", " ", t) if t.startswith(("//", "/*", "--", "#")) else t
    return lexico.sub(cambiar, texto)


def argumentos(texto: str, desde: int) -> list[str] | None:
    """Los argumentos de la llamada cuyo parentesis abre en `desde`; None si no cierra."""
    nivel, en_cadena, actual, todos = 0, False, "", []
    for c in texto[desde:desde + 2000]:
        if c == "'":
            en_cadena = not en_cadena
        if not en_cadena:
            if c == "(":
                nivel += 1
                if nivel == 1:
                    continue
            elif c == ")":
                nivel -= 1
                if nivel == 0:
                    return [*todos, actual.strip()]
            elif c == "," and nivel == 1:
                todos.append(actual.strip())
                actual = ""
                continue
        actual += c
    return None


def revisar(texto: str, tipo: str) -> list[tuple[int, str]]:
    limpio = sin_comentarios(texto, {"java": JAVA, "sql": SQL}.get(tipo, YAML))
    if tipo == "java":
        # Una cadena partida con `+` es una sola sentencia. Los saltos se conservan para no correr las lineas.
        limpio = re.sub(r'"(\s*)\+(\s*)"', lambda m: re.sub(r"[^\n]", "", m[1] + m[2]) or " ", limpio)
    mal = []
    for m in re.finditer(r"\bset_config\s*(?=\()", limpio, re.I):
        args = argumentos(limpio, m.end())
        if args is None or len(args) != 3 or args[2].lower() != "true":
            mal.append((m.start(), "set_config sin `true` como tercer argumento: queda en la conexion"))
    for regla, motivo in REGLAS:
        mal += [(m.start(), motivo) for m in regla.finditer(limpio)
                # ALTER DATABASE ... SET app.entorno: la marca de una base de desarrollo.
                if not (re.search(r"\bALTER\s+DATABASE\s+\S+\s+$", limpio[:m.start()], re.I)
                        and m.group().lower().endswith("app.entorno"))]
    return sorted((limpio.count("\n", 0, i) + 1, motivo) for i, motivo in mal)


def archivos():
    for raiz in ("servicios", "plataforma"):
        for a in sorted((R / raiz).glob("*/src/main/**/*")):
            # comun-pruebas es la biblioteca de las pruebas: abre la conexion con el rol a proposito y no se despliega.
            if "comun-pruebas" not in a.parts and a.suffix in (".java", ".sql", ".yml", ".yaml", ".properties"):
                yield a
    yield from sorted((R / "sql").rglob("*.sql"))


def self_test() -> int:
    casos = (
        ("java", '''dsl.execute("select set_config('app.usuario_id', ?, false)", usuario);''', 1, "set_config con false"),
        ("java", '''dsl.execute("SET app.rol = 'BACKOFFICE'");''', 1, "SET de sesion"),
        ("java", '''dsl.execute("select set_config('app.rol', ?, true)", rol);''', 0, "set_config local"),
        ("java", '''dsl.execute("select set_config('app.rol', ?, ?)", rol, local);''', 1, "el alcance como parametro"),
        ("java", '''dsl.execute("select set_config('app.rol',"\n + " ?,"\n + " false)", rol);''', 1, "partido en lineas"),
        ("java", '''dsl.execute("""\n select set_config('app.rol', ?,\n true)\n """, rol);''', 0, "bloque de texto local"),
        ("java", '''dsl.execute("select set_config(" + clave + ", ?, true)");''', 0, "clave variable, alcance local"),
        ("java", '''dsl.execute("select set_config('app.rol', ?, " + alcance + ")");''', 1, "alcance variable"),
        ("java", '''// SET app.rol = 'x'\n/* set_config('app.rol', 'x', false) */''', 0, "comentarios"),
        ("java", '''var u = "http://x"; dsl.execute("SET SESSION aportaya.x = 1");''', 1, "una URL no esconde lo que sigue"),
        ("java", '''dsl.execute("SET LOCAL ROLE svc_x"); dsl.execute("SET LOCAL app.rol = 'x'");''', 0, "SET LOCAL"),
        ("java", '''dsl.execute("SET ROLE svc_x");''', 1, "SET ROLE"),
        ("sql", "SET SESSION AUTHORIZATION otro;", 1, "SET SESSION AUTHORIZATION"),
        ("sql", "ALTER ROLE svc_x SET app.rol = 'sistema';", 1, "ALTER ROLE"),
        ("sql", "ALTER DATABASE x SET app.entorno = 'dev';", 0, "la marca de desarrollo"),
        ("sql", "ALTER DATABASE x SET app.rol = 'sistema';", 1, "ALTER DATABASE con otra clave"),
        ("java", 'dsl.execute("SET \\"app.rol\\" = 1");', 1, "la clave entre comillas"),
        ("java", 'dsl.execute("SET " + CLAVE + " = 1");', 1, "SET con la clave variable"),
        ("java", 'DSL.function("set_config", String.class, val("app.rol"), val(x), val(false));', 1, "set_config por DSL"),
        ("java", 'Routines.setConfig(dsl.configuration(), "app.rol", x, false);', 1, "la rutina generada"),
        ("java", 'dsl.set(name("app", "rol"), val(x)).execute();', 1, "SET por DSL"),
        ("sql", "EXECUTE format('SET %I = %L', clave, valor);", 1, "SET armado con format"),
        ("sql", "PERFORM set_config('row_security', previo, true); -- SET app.x = 1", 0, "funcion de la base, local"),
        ("sql", "PERFORM set_config('app.rol', coalesce(a, 'x'), false);", 1, "funcion de la base, de sesion"),
        ("yml", "connection-init-sql: SET app.rol = 'x'", 1, "al abrir la conexion del pool"),
        ("yml", "url: jdbc:postgresql://b/x?options=-c%20app.rol=x", 1, "opcion de la conexion"),
    )
    mal = 0
    for tipo, texto, esperado, nombre in casos:
        bien = len(revisar(texto, tipo)) == esperado
        mal += not bien
        print(("PASS " if bien else "FAIL ") + nombre)
    return 1 if mal else 0


def main() -> int:
    if "--self-test" in sys.argv[1:]:
        return self_test()
    vistos = fallas = java = 0
    for a in archivos():
        vistos += 1
        java += a.suffix == ".java"
        for linea, motivo in revisar(a.read_text(encoding="utf-8", errors="replace"), a.suffix.lstrip(".")):
            fallas += 1
            print(f"FALLA {a.relative_to(R).as_posix()}:{linea} · {motivo}")
    if vistos < 500 or java < 500:
        print(f"FALLA solo se vieron {vistos} archivos, {java} de Java: el recorrido no encontro el codigo.")
        return 1
    print(f"{'FALLA' if fallas else 'OK'} · {vistos} archivos, {fallas} lugar(es) que fijan la identidad fuera de la transaccion")
    return 1 if fallas else 0


if __name__ == "__main__":
    sys.exit(main())
