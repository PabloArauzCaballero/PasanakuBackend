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
SIN_COTIZACION = """
UPDATE catalogo.umbral_reporte_uif SET activo = false;
INSERT INTO cumplimiento.operacion_evaluada_uif (transaccion_id, secuencia, usuario_id, tipo_transaccion, concepto_operacion, monto,
       moneda, fecha_operacion, ocurrida_en, estado, registrada_en)
VALUES (gen_random_uuid(), 900000 + {dias}, gen_random_uuid(), 'RECARGA', 'CARGA_BILLETERA', 1, 'BOB',
       (now() AT TIME ZONE 'America/La_Paz')::date - {dias}, now(), 'PENDIENTE_TIPO_CAMBIO',
       now() - make_interval(hours => :uif_pendiente_horas + 1));"""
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
AVISO_DE_MORA = """
INSERT INTO garantia.aviso_de_mora (obligacion_id, evento_id, correlation_id, grupo_id, periodo_id, cupo_id, participante_id, registro_id,
       estado, espera, proximo_intento_en, esperando_desde, actualizado_en)
VALUES (gen_random_uuid(), gen_random_uuid(), gen_random_uuid(), gen_random_uuid(), gen_random_uuid(), gen_random_uuid(),
       gen_random_uuid(), {expediente}, '{estado}', {espera}, now() + interval '{proximo}', {desde}, now());"""
LOGRO = """
INSERT INTO transparencia.logro_pendiente (grupo_id, ciclo, codigo, estado, correlation_id, pendiente_desde)
VALUES (gen_random_uuid(), 1, 'GRUPO_PERFECTO', '{estado}', gen_random_uuid(),
       now() - make_interval(days => :logro_dias) + interval '{minutos} minutes');"""
# ALR-72: un turno devuelto de alguien que se retiro. {sabe}: si quedo guardado que ya habia cobrado. {duenos}: cuantos tienen hoy el cupo.
DEVUELTA = """
INSERT INTO grupos.turno (id, grupo_id, periodo_id, cupo_id, orden_asignado, estado, criterio_asignacion, moneda, cobrado_por, devuelto_en)
VALUES (md5('alr72:t')::uuid, md5('alr72:g')::uuid, md5('alr72:p')::uuid, md5('alr72:c')::uuid, 1, 'PROGRAMADO', 'SORTEO', 'BOB',
       md5('alr72:s')::uuid, now() - interval '1 hour');
INSERT INTO grupos.solicitud_retiro (participante_id, motivo, solicitado_en, estado, posicion, liquidacion_calculada, moneda, ya_habia_cobrado)
VALUES (md5('alr72:s')::uuid, 'prueba', now() - interval '2 days', 'APROBADA', 'NEUTRA', 0, 'BOB', {sabe});
INSERT INTO grupos.participante (id, grupo_id, usuario_id, estado, reputacion_al_ingresar, aportes_realizados, aportes_en_mora)
SELECT md5('alr72:d')::uuid, md5('alr72:g')::uuid, md5('alr72:u')::uuid, 'ACTIVO', 0, 0, 0 FROM generate_series(1, {duenos});
INSERT INTO grupos.cupo (id, grupo_id, numero, participante_id, estado, fraccion)
SELECT md5('alr72:c')::uuid, md5('alr72:g')::uuid, 1, md5('alr72:d')::uuid, 'OCUPADO', 1 FROM generate_series(1, {duenos});"""
# ALR-77: un reclamo sin contestar. {limite}: cuanto le queda (negativo: ya vencio). {estado}: el del reclamo.
RECLAMO = """
INSERT INTO cumplimiento.reclamo_cliente (codigo, usuario_id, punto_reclamo_id, categoria, producto, descripcion, canal_ingreso, estado,
       dias_habiles_plazo, plazo_respuesta, conservar_hasta)
VALUES ('PRUEBA-ALR77', gen_random_uuid(), gen_random_uuid(), 'SERVICIO', 'prueba', 'prueba', 'APP', '{estado}', 5,
       now() + make_interval(hours => :reclamo_horas) + interval '{limite} minutes', current_date + 4000);"""
# ALR-19: un reverso que no movio nada porque la plata ya se habia gastado.
RESTITUCION = """
INSERT INTO nucleo_financiero.reverso_transaccion (id, transaccion_original_id, autorizada_por, tipo, motivo, estado, monto_reversado, ejecutada_en)
VALUES (gen_random_uuid(), gen_random_uuid(), gen_random_uuid(), 'ERROR_OPERATIVO', 'prueba', 'EJECUTADO', 10,
        now() - make_interval(hours => {horas}));"""
# ALR-08, ALR-40, ALR-42 y ALR-58 leen por funcion: el rol cuenta sin poder abrir esas tablas.
POR_CRIBAR = """
INSERT INTO cumplimiento.persona_por_cribar (usuario_id, verificacion_id, pedido_en, cribada_en)
VALUES (gen_random_uuid(), gen_random_uuid(), now() - make_interval(mins => :cribado_espera_minutos + 1), {cribada});"""
RECORRIDO = """
DELETE FROM cumplimiento.persona_por_cribar;
DELETE FROM cumplimiento.recorrido_de_lista;
INSERT INTO cumplimiento.recorrido_de_lista (versiones_listas, personas, empezado_en, terminado_en)
VALUES ('prueba', 0, now() - make_interval(hours => :cribado_recorrido_horas + 1), {fin});"""
# ALR-40: el mes ya se informo y despues nacio un registro suyo. {informado}: si despues entro en un reporte.
FUERA_DE_REPORTE = """
INSERT INTO cumplimiento.catalogo_reporte_regulatorio (codigo, organismo, nombre, periodicidad, formato, plazo_dias, base_normativa,
       obligatorio, activo) VALUES ('PRUEBA-ALR40', 'UIF', 'prueba', 'MENSUAL', 'CSV', 15, 'prueba', false, false);
INSERT INTO cumplimiento.reporte_regulatorio (catalogo_reporte_id, periodo, formulario, fecha_corte, estado, cantidad_registros,
       reporte_en_cero, monto_total, fecha_limite, generado_en)
SELECT id, '2001-01', 'PCC-01', date '2001-01-31', 'GENERADO', 0, true, 0, date '2001-02-15', now() - interval '1 hour'
  FROM cumplimiento.catalogo_reporte_regulatorio WHERE codigo = 'PRUEBA-ALR40';
WITH nuevo AS (
  INSERT INTO cumplimiento.registro_operacion_relevante (usuario_id, transaccion_id, umbral_reporte_id, formulario, concepto_operacion,
         es_acumulada, monto, moneda, monto_acumulado_ventana, tipo_cambio_aplicado, monto_equivalente_usd, umbral_aplicado_usd, exento,
         motivo_exencion, periodo_remision, fecha_operacion, registrada_en)
  VALUES (gen_random_uuid(), gen_random_uuid(), gen_random_uuid(), 'PCC-01', 'CARGA_BILLETERA', false, 1, 'USD', 1, 1, 1, 1, true,
         'prueba', '2001-01', timestamptz '2001-01-10', now()) RETURNING id)
INSERT INTO cumplimiento.registro_en_reporte (reporte_regulatorio_id, registro_operacion_id, incluido_en)
SELECT p.id, n.id, now() FROM cumplimiento.reporte_regulatorio p, nuevo n WHERE p.periodo = '2001-01' AND {informado};"""
CONTROL = """
DELETE FROM cumplimiento.control_de_personas;
INSERT INTO cumplimiento.control_de_personas (encendido, exigido, modo, actualizado_en) VALUES (false, {exigido}, 'SOLO_CUENTA', now());"""
MEDIDA = """
INSERT INTO identidad.expediente_medida_cuenta (usuario_id, politica_medida_cuenta_id, causal, medida, motivo, estado, estado_cuenta_previo,
       propuesta_por, propuesta_en, prescribe_en, clave_idempotencia)
VALUES (gen_random_uuid(), gen_random_uuid(), 'FRAUDE_CON_EVIDENCIA', 'SUSPENSION_TEMPORAL', 'prueba', 'NOTIFICACION_PENDIENTE', 'ACTIVO',
       gen_random_uuid(), now() - make_interval(days => :medida_sin_aviso_dias) + interval '{minutos} minutes', now() + interval '1 year',
       'prueba-alr58');"""
CASOS = [
    ("ALR-08", "un alta que espera su control de mas", POR_CRIBAR.format(cribada="NULL"), 1),
    ("ALR-08", "una que ya lo tuvo", POR_CRIBAR.format(cribada="now()"), 0),
    ("ALR-08", "un recorrido que no termino", RECORRIDO.format(fin="NULL"), 1),
    ("ALR-08", "uno que si termino", RECORRIDO.format(fin="now()"), 0),
    ("ALR-40", "un registro que nacio despues del reporte de su mes", FUERA_DE_REPORTE.format(informado="false"), 1),
    ("ALR-40", "uno que ya se informo", FUERA_DE_REPORTE.format(informado="true"), 0),
    ("ALR-42", "el control apagado donde se exige", CONTROL.format(exigido="true"), 1),
    ("ALR-42", "apagado donde no se exige", CONTROL.format(exigido="false"), 0),
    ("ALR-58", "una medida que espera su aviso de mas", MEDIDA.format(minutos=-1), 1),
    ("ALR-58", "una que todavia esta a tiempo", MEDIDA.format(minutos=1), 0),
    ("ALR-77", "un reclamo sin contestar al que le queda menos del umbral", RECLAMO.format(estado="INGRESADO", limite=-1), 1),
    ("ALR-77", "uno al que todavia le queda mas", RECLAMO.format(estado="INGRESADO", limite=1), 0),
    ("ALR-77", "uno ya contestado", RECLAMO.format(estado="CERRADO", limite=-1), 0),
    ("ALR-19", "una restitucion pendiente hace 25 horas", RESTITUCION.format(horas=25), 1),
    ("ALR-19", "una pendiente hace 2 horas", RESTITUCION.format(horas=2), 0),
    ("ALR-06", "un administrador que no confirmo su correo", ADMINISTRADOR.format(confirmado="NULL"), 1),
    ("ALR-06", "uno que si lo confirmo", ADMINISTRADOR.format(confirmado="now()"), 0),
    ("ALR-07", "una operacion que Cumplimiento nunca recibio", OPERACION.format(minutos=1), 1),
    ("ALR-07", "una que todavia esta a tiempo", OPERACION.format(minutos=-1), 0),
    ("ALR-07", "una que solo espera la cotizacion de hoy", SIN_COTIZACION.format(dias=0), 0),
    ("ALR-07", "una que la espera hace demasiado", SIN_COTIZACION.format(dias=30), 1),
    ("ALR-85", "una que espera la cotizacion de hoy", SIN_COTIZACION.format(dias=0), 1),
    ("ALR-85", "una vieja ya es de ALR-07", SIN_COTIZACION.format(dias=30), 0),
    ("ALR-61", "un debito cuyo pago no existe", DEBITO_SIN_PAGO, 1),
    ("ALR-62", "dos cuotas que grupos no dejo pedir", CORRIDA.format(sin_datos=2), 2),
    ("ALR-62", "una corrida que pidio todas", CORRIDA.format(sin_datos=0), 0),
    ("ALR-54", "un aviso que fallo y otro de su caso esperandolo", AVISOS.format(intentos=3, proximo="now()", otro_caso="''"), 1),
    ("ALR-54", "uno recien rescatado, con los intentos en cero", AVISOS.format(intentos=0, proximo="now()", otro_caso="''"), 1),
    ("ALR-54", "uno que fallo y no retiene a nadie", AVISOS.format(intentos=3, proximo="now()", otro_caso="'b'"), 0),
    ("ALR-54", "uno que espera sin haber fallado (Kafka no responde)", AVISOS.format(intentos=0, proximo="NULL", otro_caso="''"), 0),
    ("ALR-70", "un aviso que espera a aportes hace 25 horas",
     AVISO_DE_MORA.format(expediente="gen_random_uuid()", estado="POR_CONFIRMAR", espera="'SIN_RESPUESTA'", proximo="1 hour",
                          desde="now() - interval '25 hours'"), 1),
    ("ALR-70", "uno que nadie retoma hace 25 horas",
     AVISO_DE_MORA.format(expediente="NULL", estado="PENDIENTE", espera="NULL", proximo="-25 hours", desde="NULL"), 1),
    ("ALR-70", "uno que espera hace 23 horas",
     AVISO_DE_MORA.format(expediente="NULL", estado="PENDIENTE", espera="'SIN_RESPUESTA'", proximo="1 hour",
                          desde="now() - interval '23 hours'"), 0),
    ("ALR-70", "uno que espera el fin de la gracia",
     AVISO_DE_MORA.format(expediente="NULL", estado="PENDIENTE", espera="'GRACIA'", proximo="3 days", desde="NULL"), 0),
    ("ALR-70", "uno viejo que ya se aviso",
     AVISO_DE_MORA.format(expediente="gen_random_uuid()", estado="AVISADO", espera="NULL", proximo="-25 hours", desde="NULL"), 0),
    ("ALR-71", "un grupo que espera de mas", LOGRO.format(estado="PENDIENTE", minutos=-1), 1),
    ("ALR-71", "uno que todavia esta a tiempo", LOGRO.format(estado="PENDIENTE", minutos=1), 0),
    ("ALR-71", "uno viejo que ya se resolvio", LOGRO.format(estado="NO_CORRESPONDE", minutos=-1), 0),
    ("ALR-72", "un pago devuelto que no se sabe de quien es", DEVUELTA.format(sabe="NULL", duenos=0), 1),
    ("ALR-72", "uno de quien se sabe que no habia cobrado", DEVUELTA.format(sabe="false", duenos=0), 0),
    ("ALR-72", "uno cuyo cupo ya tiene otro dueño", DEVUELTA.format(sabe="NULL", duenos=1), 0),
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
