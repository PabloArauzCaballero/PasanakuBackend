-- CU-63 (R-GRP-25) · deja un solo freno por votacion cuando `aplicar.sql` encuentra repetidos. Los pasos: frenos-repetidos.md.
-- Sin `-v confirmar=si` muestra que va a pasar y deshace todo; con otro valor, no corre. Con el rol dueno de la base.
-- Pide `-v evidencia=/ruta/archivo`: ahi queda, fila por fila, lo que se quita. El motivo lo escribio una persona: guardarlo con acceso cerrado.
\set ON_ERROR_STOP on
\pset pager off
\if :{?evidencia}
\else
  DO $$ BEGIN RAISE EXCEPTION 'Falta -v evidencia=/ruta/archivo: donde queda lo que se quita'; END $$;
\endif
\if :{?confirmar}
  SELECT :'confirmar' = 'si' AS guardar \gset
  \if :guardar
  \else
    DO $$ BEGIN RAISE EXCEPTION 'confirmar solo admite «si»; para ensayar, sin confirmar'; END $$;
  \endif
\else
  \set guardar false
\endif
BEGIN;
SELECT set_config('app.rol', 'sistema', true) \g /dev/null
-- Nadie escribe un freno mientras se corrige.
LOCK TABLE grupos.freno_acuerdo IN ACCESS EXCLUSIVE MODE;

-- 1 · Queda el primero: es el que detuvo la votacion. Los demas, a la vista y al archivo de evidencia.
CREATE TEMP TABLE freno_de_mas ON COMMIT DROP AS
SELECT f.* FROM (SELECT x.*, row_number() OVER (PARTITION BY acuerdo_id ORDER BY frenado_en, id) AS orden
                   FROM grupos.freno_acuerdo x) f WHERE f.orden > 1;
SELECT f.acuerdo_id, a.estado AS votacion, f.id AS freno_id, f.frenado_en,
       CASE WHEN d.id IS NULL THEN 'QUEDA' ELSE 'SE QUITA' END AS que_pasa
  FROM grupos.freno_acuerdo f JOIN grupos.acuerdo a ON a.id = f.acuerdo_id LEFT JOIN freno_de_mas d ON d.id = f.id
 WHERE f.acuerdo_id IN (SELECT acuerdo_id FROM freno_de_mas) ORDER BY f.acuerdo_id, f.frenado_en, f.id;
\o :evidencia
SELECT now() AS corregido_en, row_to_json(d) AS freno_quitado FROM freno_de_mas d ORDER BY acuerdo_id, frenado_en;
\o

-- 2 · La tabla es de solo agregar. El sello se levanta y se repone dentro de esta transaccion: si algo falla, no se movio.
ALTER TABLE grupos.freno_acuerdo DISABLE TRIGGER tg_freno_acuerdo_append_only;
DELETE FROM grupos.freno_acuerdo f USING freno_de_mas d WHERE d.id = f.id;
ALTER TABLE grupos.freno_acuerdo ENABLE TRIGGER tg_freno_acuerdo_append_only;

-- 3 · Un freno por votacion, ninguna se quedo sin el suyo, y el sello puesto.
DO $$
BEGIN
  IF EXISTS (SELECT 1 FROM grupos.freno_acuerdo GROUP BY acuerdo_id HAVING count(*) > 1)
     OR EXISTS (SELECT 1 FROM freno_de_mas d WHERE NOT EXISTS (SELECT 1 FROM grupos.freno_acuerdo f WHERE f.acuerdo_id = d.acuerdo_id))
     OR NOT EXISTS (SELECT 1 FROM pg_trigger WHERE tgrelid = 'grupos.freno_acuerdo'::regclass
                     AND tgname = 'tg_freno_acuerdo_append_only' AND tgenabled = 'O') THEN
    RAISE EXCEPTION 'La correccion no quedo bien: no se guardo nada';
  END IF;
END $$;
SELECT (SELECT count(*) FROM freno_de_mas) AS frenos_quitados, (SELECT count(*) FROM grupos.freno_acuerdo) AS frenos_que_quedan;

\if :guardar
COMMIT;
\echo Hecho. Ahora, votaciones-repetidas.sql y aplicar.sql.
\else
ROLLBACK;
\echo Era un ensayo: no se guardo nada. Para guardarlo, el mismo comando con -v confirmar=si.
\endif
