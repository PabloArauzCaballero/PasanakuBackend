#!/usr/bin/env bash
# R1 N-1 · carrera entre la purga de un mensaje y una denuncia ABIERTA, con DOS conexiones reales.
# Datos SINTÉTICOS (usuarios «Prueba Carrera Uno/Dos», teléfonos +5917009998x ficticios), confirmados en
# la base y borrados al final. Uso (PG* en el entorno, base con sql/aplicar.sql aplicado):
#   bash r1-n1-carrera-purga-denuncia.sh            → con el trigger: los dos órdenes tienen que dar PASS
#   MUTANTE=1 bash r1-n1-carrera-purga-denuncia.sh  → sin tg_denuncia_mensaje_bloquea_purga: algún orden da FAIL
# Sale con 0 si todo PASS, 1 si algún FAIL.
set -u
P="psql -v ON_ERROR_STOP=1 -X -q -t -A"
fallas=0

esperar_bloqueo_de() { # espera, por condición, a que la sesión con ese application_name tenga su sentencia en curso
  local app=$1 n=0
  until [ "$($P -c "SELECT count(*) FROM pg_stat_activity WHERE application_name='$app' AND state='active' AND query LIKE '%pg_sleep%'")" = 1 ]; do
    n=$((n+1)); [ $n -gt 2000 ] && { echo "FAIL: la sesión $app nunca quedó abierta"; exit 1; }
  done
}

preparar() {
  $P <<SQL || { echo "FAIL: no se pudo preparar el caso"; exit 1; }
DELETE FROM conversaciones.denuncia_mensaje WHERE mensaje_chat_id IN (SELECT id FROM conversaciones.mensaje_chat WHERE conversacion_id='00000000-0000-4000-8000-0000000c0a01');
DELETE FROM conversaciones.mensaje_chat WHERE conversacion_id='00000000-0000-4000-8000-0000000c0a01';
DELETE FROM conversaciones.conversacion WHERE id='00000000-0000-4000-8000-0000000c0a01';
DELETE FROM identidad.usuario WHERE codigo_publico IN ('PRB-CAR-1','PRB-CAR-2');
INSERT INTO identidad.usuario (id, codigo_publico, nombres, apellidos, telefono_e164, fecha_nacimiento, estado, nivel_kyc, idioma, zona_horaria, fecha_registro) VALUES
 ('00000000-0000-4000-8000-0000000c0b01','PRB-CAR-1','Prueba','Carrera Uno','+59170099981','1990-01-01','ACTIVO','BASICO','es','America/La_Paz',now()),
 ('00000000-0000-4000-8000-0000000c0b02','PRB-CAR-2','Prueba','Carrera Dos','+59170099982','1990-01-01','ACTIVO','BASICO','es','America/La_Paz',now());
INSERT INTO conversaciones.conversacion (id, cliente_id, socio_comercial_id, nombre_socio, estado, ultima_secuencia, ultima_version)
 VALUES ('00000000-0000-4000-8000-0000000c0a01','00000000-0000-4000-8000-0000000c0b01','00000000-0000-4000-8000-0000000c0c01','Socio sintético','ACTIVA',0,0);
INSERT INTO conversaciones.mensaje_chat (id, conversacion_id, secuencia, autor_id, lado, id_cliente, tipo, texto, estado_moderacion, retener_hasta, enviado_en)
 VALUES ('00000000-0000-4000-8000-0000000c0d01','00000000-0000-4000-8000-0000000c0a01',1,'00000000-0000-4000-8000-0000000c0b01','CLIENTE',gen_random_uuid(),'TEXTO','mensaje sintético vencido','VISIBLE',now()-interval '1 day',now()-interval '731 days');
SQL
}

PURGA="UPDATE conversaciones.mensaje_chat SET contenido_purgado_en=now(), texto=NULL WHERE id='00000000-0000-4000-8000-0000000c0d01';"
DENUNCIA="INSERT INTO conversaciones.denuncia_mensaje (mensaje_chat_id, denunciada_por, motivo, estado) VALUES ('00000000-0000-4000-8000-0000000c0d01','00000000-0000-4000-8000-0000000c0b02','FRAUDE','ABIERTA');"

resultado() {
  $P -c "SELECT 'purgado=' || (contenido_purgado_en IS NOT NULL) || ' denuncias_abiertas=' || (SELECT count(*) FROM conversaciones.denuncia_mensaje d WHERE d.mensaje_chat_id=m.id AND d.estado='ABIERTA') FROM conversaciones.mensaje_chat m WHERE id='00000000-0000-4000-8000-0000000c0d01'"
}

veredicto() { # $1 nombre, $2 resultado observado
  # invariante: nunca purgado=true con una denuncia ABIERTA
  if [ -z "$2" ]; then echo "FAIL $1 → sin resultado"; fallas=1
  elif [ "$2" = "purgado=true denuncias_abiertas=1" ]; then echo "FAIL $1 → $2 (evidencia de una disputa abierta purgada)"; fallas=1
  else echo "PASS $1 → $2"; fi
}

# El trigger queda SIEMPRE habilitado al salir, aunque el script se corte (un mutante no se hereda).
habilitar() { $P -c "ALTER TABLE conversaciones.denuncia_mensaje ENABLE TRIGGER tg_denuncia_mensaje_bloquea_purga"; }
trap habilitar EXIT
habilitar
if [ "${MUTANTE:-0}" = 1 ]; then
  $P -c "ALTER TABLE conversaciones.denuncia_mensaje DISABLE TRIGGER tg_denuncia_mensaje_bloquea_purga"
  echo "MUTANTE: tg_denuncia_mensaje_bloquea_purga deshabilitado"
fi

# Orden 1: A abre la purga y la deja abierta; B denuncia mientras A sigue abierta.
preparar
PGAPPNAME=carrera_a $P -c "BEGIN; $PURGA SELECT pg_sleep(3); COMMIT;" > /tmp/carrera_a.out 2>&1 &
esperar_bloqueo_de carrera_a
PGAPPNAME=carrera_b $P -c "$DENUNCIA" > /tmp/carrera_b.out 2>&1; echo "  B (denuncia): $(tr '\n' ' ' < /tmp/carrera_b.out)"
wait; echo "  A (purga):    $(tr '\n' ' ' < /tmp/carrera_a.out)"
veredicto "orden 1 (purga primero, denuncia en paralelo)" "$(resultado)"

# Orden 2: B abre la denuncia y la deja abierta; A purga mientras B sigue abierta.
preparar
PGAPPNAME=carrera_b $P -c "BEGIN; $DENUNCIA SELECT pg_sleep(3); COMMIT;" > /tmp/carrera_b.out 2>&1 &
esperar_bloqueo_de carrera_b
PGAPPNAME=carrera_a $P -c "$PURGA" > /tmp/carrera_a.out 2>&1; echo "  A (purga):    $(tr '\n' ' ' < /tmp/carrera_a.out)"
wait; echo "  B (denuncia): $(tr '\n' ' ' < /tmp/carrera_b.out)"
veredicto "orden 2 (denuncia primero, purga en paralelo)" "$(resultado)"

# Limpieza de los datos sintéticos.
$P <<SQL
DELETE FROM conversaciones.denuncia_mensaje WHERE mensaje_chat_id='00000000-0000-4000-8000-0000000c0d01';
DELETE FROM conversaciones.mensaje_chat WHERE id='00000000-0000-4000-8000-0000000c0d01';
DELETE FROM conversaciones.conversacion WHERE id='00000000-0000-4000-8000-0000000c0a01';
DELETE FROM identidad.usuario WHERE codigo_publico IN ('PRB-CAR-1','PRB-CAR-2');
SQL
echo "restos sintéticos: $($P -c "SELECT count(*) FROM identidad.usuario WHERE codigo_publico LIKE 'PRB-CAR-%'")"
exit $fallas
