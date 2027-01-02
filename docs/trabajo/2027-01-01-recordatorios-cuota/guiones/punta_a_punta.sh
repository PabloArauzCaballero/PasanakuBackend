#!/usr/bin/env bash
# Recordatorio de cuota contra la pila real (identidad, grupos, aportes, notificaciones; base desechable). Se corre
# despues de despliegue/ensayos/ciclo_central_stack.sh. Enciende las consultas y los recordatorios SOLO en un override
# temporal, con el trabajo cada 20 segundos.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/../../../.."
TMP="${TMPDIR:-/tmp}/ciclo_central"
EXTRA="$TMP/secretos/recordatorios.yml"
sql() { docker exec -i aportaya-postgres psql -U pasanaku -d pasanaku -v ON_ERROR_STOP=1 -tA "$@"; }
sano() { for _ in $(seq 1 60); do [ "$(docker inspect -f '{{.State.Health.Status}}' "aportaya-$1")" = healthy ] && return 0; sleep 3; done; return 1; }
persona() { echo "d1600000-0000-4000-8000-00000000000$1"; }
bandeja() { sql -c "SELECT count(*) FROM notificaciones.bandeja_entrada WHERE usuario_id = '$(persona "$1")'"; }
externos() { sql -c "SELECT count(*) FROM notificaciones.envio_notificacion e JOIN notificaciones.notificacion n ON n.id = e.notificacion_id WHERE n.usuario_id = '$(persona "$1")' AND e.canal <> 'IN_APP'"; }
esperar_aviso() { for _ in $(seq 1 45); do [ "$(bandeja "$1")" -ge 1 ] && return 0; sleep 4; done; return 1; }
exigir() { echo "$1 = $2 (esperado $3)"; [ "$2" = "$3" ]; }
bitacora() { docker logs aportaya-notificaciones 2>&1 | grep -a 'recordatorios' | tail -n "${1:-1}" | sed -E 's/.*(recordatorios[^"}]*).*/\1/'; }

docker stop aportaya-grupos >/dev/null
sql < docs/trabajo/2027-01-01-recordatorios-cuota/guiones/semilla.sql >/dev/null
{
  echo "services:"; echo "  notificaciones:"; echo "    environment:"
  echo '      NOTIFICACIONES_CONSULTAS_HABILITADO: "true"'
  echo '      NOTIFICACIONES_RECORDATORIOS_HABILITADO: "true"'
  echo '      APORTAYA_NOTIFICACIONES_RECORDATORIOS_DE_APORTES_CRON: "*/20 * * * * *"'
  sed -nE 's/^([A-Z_]+)=(.*)$/      \1: "\2"/p' "$TMP/secretos/notificaciones-cuenta-servicio-test.env"
} > "$EXTRA"
chmod 600 "$EXTRA"
docker compose -f despliegue/compose/base.yml -f despliegue/compose/servicios.yml -f "$TMP/secretos/override.yml" -f "$EXTRA" \
  --profile todo --profile base up -d --no-build --no-deps notificaciones >/dev/null 2>&1
sano notificaciones

echo "== 1. grupos caido: no sale nada y la vuelta lo cuenta"
sleep 50
bitacora 1
exigir "avisos con grupos caido" "$(( $(bandeja 1) + $(bandeja 2) + $(bandeja 3) ))" 0

echo "== 2. grupos vuelve: la vuelta siguiente lo manda"
docker start aportaya-grupos >/dev/null; sano grupos
esperar_aviso 1; esperar_aviso 3
sleep 50   # dos vueltas mas: no se duplica
bitacora 1
exigir "persona 1, avisos en la app" "$(bandeja 1)" 1
exigir "persona 1, envios al telefono" "$(externos 1)" 1
exigir "persona 2 (pidio no recibir), avisos en la app" "$(bandeja 2)" 0
exigir "persona 2 (pidio no recibir), envios" "$(externos 2)" 0
exigir "persona 3 (sin telefono), avisos en la app" "$(bandeja 3)" 1
exigir "persona 3 (sin telefono), envios" "$(externos 3)" 0

echo "== 3. aportes caido: la vuelta se corta; al volver sale la cuota nueva, sin repetir las otras"
docker stop aportaya-aportes >/dev/null
sql >/dev/null <<'SQL'
INSERT INTO grupos.periodo (id, grupo_id, numero, fecha_inicio, fecha_limite_pago, fecha_fin_gracia,
    fecha_entrega_prevista, estado, monto_objetivo, cupos_morosos)
SELECT 'd1600000-0000-4000-8000-0000000000bc', 'd1600000-0000-4000-8000-0000000000ac', 1, fecha_inicio,
       fecha_limite_pago, fecha_fin_gracia, fecha_entrega_prevista, estado, monto_objetivo, 0
  FROM grupos.periodo WHERE id = 'd1600000-0000-4000-8000-0000000000bb';
INSERT INTO aportes.obligacion_aporte (id, grupo_id, periodo_id, cupo_id, participante_id, tipo, monto_esperado, moneda,
    monto_pagado, monto_recargo, monto_condonado, monto_cubierto_garantia, estado, fecha_vencimiento, fecha_fin_gracia,
    dias_mora, version)
SELECT 'd1600000-0000-4000-8000-000000000034', 'd1600000-0000-4000-8000-0000000000ac',
       'd1600000-0000-4000-8000-0000000000bc', 'd1600000-0000-4000-8000-000000000024',
       'd1600000-0000-4000-8000-000000000014', tipo, monto_esperado, moneda, 0, 0, 0, 0, 'PENDIENTE', fecha_vencimiento,
       fecha_fin_gracia, 0, 0
  FROM aportes.obligacion_aporte WHERE id = 'd1600000-0000-4000-8000-000000000031';
SQL
sleep 50
bitacora 1
exigir "persona 4 con aportes caido" "$(bandeja 4)" 0
docker start aportaya-aportes >/dev/null; sano aportes
esperar_aviso 4
sleep 25
bitacora 1
exigir "persona 4, avisos en la app" "$(bandeja 4)" 1
exigir "persona 4, envios al telefono" "$(externos 4)" 1
exigir "persona 1 sigue con un solo aviso" "$(bandeja 1)" 1

echo "== 4. ni un aviso repetido en la base"
exigir "claves de aviso repetidas" "$(sql -c "SELECT count(*) - count(DISTINCT clave_deduplicacion) FROM notificaciones.notificacion")" 0
echo "PUNTA A PUNTA OK"
