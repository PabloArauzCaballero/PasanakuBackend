-- CU-134 (regla 91.4) · casos abiertos cuyo plazo se guardo antes de contar solo dias habiles de Bolivia. SOLO LECTURA.
--
-- Hasta esta version el plazo contaba sabado y domingo y cerraba en hora UTC: quedo mas corto de lo que corresponde. El plazo
-- guardado no se recalcula solo. Correr UNA vez despues de desplegarla; las filas las revisa Cumplimiento, a mano, antes de
-- decidir o de dar por firme cualquiera de esos casos. Sin filas, no hay nada que hacer.
--
-- Uso:   psql -X -v ON_ERROR_STOP=1 -f docs/operacion/medidas-con-plazo-anterior.sql
-- Rol:   el administrador de la base, o `svc_identidad` (declara `app.rol = sistema` solo en esta transaccion).
-- Salida: identificadores internos, estado y fechas. Ni nombres, ni causal, ni motivo.
--
-- Como se reconoce: el plazo nuevo vence siempre a las 23:59:59 de La Paz de un dia de semana.
\pset pager off
BEGIN TRANSACTION READ ONLY;
SELECT set_config('app.rol', 'sistema', true) \g /dev/null

SELECT e.id AS expediente_id, e.estado, p.plazo, p.empezo_en, p.vence_en
  FROM identidad.expediente_medida_cuenta e
 CROSS JOIN LATERAL (VALUES
       ('DESCARGO', e.notificada_en, e.fecha_limite_descargo),
       ('APELACION', e.decidida_en, e.fecha_limite_apelacion)) AS p (plazo, empezo_en, vence_en)
 WHERE e.cerrada_en IS NULL
   AND p.vence_en IS NOT NULL
   AND ((p.vence_en AT TIME ZONE 'America/La_Paz')::time <> TIME '23:59:59'
        OR extract(isodow FROM p.vence_en AT TIME ZONE 'America/La_Paz') > 5
        OR (SELECT count(*) FROM generate_series(
                   (p.empezo_en AT TIME ZONE 'America/La_Paz')::date + 1,
                   (p.vence_en AT TIME ZONE 'America/La_Paz')::date, interval '1 day') AS dia
             WHERE extract(isodow FROM dia) < 6)
           < (SELECT CASE p.plazo WHEN 'DESCARGO' THEN t.plazo_descargo_dias_habiles ELSE t.plazo_apelacion_dias_habiles END
                FROM identidad.politica_medida_cuenta t WHERE t.id = e.politica_medida_cuenta_id))
 ORDER BY p.vence_en, e.id;

ROLLBACK;
