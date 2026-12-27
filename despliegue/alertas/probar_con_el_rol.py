#!/usr/bin/env python3
"""Corre TODAS las consultas de reglas.yml entrando a la base como `rol_alarmas`, igual que el servicio desplegado.

  python3 despliegue/alertas/probar_con_el_rol.py --psql 'psql -h localhost -U pasanaku -d pasanaku'

`--psql` es la conexion del dueño, en una base descartable: le pone clave al rol y se la quita al terminar. Una regla que el rol no
puede leer no solo calla: ninguna vuelta termina completa, el contenedor queda «no sano» y suena ALR-44. Falla si una consulta da
error o si no ve lo mismo que el dueño: una politica de fila no da error, devuelve cero.
"""
import argparse
import secrets
import shlex
import sys

import yaml

import evaluar_alarmas as ev

ROL = "rol_alarmas"
# Lo que el rol lee directo de una tabla con politica de fila le llegaria vacio, sin error.
TABLAS_CON_POLITICA = f"""
SELECT DISTINCT n.nspname || '.' || c.relname FROM pg_class c
  JOIN pg_namespace n ON n.oid = c.relnamespace
  JOIN pg_attribute a ON a.attrelid = c.oid AND a.attnum > 0 AND NOT a.attisdropped
 WHERE c.relkind IN ('r', 'p') AND c.relrowsecurity AND n.nspname NOT IN ('pg_catalog', 'information_schema')
   AND has_schema_privilege('{ROL}', n.oid, 'USAGE') AND has_column_privilege('{ROL}', c.oid, a.attnum, 'SELECT')"""


# Que cuente de verdad, con el rol y sin dejar nada (ROLLBACK). `replica`: los correos de prueba no necesitan su cadena de padres.
CORREOS_DE_PRUEBA = f"""
BEGIN;
SET LOCAL session_replication_role = replica;
DELETE FROM notificaciones.envio_notificacion;
INSERT INTO notificaciones.envio_notificacion (notificacion_id, proveedor_id, version_plantilla_id, canal, destinatario,
       clave_idempotencia, encolado_en, contenido_enviado, estado, orden, intentos, max_intentos, costo, moneda, enviado_en)
SELECT gen_random_uuid(), gen_random_uuid(), gen_random_uuid(), 'CORREO', 'prueba', 'alr05-' || g, now(), 'prueba', 'ENVIADO', 1, 1, 1, 0,
       'BOB', now() - interval '1 hour' FROM generate_series(1, :cuantos) g;
DELETE FROM identidad.envio_de_correo;
INSERT INTO identidad.envio_de_correo (parte, reservado_en, huella_de_red)
SELECT :'parte', now() - interval '1 hour', nullif(:'red', '') FROM generate_series(1, :de_identidad) g;
SET LOCAL ROLE {ROL};
%s;
ROLLBACK;"""


def correos_cerca_del_tope(dueno, config):
    regla = next(r for r in config["reglas"] if r["id"] == "ALR-05")
    parametros = {k: str(v) for k, v in config["parametros"].items()}
    justo = -(-config["parametros"]["correo_tope"] * config["parametros"]["correo_aviso"] // 100)
    def de(clave):  # el primer correo de esa parte que ya tiene que avisar
        return -(-config["parametros"][clave] * config["parametros"]["correo_identidad_aviso"] // 100)

    # avisos de notificaciones, parte de identidad, red (inventada), correos de esa parte, lo que tiene que contar
    casos = [(justo - 1, "DINERO", "", 0, 0), (justo, "DINERO", "", 0, justo)]
    for parte in ("ALTA", "RECUPERACION", "INGRESO", "DINERO", "SOCIO", "INTERNO"):
        hasta = de("correo_identidad_" + parte.lower())
        casos += [(0, parte, "", hasta - 1, 0), (0, parte, "", hasta, hasta)]
    una_red = de("correo_identidad_alta_por_red")
    casos += [(0, "ALTA", "red-de-prueba", una_red - 1, 0), (0, "ALTA", "red-de-prueba", una_red, una_red)]
    todas = config["parametros"]["correo_identidad_alta"]  # la parte y la red pasan a la vez: cada correo cuenta una vez
    casos += [(0, "ALTA", "red-de-prueba", todas, todas), (justo, "ALTA", "red-de-prueba", todas, justo + todas)]
    fallas = []
    for cuantos, parte, red, de_identidad, esperado in casos:
        valores = {"cuantos": str(cuantos), "parte": parte, "red": red, "de_identidad": str(de_identidad)}
        visto = ev.consultar(dueno, CORREOS_DE_PRUEBA % regla["detector"], parametros | valores)[-1][0]
        if visto != str(esperado):
            fallas.append(f"ALR-05 con {cuantos} avisos y {de_identidad} de {parte}: conto {visto} y se esperaba {esperado}")
    return fallas


# Una alarma que el rol puede leer y aun asi nunca suena no sirve: se le pone el caso que busca, y al lado uno que no lo es.
ADMINISTRADOR = """
INSERT INTO identidad.usuario (codigo_publico, nombres, apellidos, telefono_e164, estado, nivel_kyc, idioma, zona_horaria,
       fecha_registro, correo_verificado_en)
VALUES ('PRUEBA-ALR06', 'Prueba', 'Prueba', '+59100000006', 'ACTIVO', 'BASICO', 'es-BO', 'America/La_Paz', now(), {confirmado});
INSERT INTO identidad.asignacion_rol (usuario_id, rol_id, ambito, otorgada_por, otorgada_en)
SELECT u.id, r.id, 'GLOBAL', gen_random_uuid(), now() FROM identidad.usuario u, identidad.rol r
 WHERE u.codigo_publico = 'PRUEBA-ALR06' AND r.codigo = 'SYSTEMS_ADMIN';"""
OPERACION = """
INSERT INTO nucleo_financiero.transaccion_billetera (tipo, estado, moneda, monto_total, origen_tipo, origen_id, canal,
       clave_idempotencia, hash_registro, registrada_en)
SELECT 'RECARGA', 'APLICADA', 'BOB', 1, 'AJUSTE', gen_random_uuid(), 'APP', 'prueba-alr07', repeat('0', 64),
       now() - make_interval(mins => :uif_sin_recibir_minutos + ({minutos}));"""
DEBITO_SIN_PAGO = """
INSERT INTO nucleo_financiero.evento_dominio (id, tipo, agregado, agregado_id, payload, correlation_id)
VALUES (gen_random_uuid(), 'nucleo_financiero.aporte_aplicado', 'obligacion_aporte', gen_random_uuid(),
        jsonb_build_object('pagoId', gen_random_uuid(), 'transaccionId', gen_random_uuid()), gen_random_uuid());"""
CORRIDA = """
INSERT INTO aportes.preferencia_pago_automatico (participante_id, activo, actualizado_en, encendido_por)
VALUES (gen_random_uuid(), true, now(), gen_random_uuid());
WITH empezo AS (
  INSERT INTO aportes.corrida_pago_automatico (dia, corrida_en, terminada, pedidas, no_corresponde, sin_datos, fallidas)
  VALUES ((now() AT TIME ZONE 'America/La_Paz')::date, now(), false, 0, 0, 0, 0) RETURNING id, dia)
INSERT INTO aportes.corrida_pago_automatico (inicio_id, dia, corrida_en, terminada, pedidas, no_corresponde, sin_datos, fallidas)
SELECT id, dia, now(), true, 5, 1, {sin_datos}, 0 FROM empezo;"""
AVISOS = """
INSERT INTO grupos.evento_dominio (tipo, agregado, agregado_id, payload, correlation_id, ocurrido_en, estado, intentos, proximo_intento_en)
VALUES ('prueba.alr54', 'grupo', md5('alr54')::uuid, '{{}}', gen_random_uuid(),
        now() - make_interval(mins => :cola_minutos + 1), 'PENDIENTE', {intentos}, {proximo}),
       ('prueba.alr54', 'grupo', md5('alr54' || {otro_caso})::uuid, '{{}}', gen_random_uuid(), now(), 'PENDIENTE', 0, NULL);"""
CASOS = [
    ("ALR-06", "un administrador que no confirmo su correo", ADMINISTRADOR.format(confirmado="NULL"), 1),
    ("ALR-06", "uno que si lo confirmo", ADMINISTRADOR.format(confirmado="now()"), 0),
    ("ALR-07", "una operacion que Cumplimiento nunca recibio", OPERACION.format(minutos=1), 1),
    ("ALR-07", "una que todavia esta a tiempo", OPERACION.format(minutos=-1), 0),
    ("ALR-61", "un debito cuyo pago no existe", DEBITO_SIN_PAGO, 1),
    ("ALR-62", "dos cuotas que grupos no dejo pedir", CORRIDA.format(sin_datos=2), 2),
    ("ALR-62", "una corrida que pidio todas", CORRIDA.format(sin_datos=0), 0),
    ("ALR-54", "un aviso que fallo y otro de su caso esperandolo", AVISOS.format(intentos=3, proximo="now()", otro_caso="''"), 1),
    ("ALR-54", "uno recien rescatado, con los intentos en cero", AVISOS.format(intentos=0, proximo="now()", otro_caso="''"), 1),
    ("ALR-54", "uno que fallo y no retiene a nadie", AVISOS.format(intentos=3, proximo="now()", otro_caso="'b'"), 0),
    ("ALR-54", "uno que espera sin haber fallado (Kafka no responde)", AVISOS.format(intentos=0, proximo="NULL", otro_caso="''"), 0),
]


def suenan(dueno, config):
    parametros = {k: str(v) for k, v in config["parametros"].items()}
    fallas = []
    for codigo, que, poner, suma in CASOS:
        detector = ev.sql_de(next(r for r in config["reglas"] if r["id"] == codigo), "detector", config)
        def con(datos):
            sql = f"BEGIN;\nSET LOCAL session_replication_role = replica;\n{datos}\nSET LOCAL ROLE {ROL};\n{detector};\nROLLBACK;"
            return int(ev.consultar(dueno, sql, parametros)[-1][0])
        antes, visto = con(""), con(poner)
        if visto != antes + suma:
            fallas.append(f"{codigo} con {que}: conto {visto} y se esperaba {antes + suma}")
    return fallas


def probar(dueno, del_rol, config):
    parametros = {k: str(v) for k, v in config["parametros"].items()}
    fallas = [f"{t}: el rol la lee directo y tiene politica de fila; usar una funcion fn_ops_*"
              for t, in ev.consultar(dueno, TABLAS_CON_POLITICA, {})]
    corridas = 0
    for regla in config["reglas"]:
        if regla.get("fuente"):  # prometheus o prueba: no van a la base
            continue
        for clave in ("detector", "evidencia"):  # tambien las apagadas: al encenderlas tienen que andar
            if clave not in regla:
                continue
            corridas += 1
            sql = ev.sql_de(regla, clave, config)
            try:
                visto = ev.consultar(del_rol, sql, parametros)
            except ev.ErrorDeEjecucion as e:
                fallas.append(f"{regla['id']} {clave}: {str(e).splitlines()[0]}")
                continue
            if clave == "detector" and visto != ev.consultar(dueno, sql, parametros):
                fallas.append(f"{regla['id']} {clave}: el rol no cuenta lo mismo que el dueño")
    return corridas, fallas


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--psql", required=True, help="conexion del dueño a una base descartable")
    dueno = ap.parse_args().psql
    config = yaml.safe_load(ev.REGLAS.read_text(encoding="utf-8"))
    clave = secrets.token_hex(16)
    ev.consultar(dueno, "SELECT format('ALTER ROLE rol_alarmas LOGIN PASSWORD %L', :'clave')\n\\gexec\n", {"clave": clave})
    try:
        partes = shlex.split(dueno)
        for opcion in ("-U", "--username"):
            if opcion in partes:
                del partes[partes.index(opcion):partes.index(opcion) + 2]
        del_rol = shlex.join(["env", f"PGPASSWORD={clave}", "PGOPTIONS=-c default_transaction_read_only=on", *partes, "-U", ROL])
        corridas, fallas = probar(dueno, del_rol, config)
        fallas += correos_cerca_del_tope(dueno, config)
        fallas += suenan(dueno, config)
    finally:
        ev.consultar(dueno, "ALTER ROLE rol_alarmas NOLOGIN PASSWORD NULL", {})
    for falla in fallas:
        print(f"FALLA · {falla}")
    print(f"{corridas} consultas con {ROL}: {len(fallas)} fallas")
    return 1 if fallas or not corridas else 0


if __name__ == "__main__":
    sys.exit(main())
