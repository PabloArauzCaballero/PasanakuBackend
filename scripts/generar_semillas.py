#!/usr/bin/env python3
"""
Convierte los seeders JSON de infra/seeders/ en SQL aplicable.

    python3 scripts/generar_semillas.py

Lee
    infra/seeders/minimos/*.json   catálogos que también van a producción
    infra/seeders/dev/*.json       datos de desarrollo y QA — NUNCA a producción
Escribe
    sql/60_semillas/         SQL de los seeders mínimos + sembrar.sql
    sql/61_dev/              SQL de los datos de dev + sembrar_dev.sql
    despliegue/ensayos/sembrar_test.sh
    despliegue/ensayos/sandbox_licencia_test.sh
    despliegue/ensayos/politica_invitacion_test.sh
                             el bloque «SQL-GENERADO» de cada guion: la misma siembra de
                             las cuentas sinteticas (17), del sandbox de GRUPO_PASANAKU
                             (18) y de las politicas de token (minimos/13, para que una
                             base ya poblada reciba la version nueva de INVITACION_GRUPO),
                             para aplicarlas EN TEST sin copiarlas a mano

La separación entre los dos conjuntos es dura y la verifica este mismo script:
ninguna tabla escrita por `minimos/` puede escribirse desde `dev/`, `minimos/` no
toca datos de personas, y el orquestador de dev arranca con una guarda que aborta
si la base no está marcada como entorno de desarrollo.

Los JSON son la fuente de verdad. El SQL es un derivado: no lo edite.

Formato de cada archivo:

    {
      "descripcion": "…",
      "bloques": [
        {
          "tabla": "cuenta_contable",
          "conflicto": ["codigo"],       // ON CONFLICT (…) DO NOTHING
          "actualizar": ["columna"],     // opcional: ON CONFLICT (…) DO UPDATE SET columna = EXCLUDED.columna
          "completar": {"si_nulo": "col", "columnas": ["col", "otra"]},
                                         // opcional: rellena SOLO filas incompletas (WHERE tabla.col IS NULL);
                                         // las ya completas no se tocan (paso MIGRAR de la regla 97.3)
          "filas": [ { "codigo": "1.1.01", … } ]
        }
      ]
    }

Valores especiales dentro de una fila:

    {"$ref": "tarifario", "codigo": "GENERAL", "version": 1}
        → subconsulta (SELECT id FROM tarifario WHERE codigo=… AND version=…)
    {"$sql": "now()"}          → se emite tal cual
    {"$fecha": "+30 days"}     → current_date + intervalo
    listas y objetos comunes   → literal JSONB
"""

import json
import pathlib
import re
import shutil


import sys

sys.path.insert(0, str(pathlib.Path(__file__).parent))
from generar_ddl import SEARCH_PATH_SQL  # noqa: E402 — UNA sola definicion del search_path

# Estos informes se imprimen con acentos y flechas. En Windows la consola entrega
# stdout en cp1252 y el generador muere con UnicodeEncodeError despues de haber
# escrito los archivos — en tres de las cinco maquinas del parque.
if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8")

sys.path.insert(0, str(pathlib.Path(__file__).parent))
from modelo import cargar, clase_de, ESQUEMA, MUDANZA_H4S5M6, MUDANZA_H4S3M3  # noqa: E402


def nombre_sql(tabla):
    """Nombre con el que la semilla nombra la tabla.

    Las semillas van sin esquema y las resuelve el search_path. La excepcion son las tablas de la mudanza
    H4.S5.M6 (auditoria -> cumplimiento): hasta el contract conviven las dos copias, y el search_path pone
    `auditoria` primero, asi que sin esquema la semilla escribiria en la vieja. Al contraer, vuelve a ser el nombre.
    """
    if tabla in MUDANZA_H4S5M6:
        return f"{ESQUEMA['12']}.{tabla}"
    # H4.S3.M3 (identidad -> kyc): igual que arriba; el search_path pone `identidad` antes que `kyc`.
    if tabla in {t for t, _ in MUDANZA_H4S3M3}:
        return f"{ESQUEMA['16']}.{tabla}"
    return tabla

ORIGEN = pathlib.Path("infra/seeders")
DESTINOS = {
    "minimos": (pathlib.Path("sql/60_semillas"), "sembrar.sql",
                "Catálogos mínimos — también se aplican en producción"),
    "dev": (pathlib.Path("sql/61_dev"), "sembrar_dev.sql",
            "Datos de desarrollo — NO aplicar en producción"),
    # Volumen sintetico para los tableros (scripts/generar_volumen_dev.py). Conjunto aparte, con su
    # propia marca: asi entra tambien en una base que ya tiene la demo de dev/. Misma guarda de entorno.
    "volumen": (pathlib.Path("sql/62_volumen"), "sembrar_volumen.sql",
                "Volumen sintético (Faker) para tableros — NO aplicar en producción"),
}

# Lo que debe decir el campo "entorno" de cada archivo de la carpeta.
ETIQUETA = {"minimos": "minimo", "dev": "dev", "volumen": "dev"}

# El día de un catálogo es el de Bolivia: con `current_date`, sembrar entre las 20:00 y las 24:00 de La Paz dejaba
# límites, impuestos y umbrales vigentes recién desde mañana (condición 281).
HOY_LA_PAZ = "use {\"$sql\": \"(now() AT TIME ZONE 'America/La_Paz')::date\"}"

# Tablas con datos de personas: `minimos/` no las toca nunca. Un catálogo que
# necesita una persona está mal modelado, o es un dato de dev disfrazado.
PROHIBIDAS_EN_MINIMOS = {
    "usuario", "credencial_acceso", "historial_credencial", "sesion",
    "documento_identidad", "verificacion_kyc", "declaracion_pep",
    "debida_diligencia", "expediente_cliente", "perfil_financiero",
    "perfil_transaccional", "direccion_usuario", "canal_vinculado",
    "factor_mfa", "dispositivo", "movimiento_billetera",
    "asiento_contable", "linea_asiento", "intento_autenticacion",
    "aceptacion_contrato", "consentimiento", "referencia_personal",
}

# `cuenta_billetera` es la unica excepcion, y acotada: las cuentas DE SISTEMA (custodia de
# inversion, ingresos de la plataforma, puente de custodia) no son de nadie y el sistema no opera
# sin ellas, tampoco en TEST ni en produccion. Entran a `minimos/` solo si cumplen TODO esto:
#   - su tipo no es USUARIO ni GRUPO (esas son de personas);
#   - no nombran usuario_id ni grupo_id;
#   - nacen en cero (ningun saldo se siembra: el saldo sale del libro);
#   - ninguna se repite en dev/ (un numero_cuenta, un solo dueño).
TIPOS_DE_SISTEMA_EN_MINIMOS = {
    "CUSTODIA_INVERSION", "PLATAFORMA_INGRESOS", "PLATAFORMA_IMPUESTOS_POR_PAGAR",
    "PUENTE_CUSTODIA", "SUSPENSO_NO_IDENTIFICADO", "LIQUIDACION_PROVEEDOR", "FONDO_GARANTIA", "OBLIGACION_ALIADOS",
}

# Guarda que encabeza el orquestador de dev: sin esta marca, no siembra.
def guarda_dev(marca):
    """Las dos preguntas que se hacen UNA vez, antes de insertar nada.

    La primera es de entorno: estas filas no entran a una base que no esté
    marcada como de desarrollo.

    La segunda es de repetición. `bd:dev` corre cada vez que alguien pide
    `bd:humo`, y 113 de las tablas de la demo no tienen clave natural: ahí un
    `ON CONFLICT DO NOTHING` no tiene con qué chocar y no evita nada. La segunda
    corrida duplicaba todo, y el primer subselect que esperaba una fila moría
    con «more than one row returned by a subquery».

    La respuesta se calcula acá y viaja en `app.dev_sembrado`, local a la
    transacción. No se consulta la marca dentro de cada bloque a propósito: el
    primero la insertaría y los demás se saltearían solos. Como el archivo entero
    corre en una transacción, la decisión es todo o nada y no quedan medias
    siembras.
    """
    return "\n".join([
        "-- GUARDA 1 — sin esto, estas semillas no entran a ninguna base.",
        "-- La marca la pone el arranque de desarrollo, nunca un despliegue:",
        "--   ALTER DATABASE pasanaku SET app.entorno = 'dev';",
        "DO $$",
        "BEGIN",
        "  IF current_setting('app.entorno', true) IS DISTINCT FROM 'dev' THEN",
        "    RAISE EXCEPTION",
        "      'SEMILLAS DE DEV BLOQUEADAS: app.entorno = %, se exige ''dev''',",
        "      coalesce(nullif(current_setting('app.entorno', true), ''), '<sin definir>');",
        "  END IF;",
        "END $$;",
        "",
        "-- GUARDA 2 — volver a sembrar no duplica. La marca se mira UNA sola vez",
        "-- y todos los bloques leen esa respuesta:",
        f"--   {marca['tabla']} WHERE {marca['donde']}",
        "DO $$",
        "BEGIN",
        f"  IF EXISTS (SELECT 1 FROM {marca['tabla']} WHERE {marca['donde']}) THEN",
        "    PERFORM set_config('app.dev_sembrado', 'si', true);",
        "    RAISE NOTICE 'Semillas de desarrollo ya presentes: no se inserta nada."
        " Para rehacerlas, ./gradlew bd:reset';",
        "  ELSE",
        "    PERFORM set_config('app.dev_sembrado', 'no', true);",
        "  END IF;",
        "END $$;",
        "",
    ])


def lit(valor):
    if valor is None:
        return "NULL"
    if isinstance(valor, bool):
        return "TRUE" if valor else "FALSE"
    if isinstance(valor, (int, float)):
        return str(valor)
    if isinstance(valor, dict):
        if "$sql" in valor:
            return valor["$sql"]
        if "$fecha" in valor:
            return f"(current_date + interval '{valor['$fecha']}')"
        if "$ref" in valor:
            tabla = valor["$ref"]
            cond = " AND ".join(f"{k} = {lit(v)}" for k, v in valor.items() if k != "$ref")
            return f"(SELECT id FROM {nombre_sql(tabla)} WHERE {cond})"
        return "'" + json.dumps(valor, ensure_ascii=False).replace("'", "''") + "'::jsonb"
    if isinstance(valor, list):
        return "'" + json.dumps(valor, ensure_ascii=False).replace("'", "''") + "'::jsonb"
    return "'" + str(valor).replace("'", "''") + "'"


def envolver_dev(cuerpo):
    """Deja `cuerpo` bajo la respuesta que calculó la GUARDA 2."""
    sangrado = "\n".join("    " + l if l.strip() else l for l in cuerpo.rstrip().splitlines())
    return ("DO $siembra$\nBEGIN\n"
            "  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN\n"
            f"{sangrado}\n"
            "  END IF;\nEND $siembra$;\n")


def bloque_sql(b, dev=False):
    # Bloque de SQL suelto (por ejemplo, ajustes de entorno de prueba). NO se
    # envuelve en la guarda de dev: un DO es PL/pgSQL, y ahí un `SELECT` suelto
    # no compila («query has no destination for result data»). Estos bloques se
    # escriben a mano y se hacen re-ejecutables a mano: hoy son UPDATE que fijan
    # un valor, un INSERT con ON CONFLICT y comentarios que explican por qué NO
    # se escribe un saldo.
    if "sql" in b and "tabla" not in b:
        prefijo = f"-- {b['comentario']}\n" if b.get("comentario") else ""
        return prefijo + b["sql"].rstrip() + "\n"
    tabla = b["tabla"]
    filas = b["filas"]
    if not filas:
        return ""
    columnas = list(dict.fromkeys(c for f in filas for c in f))
    conflicto = b.get("conflicto", [])

    # `actualizar` corrige una fila de catálogo ya sembrada sin tocar la base a mano: solo las columnas
    # declaradas, y solo si cambiaron (IS DISTINCT FROM), así la segunda corrida no escribe nada.
    actualizar = b.get("actualizar", [])
    if actualizar and (not conflicto or conflicto == "ninguno"):
        raise SystemExit(f"{tabla}: `actualizar` exige `conflicto` con columnas")

    # `completar` es el paso MIGRAR de un catalogo: una columna agregada despues por `expandir_columnas()` (opcional)
    # deja NULL las filas que ya existian y DO NOTHING nunca las llena. A diferencia de `actualizar`, no pisa una
    # fila ya completa: la guarda es `si_nulo IS NULL`, asi que la segunda corrida no escribe nada.
    completar = b.get("completar")
    if completar:
        if actualizar or not conflicto or conflicto == "ninguno":
            raise SystemExit(f"{tabla}: `completar` exige `conflicto` con columnas y no se combina con `actualizar`")
        if completar.get("si_nulo") not in completar.get("columnas", []):
            raise SystemExit(f"{tabla}: `completar.si_nulo` debe estar en `completar.columnas`")

    def cola():
        if conflicto == "ninguno":
            return ";"
        if conflicto and completar:
            asignaciones = ", ".join(f"{c} = EXCLUDED.{c}" for c in completar["columnas"])
            return (f"\nON CONFLICT ({', '.join(conflicto)}) DO UPDATE SET {asignaciones}"
                    f"\n  WHERE {tabla}.{completar['si_nulo']} IS NULL;")
        if conflicto and actualizar:
            asignaciones = ", ".join(f"{c} = EXCLUDED.{c}" for c in actualizar)
            cambio = " OR ".join(f"{tabla}.{c} IS DISTINCT FROM EXCLUDED.{c}" for c in actualizar)
            return f"\nON CONFLICT ({', '.join(conflicto)}) DO UPDATE SET {asignaciones}\n  WHERE {cambio};"
        if conflicto:
            return f"\nON CONFLICT ({', '.join(conflicto)}) DO NOTHING;"
        return "\nON CONFLICT DO NOTHING;"

    # Una jerarquía dentro de la misma tabla (cuenta_contable.cuenta_padre_id)
    # no se puede sembrar con un único INSERT multi-fila: los subselects de
    # $ref se evalúan contra el estado previo a la sentencia, así que ninguna
    # fila ve a las anteriores y el padre queda en NULL sin que nada falle.
    # En ese caso se emite una sentencia por fila, respetando el orden del
    # archivo (los padres van primero).
    autorreferente = any(
        isinstance(v, dict) and v.get("$ref") == tabla
        for f in filas for v in f.values())

    L = []
    # El comentario queda FUERA de la guarda: el archivo generado se lee.
    encabezado = f"-- {b['comentario']}\n" if b.get("comentario") else ""
    if autorreferente:
        L.append(f"-- Jerarquía en la propia tabla: una sentencia por fila para"
                 f" que cada\n-- hija vea a su madre ya insertada.")
        for f in filas:
            L.append(f"INSERT INTO {nombre_sql(tabla)} ({', '.join(columnas)}) VALUES\n  ("
                     + ", ".join(lit(f.get(c)) for c in columnas) + ")" + cola())
        sql = "\n".join(L) + "\n"
    else:
        L.append(f"INSERT INTO {nombre_sql(tabla)} ({', '.join(columnas)}) VALUES")
        L.append(",\n".join(
            "  (" + ", ".join(lit(f.get(c)) for c in columnas) + ")" for f in filas))
        L[-1] += cola()
        sql = "\n".join(L) + "\n"

    # Tablas sin clave natural: se cargan solo si están vacías, para que
    # volver a sembrar no duplique.
    if b.get("solo_si_vacia"):
        cuerpo = "\n".join("  " + l for l in sql.splitlines())
        sql = (f"DO $$\nBEGIN\n  IF NOT EXISTS (SELECT 1 FROM {nombre_sql(tabla)}) THEN\n"
               f"{cuerpo}\n  END IF;\nEND $$;\n")
    elif dev:
        # `solo_si_vacia` ya emitió su propio DO, y un DO no anida dentro de otro:
        # el bloque que se guarda solo no se vuelve a guardar.
        sql = envolver_dev(sql)
    return encabezado + sql


def validar(entorno, mods):
    """Contrasta cada seeder contra el modelo: tablas, columnas y referencias.

    Es la verificación que atrapa el error más común al escribir semillas: una
    columna que no existe. No sustituye a aplicar el SQL contra PostgreSQL, pero
    no depende de tener una base a mano.
    """
    columnas = {}
    largos = {}
    for d in mods.values():
        for e in d["entidades"].values():
            columnas[e["tabla"]] = {c["nombre"] for c in e["cols"]}
            for c in e["cols"]:
                m = re.fullmatch(r"(?:VAR)?CHAR\((\d+)\)", c["tipo"])
                if m:
                    largos[(e["tabla"], c["nombre"])] = int(m.group(1))

    errores = []
    carpeta = ORIGEN / entorno
    manifiesto = json.loads((carpeta / "manifiesto.json").read_text(encoding="utf-8"))

    def revisar_ref(valor, origen):
        if not isinstance(valor, dict):
            return
        if "$ref" in valor:
            tabla = valor["$ref"]
            if tabla not in columnas:
                errores.append(f"{origen}: $ref a tabla inexistente '{tabla}'")
                return
            for k, v in valor.items():
                if k == "$ref":
                    continue
                if k not in columnas[tabla]:
                    errores.append(f"{origen}: $ref {tabla}.{k} no existe")
                revisar_ref(v, origen)

    for nombre in manifiesto["orden"]:
        ruta = carpeta / nombre
        if not ruta.exists():
            errores.append(f"{nombre}: declarado en el manifiesto pero no existe")
            continue
        texto = ruta.read_text(encoding="utf-8")
        if entorno == "minimos" and re.search(r'current_date|"\$fecha"', texto, re.IGNORECASE):
            errores.append(f"{nombre}: usa el día del servidor (UTC), que de noche ya es mañana en Bolivia; {HOY_LA_PAZ}")
        datos = json.loads(texto)
        for b in datos.get("bloques", []):
            if "tabla" not in b:
                continue
            tabla = b["tabla"]
            if tabla not in columnas:
                errores.append(f"{nombre}: tabla inexistente '{tabla}'")
                continue
            for i, fila in enumerate(b.get("filas", []), start=1):
                for col, valor in fila.items():
                    if col not in columnas[tabla]:
                        errores.append(f"{nombre}: {tabla}.{col} no existe (fila {i})")
                    # Un texto mas largo que la columna no falla aca sino al aplicar el
                    # SQL, con «value too long» y las semillas siguientes sin cargar.
                    tope = largos.get((tabla, col))
                    if tope and isinstance(valor, str) and len(valor) > tope:
                        errores.append(
                            f"{nombre}: {tabla}.{col} mide {len(valor)} y la columna admite {tope} (fila {i})"
                        )
                    revisar_ref(valor, f"{nombre}: {tabla} fila {i}")

    sueltos = {p.name for p in carpeta.glob("*.json")} - {"manifiesto.json"}
    for extra in sorted(sueltos - set(manifiesto["orden"])):
        errores.append(f"{extra}: existe pero no está en el manifiesto")
    return errores


def tablas_de(entorno):
    """Las tablas que escribe un conjunto de seeders."""
    escritas = set()
    for ruta in sorted((ORIGEN / entorno).glob("*.json")):
        if ruta.name == "manifiesto.json":
            continue
        datos = json.loads(ruta.read_text(encoding="utf-8"))
        for b in datos.get("bloques", []):
            if "tabla" in b:
                escritas.add(b["tabla"])
    return escritas


def filas_de(entorno, tabla):
    """Todas las filas que un conjunto de seeders escribe en `tabla`."""
    filas = []
    for ruta in sorted((ORIGEN / entorno).glob("*.json")):
        if ruta.name == "manifiesto.json":
            continue
        datos = json.loads(ruta.read_text(encoding="utf-8"))
        for b in datos.get("bloques", []):
            if b.get("tabla") == tabla:
                filas += [(ruta.name, f) for f in b.get("filas", [])]
    return filas


def validar_cuentas_de_sistema():
    """La excepcion de `cuenta_billetera` en `minimos/`: solo cuentas de sistema, en cero, sin dueño doble."""
    errores = []
    de_minimos = filas_de("minimos", "cuenta_billetera")
    for archivo, f in de_minimos:
        etiqueta = f"minimos/{archivo}: cuenta_billetera {f.get('numero_cuenta')}"
        if f.get("tipo") not in TIPOS_DE_SISTEMA_EN_MINIMOS:
            errores.append(f"{etiqueta}: el tipo '{f.get('tipo')}' no es de sistema; las cuentas de personas van en dev/")
        for prohibida in ("usuario_id", "grupo_id"):
            if f.get(prohibida) is not None:
                errores.append(f"{etiqueta}: nombra {prohibida}; una cuenta de sistema no es de nadie")
        for saldo in ("saldo_disponible", "saldo_retenido"):
            if f.get(saldo) not in (None, 0, 0.0):
                errores.append(f"{etiqueta}: siembra {saldo}; el saldo sale del libro, nunca de una semilla")
    numeros = {f.get("numero_cuenta") for _, f in de_minimos}
    for archivo, f in filas_de("dev", "cuenta_billetera"):
        if f.get("numero_cuenta") in numeros:
            errores.append(
                f"dev/{archivo}: cuenta_billetera {f['numero_cuenta']} ya la siembra minimos/; un solo dueño")
    return errores


def validar_separacion():
    """La frontera dura entre `minimos/` y `dev/`.

    No es una convención de carpetas: es lo que impide que un dato de demostración
    viaje a producción dentro de un catálogo, y que un umbral regulatorio se
    modifique desde un archivo que nadie revisa como si fuera regulatorio.
    """
    errores = []

    for entorno, etiqueta in ETIQUETA.items():
        carpeta = ORIGEN / entorno
        manifiesto = json.loads((carpeta / "manifiesto.json").read_text(encoding="utf-8"))
        if manifiesto.get("entorno") != etiqueta:
            errores.append(f"{entorno}/manifiesto.json: entorno debe ser '{etiqueta}'")
        for nombre in manifiesto["orden"]:
            ruta = carpeta / nombre
            if not ruta.exists():
                continue
            datos = json.loads(ruta.read_text(encoding="utf-8"))
            if datos.get("entorno") != etiqueta:
                errores.append(
                    f"{entorno}/{nombre}: declara entorno "
                    f"'{datos.get('entorno')}' y está en la carpeta de '{etiqueta}'")

    de_minimos, de_dev = tablas_de("minimos"), tablas_de("dev") | tablas_de("volumen")

    for tabla in sorted(de_minimos & PROHIBIDAS_EN_MINIMOS):
        errores.append(f"minimos/: escribe '{tabla}', que es dato de personas")

    errores += validar_cuentas_de_sistema()

    # `cuenta_billetera` la escriben los dos, cada uno con sus filas (ver validar_cuentas_de_sistema).
    for tabla in sorted((de_minimos & de_dev) - {"cuenta_billetera"}):
        errores.append(
            f"colisión: '{tabla}' la escriben mínimos y dev. Un catálogo tiene un"
            f" solo dueño: si es de producción va en minimos/, si no, en dev/")

    return errores


def procesar(entorno):
    carpeta = ORIGEN / entorno
    destino, orquestador, titulo = DESTINOS[entorno]
    if destino.exists():
        shutil.rmtree(destino)
    destino.mkdir(parents=True, exist_ok=True)

    manifiesto = json.loads((carpeta / "manifiesto.json").read_text(encoding="utf-8"))
    archivos, filas_totales = [], 0

    for nombre in manifiesto["orden"]:
        datos = json.loads((carpeta / nombre).read_text(encoding="utf-8"))
        salida = nombre.replace(".json", ".sql")
        L = [f"-- {datos.get('descripcion', nombre)}",
             f"-- GENERADO desde infra/seeders/{entorno}/{nombre} — no editar a mano.", ""]
        for b in datos["bloques"]:
            L.append(bloque_sql(b, dev=(entorno in ("dev", "volumen"))))
            filas_totales += len(b.get("filas", []))
        (destino / salida).write_text("\n".join(L), encoding="utf-8")
        archivos.append(salida)

    # as_posix(): `destino` es un Path, y en Windows se renderiza con contrabarras.
    # Sin esto el comentario cambia segun la maquina que corre el generador y el
    # archivo rebota en cada merge entre el Mac y las Windows.
    L = [f"-- {titulo}",
         f"--   psql -d pasanaku -v ON_ERROR_STOP=1 -f {destino.as_posix()}/{orquestador}",
         "-- GENERADO desde infra/seeders/ — no editar a mano.", "",
         "--",
         "-- El search_path va ACA y no se hereda: este archivo corre en su propia sesion",
         "-- de psql y nombra las tablas sin su esquema. Sin esta linea depende de que la",
         "-- base lo traiga puesto (ALTER DATABASE) o de que quien lo invoque lo pase por",
         "-- la conexion, y falla con «relation does not exist» donde no sea asi.",
         "\\set ON_ERROR_STOP on",
         SEARCH_PATH_SQL,
         "BEGIN;", ""]
    if entorno in ("dev", "volumen"):
        if "marca" not in manifiesto:
            raise SystemExit(
                f"infra/seeders/{entorno}/manifiesto.json no declara `marca`: sin ella las "
                "semillas de desarrollo se duplican al sembrar dos veces. Es una tabla "
                "y una condición que identifican una fila de la propia demo.")
        L += [guarda_dev(manifiesto["marca"])]
    if entorno == "minimos":
        L += ["-- La siembra completa la version 1 del tarifario, que ya rige: R-TAR-02 se lo permite solo a ella y solo al dueno de las tablas.",
              "SET LOCAL aportaya.semilla = 'si';", ""]
    L += [f"\\ir {a}" for a in archivos]
    L += ["", "COMMIT;", ""]
    (destino / orquestador).write_text("\n".join(L), encoding="utf-8")
    return len(archivos), filas_totales


# La siembra de las cuentas sinteticas de TEST (infra/seeders/dev/17-…) tambien viaja DENTRO de un guion
# autocontenido que se ejecuta por ssh en el servidor: ahi no hay repositorio. El SQL que lleva
# no se escribe a mano —seria una segunda fuente de verdad—: este generador lo reescribe entre
# dos marcas cada vez que corre, y un diff despues de generar delata que quedo viejo.
#
# Hoy son ocho, entre ellas: las cuentas sinteticas (dev/17), el sandbox de GRUPO_PASANAKU (dev/18), QR_INTEROP activo en TEST (dev/19), el tipo de cambio sintetico de TEST (dev/20), el catalogo de aliados de demostracion (dev/21) y las politicas de token
# (minimos/13: una base poblada conserva la fila vieja porque la siembra es DO NOTHING; la version nueva entra por aca).
MARCA_INICIO = "# >>> SQL-GENERADO"
MARCA_FIN = "# <<< SQL-GENERADO"
# (semilla, guion que la lleva, palabra de cierre del heredoc, carpeta de seeders de donde sale)
SIEMBRAS_DE_TEST = [
    ("17-usuarios-e2e-sinteticos", pathlib.Path("despliegue/ensayos/sembrar_test.sh"), "SQL_SEMILLA_E2E", "dev"),
    ("18-licencia-sandbox-test", pathlib.Path("despliegue/ensayos/sandbox_licencia_test.sh"), "SQL_SEMILLA_SANDBOX", "dev"),
    ("13-politicas-de-token", pathlib.Path("despliegue/ensayos/politica_invitacion_test.sh"), "SQL_SEMILLA_POLITICA", "minimos"),
    ("19-proveedor-qr-interop-activo-test", pathlib.Path("despliegue/ensayos/proveedor_qr_test.sh"), "SQL_SEMILLA_PROVEEDOR_QR", "dev"),
    ("20-tipo-cambio-test", pathlib.Path("despliegue/ensayos/tipo_cambio_test.sh"), "SQL_SEMILLA_TIPO_CAMBIO", "dev"),
    ("21-catalogo-aliados-demo", pathlib.Path("despliegue/ensayos/catalogo_aliados_test.sh"), "SQL_SEMILLA_CATALOGO", "dev"),
    ("22-socio-e2e-sintetico", pathlib.Path("despliegue/ensayos/sembrar_socio_test.sh"), "SQL_SEMILLA_SOCIO_E2E", "dev"),
    ("29-tercer-participante-e2e", pathlib.Path("despliegue/ensayos/sembrar_tercero_test.sh"), "SQL_SEMILLA_TERCERO_E2E", "dev"),
]


def sincronizar_script_test(semilla, script, fin_de_heredoc, entorno="dev"):
    """Reescribe el bloque SQL-GENERADO de `script` con el SQL de `semilla`. Devuelve las lineas."""
    fuente = DESTINOS[entorno][0] / f"{semilla}.sql"
    if not script.exists() or not fuente.exists():
        return 0
    cuerpo = fuente.read_text(encoding="utf-8").replace("\r\n", "\n").strip("\n")
    if fin_de_heredoc in cuerpo:
        raise SystemExit(f"{fuente}: contiene la palabra de cierre {fin_de_heredoc}; cambiala en el generador")
    bloque = "\n".join([
        f"{MARCA_INICIO} · no editar: lo escribe scripts/generar_semillas.py desde infra/seeders/{entorno}/{semilla}.json",
        "# search_path como el de los orquestadores: este guion corre en su propia sesion de psql.",
        "IFS= read -r -d '' SEMILLA_SQL <<'" + fin_de_heredoc + "' || true",
        SEARCH_PATH_SQL,
        cuerpo,
        fin_de_heredoc,
        MARCA_FIN,
    ])
    actual = script.read_text(encoding="utf-8").replace("\r\n", "\n")
    ini, fin = actual.find(MARCA_INICIO), actual.find(MARCA_FIN)
    if ini < 0 or fin < ini:
        raise SystemExit(f"{script}: faltan las marcas «{MARCA_INICIO}» / «{MARCA_FIN}»")
    nuevo = actual[:ini] + bloque + actual[fin + len(MARCA_FIN):]
    if nuevo != actual:
        # newline="\n": el guion corre en Linux; un CRLF lo rompe («$'\r': command not found»).
        with script.open("w", encoding="utf-8", newline="\n") as f:
            f.write(nuevo)
    return cuerpo.count("\n") + 1


def main():
    mods, _, _ = cargar()
    problemas = validar_separacion()
    for entorno in DESTINOS:
        problemas += validar(entorno, mods)
    if problemas:
        print(f"SEMILLAS INVÁLIDAS ({len(problemas)}):")
        for p in problemas:
            print(f"  - {p}")
        return 1

    total = 0
    for entorno in DESTINOS:
        archivos, filas = procesar(entorno)
        print(f"{entorno:8} → {DESTINOS[entorno][0]}: {archivos} archivos, {filas} filas")
        total += filas
    for semilla, script, cierre, entorno in SIEMBRAS_DE_TEST:
        lineas = sincronizar_script_test(semilla, script, cierre, entorno)
        if lineas:
            print(f"{'':8} → {script.as_posix()}: bloque SQL-GENERADO al dia ({lineas} lineas)")
    print(f"total: {total} filas de semilla · validadas contra el modelo")

    # procesar() vacía sql/60_semillas/ y con eso borraba los COMMENT ON del
    # catálogo (24-metadata-comentarios.sql y su \ir en sembrar.sql). Se
    # reescriben acá para que cada corrida deje la carpeta completa.
    import inyectar_metadata
    inyectar_metadata.generar()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
