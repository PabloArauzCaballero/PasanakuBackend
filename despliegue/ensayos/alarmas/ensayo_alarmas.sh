#!/usr/bin/env bash
# Ensayo de INYECCION DE INCIDENTES para las alarmas de despliegue/alertas/reglas.yml (H13.S1.M5).
#
#   bash C:/Users/Usuario/.claude/ram-guard/heavy.sh bash despliegue/ensayos/alarmas/ensayo_alarmas.sh
#
# PostgreSQL desechable en Docker (127.0.0.1:${PUERTO}, 5439 por omision), con el esquema real.
# Fases: (0) recien creada suenan solo las cuatro que avisan que algo no empezo, y en orden no suena nada; (1) se inyectan los nueve incidentes y suenan las nueve,
# cada una con su responsable por rol y el cuerpo de notificacion que `notificaciones` espera;
# (2) una alarma abierta no se repite en el registro; (3) se responde segun el procedimiento y las
# nueve se resuelven, con su duracion; (4) sin nadie a quien avisar la alarma falla en voz alta.
# Todo dato es sintetico. Sale con 0 solo si las cinco fases se cumplen.
set -u

AQUI="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO="$(cd "$AQUI/../../.." && pwd)"
PUERTO="${PUERTO:-5439}"
CT="${CONTENEDOR:-aportaya-pg-s2-alarmas}"
IMAGEN="${IMAGEN:-postgres:16}"
TMP="${TMP:-${TEMP:-/tmp}/ensayo-alarmas-s2}"
REGISTRO="$TMP/alarmas.jsonl"
mkdir -p "$TMP"; : > "$REGISTRO"
FALLAS=0
INICIE_DOCKER=0
PY="${PYTHON:-python}"

ms() { echo $(( $(date +%s%N) / 1000000 )); }
paso() { echo; echo "== $*"; }
falla() { echo "FALLA: $*"; FALLAS=$((FALLAS + 1)); }
sql() { MSYS_NO_PATHCONV=1 docker exec -i "$CT" psql -v ON_ERROR_STOP=1 -q -tA -U pasanaku -d pasanaku "$@"; }
alarmas() { PYTHONUTF8=1 "$PY" "$REPO/despliegue/alertas/evaluar_alarmas.py" \
  --psql "docker exec -i $CT psql -U pasanaku -d pasanaku" --registro "$REGISTRO" "$@"; }

limpiar() {
  docker rm -f -v "$CT" >/dev/null 2>&1
  [ "$INICIE_DOCKER" = 1 ] && { docker desktop stop >/dev/null 2>&1 || taskkill //IM "Docker Desktop.exe" //F >/dev/null 2>&1; }
}
trap limpiar EXIT

echo "ENSAYO DE ALARMAS · $(date -u +%Y-%m-%dT%H:%M:%SZ) · contenedor $CT · puerto $PUERTO"
if ! docker info >/dev/null 2>&1; then
  INICIE_DOCKER=1; paso "levantando Docker Desktop"
  ("/c/Program Files/Docker/Docker/Docker Desktop.exe" >/dev/null 2>&1 &)
  for _ in $(seq 1 60); do docker info >/dev/null 2>&1 && break; sleep 5; done
  docker info >/dev/null 2>&1 || { echo "Docker no levanto"; exit 3; }
fi

paso "F0 base desechable con el esquema real y los catalogos"
docker rm -f -v "$CT" >/dev/null 2>&1
MSYS_NO_PATHCONV=1 docker run -d --name "$CT" -e POSTGRES_DB=pasanaku -e POSTGRES_USER=pasanaku -e POSTGRES_PASSWORD=pasanaku \
  -e POSTGRES_INITDB_ARGS="--encoding=UTF8 --locale=C" -p "127.0.0.1:${PUERTO}:5432" \
  -v "$REPO/sql:/repo/sql:ro" -v "$REPO/despliegue/compose/init:/docker-entrypoint-initdb.d:ro" \
  "$IMAGEN" -c max_connections=100 -c shared_buffers=128MB >/dev/null || { echo "no pude crear $CT"; exit 4; }
for _ in $(seq 1 90); do
  docker exec "$CT" pg_isready -U pasanaku -d pasanaku >/dev/null 2>&1 && sleep 3 \
    && docker exec "$CT" pg_isready -U pasanaku -d pasanaku >/dev/null 2>&1 && break
  sleep 3
done
sql -f /repo/sql/aplicar.sql >"$TMP/aplicar.log" 2>&1 || { tail -5 "$TMP/aplicar.log"; exit 5; }
# Los catalogos se siembran SIN ON_ERROR_STOP: son de otro carril y pueden estar a mitad de cambio. Lo que este
# ensayo necesita (los roles) se verifica abajo; los errores de siembra se informan, no se tapan.
sql -v ON_ERROR_STOP=0 -f /repo/sql/60_semillas/sembrar.sql >"$TMP/semillas.log" 2>&1
echo "   siembra de catalogos: $(grep -c 'ERROR' "$TMP/semillas.log") error(es)"; grep 'ERROR' "$TMP/semillas.log" | head -3 | sed 's/^/   /'
# HALLAZGO: sql/60_semillas/10-roles-y-permisos.sql:22 falla con «value too long for type character varying(60)» (el nombre del rol
# SERVICIO_INVERSIONES supera rol.nombre VARCHAR(60)) y, al ser un solo INSERT, NINGUN rol queda sembrado. Es de otro carril; para que
# el ensayo no dependa de ello se crean SOLO los 4 roles que usa, con los codigos del catalogo (sinteticos para esta base desechable).
echo "   roles sembrados por el catalogo: $(sql -c 'select count(*) from identidad.rol')"
sql -c "INSERT INTO identidad.rol (codigo, nombre, ambito, es_sistema) VALUES ('TESORERIA','Tesoreria','GLOBAL',true),('OFICIAL_CUMPLIMIENTO','Oficial de cumplimiento','GLOBAL',true),('SOPORTE','Soporte','GLOBAL',true),('RESPONSABLE_SEGURIDAD','Responsable de seguridad','GLOBAL',true),('ADMIN_PLATAFORMA','Administrador de plataforma','GLOBAL',true) ON CONFLICT (codigo) DO NOTHING"

echo "-- personal sintetico con su rol (el catalogo de roles es el sembrado; ADMIN_PLATAFORMA queda SIN persona a proposito)"
sql <<'SQL'
INSERT INTO identidad.usuario (id, codigo_publico, nombres, apellidos, telefono_e164, fecha_nacimiento, estado, nivel_kyc, idioma, zona_horaria, fecha_registro)
SELECT uuid_in(md5('s2:' || r)::cstring), left('S2' || r, 12), 'Sintetico', r, '+000000' || lpad(i::text, 6, '0'),
       DATE '1990-01-01', 'ACTIVO', 'COMPLETO', 'es-BO', 'America/La_Paz', now()
  FROM (VALUES (1, 'TESORERIA'), (2, 'OFICIAL_CUMPLIMIENTO'), (3, 'SOPORTE'), (4, 'RESPONSABLE_SEGURIDAD')) v(i, r);
-- quien otorga el rol es OTRA persona (ck_asignacion_no_autoasignada: nadie se asigna a si mismo, R-SEG-07)
INSERT INTO identidad.usuario (id, codigo_publico, nombres, apellidos, telefono_e164, fecha_nacimiento, estado, nivel_kyc, idioma, zona_horaria, fecha_registro)
VALUES (uuid_in(md5('s2:otorgante')::cstring), 'S2OTORGANTE', 'Sintetico', 'Otorgante', '+000000999999', DATE '1990-01-01', 'ACTIVO', 'COMPLETO', 'es-BO', 'America/La_Paz', now());
INSERT INTO identidad.asignacion_rol (usuario_id, rol_id, ambito, otorgada_por, otorgada_en)
SELECT uuid_in(md5('s2:' || r.codigo)::cstring), r.id, 'GLOBAL', uuid_in(md5('s2:otorgante')::cstring), now()
  FROM identidad.rol r WHERE r.codigo IN ('TESORERIA','OFICIAL_CUMPLIMIENTO','SOPORTE','RESPONSABLE_SEGURIDAD');
SQL

paso "F1 una base recien creada: suenan SOLO las cuatro que avisan que algo no empezo a funcionar"
# Es lo que dicen sus reglas: ALR-06 (nadie de seguridad confirmo su correo), ALR-25 (nunca se cargo una cotizacion), ALR-28 (el
# control de saldos nunca corrio) y ALR-74 (el control del libro contable nunca corrio). En su propio registro: el de las fases siguientes empieza en orden.
: > "$TMP/f1-recien-creada.jsonl"
alarmas --registro "$TMP/f1-recien-creada.jsonl" > "$TMP/f1.txt" 2>&1
SUENAN="$(sed -n 's/^\[\(ALR-[0-9]*\)\].*DISPARADA.*/\1/p' "$TMP/f1.txt" | sort | tr '\n' ' ')"
[ "$SUENAN" = "ALR-06 ALR-25 ALR-28 ALR-74 " ] && echo "   OK $SUENAN" || falla "F1: en una base recien creada debian sonar ALR-06 ALR-25 ALR-28 ALR-74 y sonaron: $SUENAN"
sql <<'SQL'
-- Lo que un entorno en marcha ya tiene. Todo es sintetico: la cotizacion no es la del Banco Central.
UPDATE identidad.usuario SET correo_verificado_en = now() WHERE nombres = 'Sintetico';
INSERT INTO catalogo.tipo_cambio (moneda_origen, moneda_destino, fecha, tipo_cambio, fuente, fuente_url, cargado_en)
VALUES ('USD', 'BOB', (now() AT TIME ZONE 'America/La_Paz')::date, 1, 'BCB', 'ensayo-sintetico', now());
INSERT INTO nucleo_financiero.control_saldo_contable (corrido_en, cuentas_revisadas, cuentas_distintas, detalle) VALUES (now(), 0, 0, '[]');
INSERT INTO nucleo_financiero.control_contable (corrido_en, comparaciones, distintas, sin_dato) VALUES (now(), 0, 0, 0);
SQL

paso "F1 todo en orden: no debe sonar nada (una operacion anterior a la vigencia de los umbrales es un dato, no una alarma)"
sql <<'SQL'
BEGIN;
SET LOCAL session_replication_role = replica;
INSERT INTO cumplimiento.operacion_evaluada_uif (transaccion_id, secuencia, usuario_id, tipo_transaccion, concepto_operacion, monto, moneda, fecha_operacion, ocurrida_en, estado, registrada_en)
SELECT uuid_in(md5('s2:tx-anterior')::cstring), 900001, uuid_in(md5('s2:persona')::cstring), 'RECARGA', 'CARGA_BILLETERA', 100, 'BOB', min(vigente_desde) - 1, min(vigente_desde) - 1, 'PENDIENTE_UMBRAL', now() - interval '10 hours'
  FROM catalogo.umbral_reporte_uif WHERE activo;
COMMIT;
SQL
alarmas; RC=$?
[ "$RC" = 0 ] && echo "   OK rc=0" || falla "F1: con todo en orden la salida debia ser 0 y fue $RC"

paso "F2 INYECCION de los nueve incidentes"
T_INYECCION=$(ms)
sql <<'SQL'
-- Dos cuentas de custodia activas (datos sinteticos; numero cifrado = relleno, no una cuenta real).
INSERT INTO nucleo_financiero.cuenta_custodia (id, tipo, entidad_financiera, numero_cuenta_cifrado, version_llave, numero_enmascarado,
       moneda, saldo_segun_banco, saldo_segun_libro, fecha_saldo, contrato_referencia, es_principal, estado, abierta_en) VALUES
 ('c0570d1a-0000-4000-8000-000000000001','CUENTA_RECAUDADORA','Entidad sintetica','relleno-s2',1,'****0001','BOB',900,900,now(),'S2-CONTRATO-1',true,'ACTIVA',current_date),
 ('c0570d1a-0000-4000-8000-000000000002','CUENTA_ENCAJE','Entidad sintetica','relleno-s2',1,'****0002','BOB',0,0,now(),'S2-CONTRATO-2',false,'ACTIVA',current_date);
-- ALR-01 brecha de caja: hay 900 en custodia y 1000 de dinero electronico emitido. (La cuenta 2 queda SIN conciliar: ALR-04.)
INSERT INTO nucleo_financiero.conciliacion_custodia (cuenta_custodia_id, fecha, saldo_dinero_electronico, saldo_custodia, saldo_en_transito, cumple_encaje, estado)
VALUES ('c0570d1a-0000-4000-8000-000000000001', current_date, 1000, 900, 0, false, 'DESCUADRADA');
-- ALR-02 atraso: una obligacion que vencio y salio de gracia hace 15 dias. Se inserta sin los padres
-- (grupo, periodo, cupo, participante): replica desactiva las FK SOLO en esta sesion de ensayo.
BEGIN;
SET LOCAL session_replication_role = replica;
INSERT INTO aportes.obligacion_aporte (grupo_id, periodo_id, cupo_id, participante_id, tipo, monto_esperado, moneda, monto_pagado,
       monto_recargo, monto_condonado, monto_cubierto_garantia, estado, fecha_vencimiento, fecha_fin_gracia, dias_mora)
VALUES (uuid_in(md5('s2:grupo')::cstring), uuid_in(md5('s2:periodo')::cstring), uuid_in(md5('s2:cupo')::cstring), uuid_in(md5('s2:part')::cstring),
        'APORTE_PERIODICO', 100, 'BOB', 0, 0, 0, 0, 'EN_MORA', current_date - 20, current_date - 15, 15);
COMMIT;
-- ALR-07 control de operaciones: una operacion confirmada hace una hora que cumplimiento nunca recibio.
BEGIN;
SET LOCAL session_replication_role = replica;
INSERT INTO nucleo_financiero.transaccion_billetera (id, tipo, estado, moneda, monto_total, origen_tipo, origen_id, canal, clave_idempotencia, hash_registro, ocurrida_en, registrada_en)
VALUES (uuid_in(md5('s2:tx')::cstring), 'RECARGA', 'APLICADA', 'BOB', 100, 'ORDEN_RECARGA', uuid_in(md5('s2:orden')::cstring), 'APP', 's2-tx', 'relleno-s2', now() - interval '1 hour', now() - interval '1 hour');
COMMIT;
-- ALR-08 recorrido a medias: una persona espera su control de alta hace dos horas.
INSERT INTO cumplimiento.persona_por_cribar (usuario_id, verificacion_id, pedido_en)
VALUES (uuid_in(md5('s2:persona')::cstring), uuid_in(md5('s2:verificacion')::cstring), now() - interval '2 hours');
-- ALR-40 registros fuera de reporte: el mes se informo en cero hace una hora y despues nacio un registro suyo.
INSERT INTO cumplimiento.catalogo_reporte_regulatorio (codigo, organismo, nombre, periodicidad, formato, plazo_dias, base_normativa, obligatorio, activo)
VALUES ('S2-REP', 'UIF', 'Reporte sintetico', 'MENSUAL', 'CSV', 15, 'Sintetica', false, false);
INSERT INTO cumplimiento.reporte_regulatorio (catalogo_reporte_id, periodo, formulario, fecha_corte, estado, cantidad_registros, reporte_en_cero, monto_total, fecha_limite, generado_en)
SELECT id, '2001-01', 'PCC-01', date '2001-01-31', 'GENERADO', 0, true, 0, date '2001-02-15', now() - interval '1 hour'
  FROM cumplimiento.catalogo_reporte_regulatorio WHERE codigo = 'S2-REP';
BEGIN;
SET LOCAL session_replication_role = replica;
INSERT INTO cumplimiento.registro_operacion_relevante (usuario_id, transaccion_id, umbral_reporte_id, formulario, concepto_operacion, es_acumulada, monto, moneda,
       monto_acumulado_ventana, tipo_cambio_aplicado, monto_equivalente_usd, umbral_aplicado_usd, exento, motivo_exencion, periodo_remision, fecha_operacion, registrada_en)
VALUES (uuid_in(md5('s2:persona')::cstring), uuid_in(md5('s2:tx40')::cstring), uuid_in(md5('s2:umbral')::cstring), 'PCC-01', 'CARGA_BILLETERA', false, 1, 'USD',
        1, 1, 1, 1, true, 'sintetico', '2001-01', timestamptz '2001-01-10', now());
COMMIT;
-- ALR-42 control de personas apagado en un ambiente donde es exigido.
INSERT INTO cumplimiento.control_de_personas (encendido, exigido, modo, actualizado_en) VALUES (false, true, 'SOLO_CUENTA', now());
-- ALR-03 cola detenida: un evento pendiente hace una hora y otro TOMADO por un relevo que murio.
INSERT INTO nucleo_financiero.evento_dominio (tipo, agregado, agregado_id, payload, correlation_id, ocurrido_en, estado)
VALUES ('s2.inyectado', 'asiento', uuid_in(md5('s2:ev1')::cstring), '{}', uuid_in(md5('s2:c1')::cstring), now() - interval '1 hour', 'PENDIENTE');
INSERT INTO aportes.evento_dominio (tipo, agregado, agregado_id, payload, correlation_id, ocurrido_en, estado, tomado_en, tomado_por)
VALUES ('s2.inyectado', 'pago', uuid_in(md5('s2:ev2')::cstring), '{}', uuid_in(md5('s2:c2')::cstring), now() - interval '2 hours', 'TOMADO', now() - interval '2 hours', 'relevo-que-murio');
-- ALR-54 caso retenido: un aviso que fallo y otro posterior del MISMO caso esperandolo. El tercero tambien fallo, pero no
-- retiene a nadie: es ALR-03 y no cuenta aca.
INSERT INTO grupos.evento_dominio (tipo, agregado, agregado_id, payload, correlation_id, ocurrido_en, estado, ultimo_error)
VALUES ('s2.inyectado', 'grupo', uuid_in(md5('s2:ev3')::cstring), '{}', uuid_in(md5('s2:c3')::cstring), now() - interval '3 hours', 'FALLIDO', 'no se pudo'),
       ('s2.inyectado', 'grupo', uuid_in(md5('s2:ev3')::cstring), '{}', uuid_in(md5('s2:c4')::cstring), now() - interval '1 minute', 'PENDIENTE', NULL),
       ('s2.inyectado', 'grupo', uuid_in(md5('s2:ev4')::cstring), '{}', uuid_in(md5('s2:c5')::cstring), now() - interval '3 hours', 'FALLIDO', 'no se pudo');
SQL
T_DETECTA0=$(ms)
alarmas --json > "$TMP/f2.txt" 2>&1; RC=$?
T_DETECTA1=$(ms)
grep '^\[ALR\|^AVISO' "$TMP/f2.txt" | sed 's/^/   /'
[ "$RC" = 3 ] || falla "F2: debian sonar alarmas (rc=3) y la salida fue $RC"
for r in ALR-01 ALR-02 ALR-03 ALR-04 ALR-07 ALR-54 ALR-08 ALR-40 ALR-42; do
  grep -q "\[$r\].*DISPARADA" "$TMP/f2.txt" || falla "F2: la regla $r NO sono"
done
[ "$(grep '"regla": "ALR-54"' "$REGISTRO" | grep -c '"conteo": 1[,}]')" = 1 ] || falla "F2: ALR-54 debia contar UN caso retenido"
echo "   deteccion (inyeccion -> alarma): $(( T_DETECTA1 - T_INYECCION )) ms"

paso "F3 el responsable por rol, el escalamiento y el cuerpo de la notificacion"
"$PY" - "$REGISTRO" "$REPO" <<'PY' || FALLAS=$((FALLAS + 1))
import json, sys, pathlib, uuid, yaml
registro, repo = sys.argv[1], pathlib.Path(sys.argv[2])
alarmas = [json.loads(l) for l in open(registro, encoding="utf-8") if l.strip()]
entrada = yaml.safe_load((repo / "servicios/notificaciones/src/main/resources/openapi/notificaciones.yaml").read_text(encoding="utf-8"))["components"]["schemas"]["EntradaNotificacion"]
esperadas = set(entrada["required"])
roles = {"ALR-01": ("responsable", "TESORERIA"), "ALR-02": ("responsable", "SOPORTE"),
         "ALR-03": ("escalamiento", "RESPONSABLE_SEGURIDAD"), "ALR-04": ("responsable", "TESORERIA"),
         "ALR-07": ("responsable", "OFICIAL_CUMPLIMIENTO"),
         "ALR-54": ("escalamiento", "RESPONSABLE_SEGURIDAD"),
         "ALR-08": ("responsable", "OFICIAL_CUMPLIMIENTO"),
         "ALR-40": ("responsable", "OFICIAL_CUMPLIMIENTO"),
         "ALR-42": ("responsable", "OFICIAL_CUMPLIMIENTO")}
malo = 0
for a in alarmas:
    nivel, rol = roles[a["regla"]]
    ok = a["nivel"] == nivel and a["avisado_a_rol"] == rol and len(a["destinatarios"]) == 1
    for n in a["notificaciones"]:
        ok = ok and set(n) == esperadas and uuid.UUID(n["destinatarioId"]) and isinstance(n["datos"], dict) \
            and all(isinstance(v, str) for v in n["datos"].values())
    ok = ok and (repo / a["runbook"]).is_file()
    print(f"   {a['regla']} {a['severidad']:8} nivel={a['nivel']:12} rol={a['avisado_a_rol']:22} runbook existe={(repo / a['runbook']).is_file()} cuerpo valido={ok}")
    malo += 0 if ok else 1
print(f"   EntradaNotificacion exige {sorted(esperadas)}; alarmas registradas: {len(alarmas)}")
sys.exit(1 if malo or len(alarmas) != 9 else 0)
PY

paso "F4 una alarma abierta NO se repite en el registro (se informa como vigente)"
alarmas > "$TMP/f4.txt" 2>&1; RC=$?
grep '^\[ALR' "$TMP/f4.txt" | sed 's/^/   /'
[ "$RC" = 3 ] || falla "F4: debian seguir sonando (rc=3), rc=$RC"
[ "$(grep -c 'alarma_disparada' "$REGISTRO")" = 9 ] || falla "F4: el registro se duplico"
[ "$(grep -c 'VIGENTE' "$TMP/f4.txt")" = 9 ] || falla "F4: las nueve debian figurar como vigentes"

paso "F5 RESPUESTA segun los procedimientos (docs/operacion/alarmas/*) y resolucion"
T_RESP0=$(ms)
sql <<'SQL'
-- ALR-01 (procedimiento: reponer fondos y re-conciliar): la entidad repone 100 y se concilia de nuevo.
UPDATE nucleo_financiero.cuenta_custodia SET saldo_segun_banco = 1000, saldo_segun_libro = 1000 WHERE id = 'c0570d1a-0000-4000-8000-000000000001';
INSERT INTO nucleo_financiero.conciliacion_custodia (cuenta_custodia_id, fecha, saldo_dinero_electronico, saldo_custodia, saldo_en_transito, cumple_encaje, estado, ejecutada_en)
VALUES ('c0570d1a-0000-4000-8000-000000000001', current_date + 1, 1000, 1000, 0, true, 'CUADRADA', now() + interval '1 second');
-- ALR-04 (procedimiento: ejecutar la conciliacion que falta): se concilia la segunda cuenta.
INSERT INTO nucleo_financiero.conciliacion_custodia (cuenta_custodia_id, fecha, saldo_dinero_electronico, saldo_custodia, saldo_en_transito, cumple_encaje, estado)
VALUES ('c0570d1a-0000-4000-8000-000000000002', current_date, 0, 0, 0, true, 'CUADRADA');
-- ALR-02 (procedimiento: cobrar o llevar a debido proceso): el participante paga.
UPDATE aportes.obligacion_aporte SET monto_pagado = monto_esperado, estado = 'PAGADO', fecha_pago_efectivo = now() WHERE dias_mora = 15;
-- ALR-07 (procedimiento: el oyente vuelve y la puesta al dia recupera la operacion).
INSERT INTO cumplimiento.operacion_evaluada_uif (transaccion_id, secuencia, tipo_transaccion, concepto_operacion, monto, moneda, fecha_operacion, ocurrida_en, estado)
SELECT id, secuencia, tipo, 'CARGA_BILLETERA', monto_total, moneda, ocurrida_en::date, ocurrida_en, 'SIN_TITULAR' FROM nucleo_financiero.transaccion_billetera WHERE clave_idempotencia = 's2-tx';
-- ALR-08 (procedimiento: la fuente vuelve y el trabajo criba a la persona).
UPDATE cumplimiento.persona_por_cribar SET cribada_en = now() WHERE verificacion_id = uuid_in(md5('s2:verificacion')::cstring);
-- ALR-40 (procedimiento: Cumplimiento lo informa y queda anotado en un reporte).
INSERT INTO cumplimiento.registro_en_reporte (reporte_regulatorio_id, registro_operacion_id, incluido_en)
SELECT p.id, r.id, now() FROM cumplimiento.reporte_regulatorio p, cumplimiento.registro_operacion_relevante r
 WHERE p.periodo = '2001-01' AND r.periodo_remision = '2001-01';
-- ALR-42 (procedimiento: encenderlo y reiniciar el servicio).
UPDATE cumplimiento.control_de_personas SET encendido = true, encendido_desde = now();
-- ALR-03 (procedimiento: reiniciar el relevo; NUNCA marcar a mano): el relevo vuelve y publica lo pendiente.
UPDATE nucleo_financiero.evento_dominio SET estado = 'PUBLICADO', publicado_en = now() WHERE tipo = 's2.inyectado';
UPDATE aportes.evento_dominio SET estado = 'PUBLICADO', publicado_en = now(), tomado_en = NULL, tomado_por = NULL WHERE tipo = 's2.inyectado';
-- ALR-54 (procedimiento: corregir la causa; el relevo publica en orden y el caso se destraba).
UPDATE grupos.evento_dominio SET estado = 'PUBLICADO', publicado_en = now() WHERE tipo = 's2.inyectado';
SQL
alarmas > "$TMP/f5.txt" 2>&1; RC=$?
T_RESP1=$(ms)
grep '^\[ALR' "$TMP/f5.txt" | sed 's/^/   /'
[ "$RC" = 0 ] || falla "F5: respondidas las nueve la salida debia ser 0 y fue $RC"
[ "$(grep -c 'alarma_resuelta' "$REGISTRO")" = 9 ] || falla "F5: faltan resoluciones en el registro"
echo "   respuesta + verificacion: $(( T_RESP1 - T_RESP0 )) ms"

paso "F6 sin nadie a quien avisar la alarma FALLA en voz alta (rc=4), no calla"
sql -c "UPDATE identidad.asignacion_rol SET revocada_en = now(), motivo_revocacion = 'ensayo: sin responsables'"
sql -c "INSERT INTO nucleo_financiero.conciliacion_custodia (cuenta_custodia_id, fecha, saldo_dinero_electronico, saldo_custodia, saldo_en_transito, cumple_encaje, estado, ejecutada_en) VALUES ('c0570d1a-0000-4000-8000-000000000001', current_date + 2, 1000, 800, 0, false, 'DESCUADRADA', now() + interval '1 minute')"
alarmas > "$TMP/f6.txt" 2>&1; RC=$?
grep '^\[ALR' "$TMP/f6.txt" | sed 's/^/   /'
[ "$RC" = 4 ] && echo "   OK rc=4 (alarma sin destinatario)" || falla "F6: debia salir 4 y salio $RC"

paso "F7 ALR-68: un acceso de un negocio sin verificar suena, y calla cuando se aplica"
# En su propio registro y mirando solo su regla: no depende de cuantas inyectan las fases anteriores.
sql <<'SQL'
INSERT INTO conversaciones.miembro_socio_chat (socio_comercial_id, usuario_id, rol, activo, version_origen, version_sin_aplicar, actualizado_en)
VALUES (uuid_in(md5('s2:negocio')::cstring), uuid_in(md5('s2:SOPORTE')::cstring), 'VENTAS', false, 1, 2, now());
SQL
: > "$TMP/f7.jsonl"
alarmas --registro "$TMP/f7.jsonl" > "$TMP/f7.txt" 2>&1
grep '^\[ALR-68\]' "$TMP/f7.txt" | sed 's/^/   /'
grep -q '^\[ALR-68\].*DISPARADA' "$TMP/f7.txt" || falla "F7: ALR-68 NO sono"
sql -c "UPDATE conversaciones.miembro_socio_chat SET version_origen = 2, version_sin_aplicar = NULL WHERE usuario_id = uuid_in(md5('s2:SOPORTE')::cstring)"
alarmas --registro "$TMP/f7.jsonl" > "$TMP/f7b.txt" 2>&1
[ "$(grep '"regla": "ALR-68"' "$TMP/f7.jsonl" | grep -c 'alarma_resuelta')" = 1 ] && echo "   OK resuelta" || falla "F7: ALR-68 no se resolvio"

paso "F8 ALR-59: un pago de la empresa que el libro no recibio y otro que espera asiento suenan, y callan al asentarse"
# En su propio registro y mirando solo su regla, como F7. Uno por motivo: NO_LLEGO y EN_ESPERA; el tercero es de hace un minuto y
# todavia esta en plazo. El segundo entra sin su mensaje de Kafka y los asientos sin sus lineas: replica, SOLO en esta sesion.
sql <<'SQL'
INSERT INTO erp.evento_dominio (tipo, agregado, agregado_id, payload, correlation_id, ocurrido_en, estado, publicado_en)
SELECT 'erp.hecho_contable', 'comprobante_erp', p.id, jsonb_build_object('hecho', 'PAGO_REGISTRADO', 'origenTipo', 'PAGO_PROVEEDOR', 'origenId', p.id::text),
       gen_random_uuid(), now() - p.hace, 'PUBLICADO', now()
  FROM (VALUES (uuid_in(md5('s2:pago-1')::cstring), interval '1 hour'), (uuid_in(md5('s2:pago-3')::cstring), interval '1 minute')) p(id, hace);
BEGIN;
SET LOCAL session_replication_role = replica;
INSERT INTO nucleo_financiero.hecho_contable_recibido (hecho, origen_tipo, origen_id, fecha, moneda, conceptos, evento_id, correlacion_id, recibido_en)
VALUES ('PAGO_REGISTRADO', 'PAGO_PROVEEDOR', uuid_in(md5('s2:pago-2')::cstring), current_date, 'BOB', '{"TOTAL": "10.00"}', gen_random_uuid(), gen_random_uuid(), now() - interval '1 hour');
COMMIT;
SQL
: > "$TMP/f8.jsonl"
alarmas --registro "$TMP/f8.jsonl" > "$TMP/f8.txt" 2>&1
grep '^\[ALR-59\]' "$TMP/f8.txt" | sed 's/^/   /'
grep -q '^\[ALR-59\].*DISPARADA' "$TMP/f8.txt" || falla "F8: ALR-59 NO sono"
[ "$(grep '"regla": "ALR-59"' "$TMP/f8.jsonl" | grep -c '"conteo": 2[,}]')" = 1 ] || falla "F8: ALR-59 debia contar DOS: uno que no llego y uno que espera"
sql <<'SQL'
BEGIN;
SET LOCAL session_replication_role = replica;
INSERT INTO nucleo_financiero.hecho_contable_recibido (hecho, origen_tipo, origen_id, fecha, moneda, conceptos, evento_id, correlacion_id)
VALUES ('PAGO_REGISTRADO', 'PAGO_PROVEEDOR', uuid_in(md5('s2:pago-1')::cstring), current_date, 'BOB', '{"TOTAL": "10.00"}', gen_random_uuid(), gen_random_uuid());
INSERT INTO nucleo_financiero.asiento_contable (fecha, glosa, origen_tipo, origen_id, estado)
SELECT now(), 'ensayo sintetico', 'PAGO_PROVEEDOR', id, 'CONFIRMADO' FROM (VALUES (uuid_in(md5('s2:pago-1')::cstring)), (uuid_in(md5('s2:pago-2')::cstring))) p(id);
COMMIT;
SQL
alarmas --registro "$TMP/f8.jsonl" > "$TMP/f8b.txt" 2>&1
[ "$(grep '"regla": "ALR-59"' "$TMP/f8.jsonl" | grep -c 'alarma_resuelta')" = 1 ] && echo "   OK resuelta" || falla "F8: ALR-59 no se resolvio"

paso "REGISTRO DE RESPUESTA (alarmas.jsonl, resumido)"
"$PY" - "$REGISTRO" <<'PY'
import json, sys
for l in open(sys.argv[1], encoding="utf-8"):
    e = json.loads(l)
    if e["tipo"] == "alarma_disparada":
        print(f"   {e['detectada_en'][11:19]} DISPARADA {e['regla']} {e['severidad']:8} conteo={e['conteo']} avisado_a={e['avisado_a_rol']} procedimiento={e['runbook']}")
    else:
        print(f"   {e['resuelta_en'][11:19]} RESUELTA  {e['regla']} duracion={e['duracion_s']} s")
PY
echo "fallas: $FALLAS"
[ "$FALLAS" = 0 ] && echo "ENSAYO DE ALARMAS: PASS" || echo "ENSAYO DE ALARMAS: FAIL"
cp "$REGISTRO" "$TMP/alarmas-final.jsonl" 2>/dev/null
exit $((FALLAS > 0))
