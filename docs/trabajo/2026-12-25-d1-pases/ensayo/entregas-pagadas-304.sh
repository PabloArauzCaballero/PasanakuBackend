#!/usr/bin/env bash
# Condicion 304: que filas toca al subir el esquema, con entregas sinteticas de todos los casos. PostgreSQL descartable.
#   bash entregas-pagadas-304.sh <commit-de-test> <commit-del-pase>
set -euo pipefail
ANTES=$1; DESPUES=$2; C=d1-304-$$; T=$(mktemp -d /dev/shm/d1-304.XXXX); chmod 755 "$T"; trap 'docker stop -t 1 "$C" >/dev/null 2>&1 || true' EXIT
for v in antes:$ANTES despues:$DESPUES; do mkdir "$T/${v%%:*}"; git -C "$(git rev-parse --show-toplevel)" archive "${v#*:}" sql despliegue/aplicar-esquema.sh | tar -x -C "$T/${v%%:*}"; done
cp "$(dirname "$0")/../consultas/entregas-pagadas-sin-datos.sql" "$T/consulta.sql"; chmod -R a+rX "$T"
docker run -d --rm --name "$C" --tmpfs /var/lib/postgresql/data -v "$T:/t:ro" -e POSTGRES_USER=pasanaku -e POSTGRES_PASSWORD=ensayo -e POSTGRES_DB=pasanaku postgres:16 -c fsync=off >/dev/null
until docker exec "$C" psql -h 127.0.0.1 -U pasanaku -tAc 'select 1' >/dev/null 2>&1; do sleep 1; done
q() { docker exec -i "$C" psql -U pasanaku -d pasanaku -X -v ON_ERROR_STOP=1 -qtA "$@"; }
esquema() { docker exec -e PGUSER=pasanaku -e PGPASSWORD=ensayo "$C" bash -c "ln -sfn /t/$1/sql /sql && PGHOST=127.0.0.1 PGDATABASE=pasanaku ROLES_CLAVE=ensayo bash /t/$1/despliegue/aplicar-esquema.sh" 2>&1; }
esquema antes >/dev/null
q -c "ALTER DATABASE pasanaku SET app.entorno='dev'"; docker exec "$C" sh -c 'cd /t/antes/sql && psql -U pasanaku -d pasanaku -v ON_ERROR_STOP=1 -q -f 61_dev/sembrar_dev.sql' >/dev/null 2>&1; q -c 'ALTER DATABASE pasanaku RESET app.entorno'
q <<'S'
SET session_replication_role = replica;  -- cada caso cuelga del grupo de la semilla de desarrollo
CREATE TABLE public.semilla AS SELECT e.*, o.proveedor_id, o.cuenta_destino_id AS cuenta FROM entregas.entrega_fondo e JOIN entregas.orden_desembolso o ON o.entrega_id = e.id LIMIT 1;
CREATE TABLE public.caso (id uuid, nombre text, toca boolean);
CREATE FUNCTION public.caso(n int, nombre text, toca boolean, est text, f timestamptz, m numeric, est_o text, acr timestamptz, mon_o text DEFAULT 'BOB') RETURNS void LANGUAGE plpgsql AS $$
DECLARE e uuid := md5('304-' || n)::uuid;
BEGIN
  INSERT INTO public.caso VALUES (e, nombre, toca);
  -- un periodo y un turno por caso: la base admite una sola entrega por cada uno
  INSERT INTO grupos.periodo SELECT (jsonb_populate_record(p, jsonb_build_object('id', md5('p304-' || n)::uuid, 'numero', 100 + n))).* FROM grupos.periodo p JOIN public.semilla x ON x.periodo_id = p.id;
  INSERT INTO grupos.turno SELECT (jsonb_populate_record(t, jsonb_build_object('id', md5('t304-' || n)::uuid, 'periodo_id', md5('p304-' || n)::uuid, 'orden_asignado', 100 + n))).* FROM grupos.turno t JOIN public.semilla x ON x.turno_id = t.id;
  INSERT INTO entregas.entrega_fondo (id, grupo_id, periodo_id, turno_id, cupo_id, beneficiario_participante_id, monto_bolsa_bruto, total_deducciones, monto_neto_a_entregar, monto_efectivamente_entregado, moneda, estado, metodo_desembolso, fecha_programada, fecha_entrega)
  SELECT e, x.grupo_id, md5('p304-' || n)::uuid, md5('t304-' || n)::uuid, x.cupo_id, x.beneficiario_participante_id, 1000, 50, 950, m, 'BOB', est, 'ACH_INTERBANCARIA', '2026-12-01', f FROM public.semilla x;
  IF est_o IS NOT NULL THEN
    INSERT INTO entregas.orden_desembolso (entrega_id, proveedor_id, cuenta_destino_id, monto, moneda, estado, glosa, clave_idempotencia, acreditada_en, referencia_proveedor)
    SELECT e, x.proveedor_id, x.cuenta, 950, mon_o, est_o, 'sintetica', 's304-' || n, acr, 'ref-304-' || n FROM public.semilla x;
  END IF;
END $$;
SELECT public.caso(1, 'correcto: ENTREGADA, sin datos, orden acreditada', true, 'ENTREGADA', NULL, 0, 'ACREDITADA', '2026-12-02 10:00-04');
SELECT public.caso(2, 'correcto: CONFIRMADA, sin datos, orden acreditada', true, 'CONFIRMADA', NULL, 0, 'ACREDITADA', '2026-12-03 23:59:59-04');
SELECT public.caso(3, 'limite: ya tiene fecha y monto', false, 'ENTREGADA', '2026-12-02 10:00-04', 950, 'ACREDITADA', '2026-12-05 10:00-04');
SELECT public.caso(4, 'limite: tiene solo la fecha', false, 'ENTREGADA', '2026-12-02 10:00-04', 0, 'ACREDITADA', '2026-12-05 10:00-04');
SELECT public.caso(5, 'limite: tiene solo el monto', false, 'ENTREGADA', NULL, 950, 'ACREDITADA', '2026-12-05 10:00-04');
SELECT public.caso(6, 'limite: AUTORIZADA con orden acreditada', false, 'AUTORIZADA', NULL, 0, 'ACREDITADA', '2026-12-05 10:00-04');
SELECT public.caso(7, 'invalido: ENTREGADA sin ninguna orden', false, 'ENTREGADA', NULL, 0, NULL, NULL);
SELECT public.caso(8, 'invalido: orden rechazada', false, 'ENTREGADA', NULL, 0, 'RECHAZADA', '2026-12-05 10:00-04');
SELECT public.caso(9, 'invalido: orden en otra moneda', false, 'ENTREGADA', NULL, 0, 'ACREDITADA', '2026-12-05 10:00-04', 'USD');
SELECT public.caso(10, 'no pagada: en proceso, orden en proceso', false, 'EN_PROCESO_DESEMBOLSO', NULL, 0, 'EN_PROCESO', NULL);
SELECT public.caso(11, 'no pagada: REVERSADA con orden acreditada', false, 'REVERSADA', NULL, 0, 'ACREDITADA', '2026-12-05 10:00-04');
CREATE TABLE public.antes AS SELECT * FROM entregas.entrega_fondo;
CREATE TABLE public.ordenes AS SELECT * FROM entregas.orden_desembolso;
CREATE FUNCTION public.libro() RETURNS text LANGUAGE sql AS $$ SELECT (SELECT count(*) FROM nucleo_financiero.asiento_contable) || '/' || (SELECT count(*) FROM nucleo_financiero.movimiento_contable) || '/' || (SELECT count(*) FROM nucleo_financiero.movimiento_billetera) $$;
S
L=$(q -c 'select public.libro()')
echo "== consulta previa, antes del pase"; q -F' | ' -f /t/consulta.sql | tee "$T.previa"
for n in 1 2; do echo "== pasada $n"; esquema despues > "$T.log" || { grep ERROR "$T.log"; exit 1; }; grep -o 'Condicion 304:.*' "$T.log"
q > "$T.p$n" -c 'select md5(string_agg(e::text, chr(10) order by id)) from entregas.entrega_fondo e'; done
q -F' | ' <<'S'
SELECT CASE WHEN toco = c.toca AND resto THEN 'BIEN' ELSE 'MAL' END, nombre, CASE WHEN toco THEN 'completada' ELSE 'igual' END
  FROM public.caso c JOIN public.antes a USING (id) JOIN entregas.entrega_fondo d USING (id)
 CROSS JOIN LATERAL (SELECT (a.fecha_entrega, a.monto_efectivamente_entregado) IS DISTINCT FROM (d.fecha_entrega, d.monto_efectivamente_entregado) AS toco,
   to_jsonb(a) - 'fecha_entrega' - 'monto_efectivamente_entregado' = to_jsonb(d) - 'fecha_entrega' - 'monto_efectivamente_entregado'
   AND (NOT c.toca OR EXISTS (SELECT 1 FROM entregas.orden_desembolso o WHERE o.entrega_id = d.id AND o.monto = d.monto_efectivamente_entregado AND o.acreditada_en = d.fecha_entrega)) AS resto) x
 ORDER BY nombre;
SELECT CASE WHEN NOT EXISTS (TABLE public.ordenes EXCEPT TABLE entregas.orden_desembolso) THEN 'BIEN' ELSE 'MAL' END, 'ninguna orden cambia';
S
cmp -s "$T.p1" "$T.p2" && echo "BIEN | la segunda pasada no cambia nada" || echo "MAL | la segunda pasada cambia filas"
[ "$L" = "$(q -c 'select public.libro()')" ] && echo "BIEN | asientos y movimientos, los mismos ($L)" || echo "MAL | cambio el libro"
