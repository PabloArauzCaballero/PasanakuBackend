-- Cargar o corregir los precios de una version EN_PREAVISO, o que quedo en BORRADOR (CU-34). Los pasos y cada dato: corregir-tarifario-en-preaviso.md.
-- Sin `-v confirmar=si` muestra que va a pasar y deshace todo; con otro valor, no corre. Con el rol dueno de la base.
\set ON_ERROR_STOP on
\if :{?aprobado_por}
\else
\set aprobado_por ''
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
-- Si el archivo de cambios trae un COMMIT, este pendiente lo hace fallar: no se guarda nada a medias.
CREATE TEMP TABLE tarifario_cambio (id INT PRIMARY KEY) ON COMMIT DROP;
CREATE TEMP TABLE tarifario_pendiente (cambio_sin_begin_ni_commit INT REFERENCES tarifario_cambio DEFERRABLE INITIALLY DEFERRED) ON COMMIT DROP;
INSERT INTO tarifario_pendiente VALUES (1);
SELECT pg_current_xact_id()::text AS transaccion \gset
SELECT set_config('tarifario.version', :'version', true) AS version, set_config('tarifario.tipo', :'tipo', true) AS tipo,
       set_config('tarifario.dias', :'dias', true) AS dias, set_config('tarifario.acta', :'acta', true) AS acta,
       set_config('tarifario.url', :'url', true) AS url, set_config('tarifario.hash', :'hash', true) AS hash,
       set_config('tarifario.canal', :'canal', true) AS canal, set_config('tarifario.notificados', :'notificados', true) AS notificados,
       set_config('tarifario.aprobado_por', :'aprobado_por', true) AS aprobado_por;

-- 1 · La version vuelve a BORRADOR y pierde su aviso. Si no hay una EN_PREAVISO o en BORRADOR con ese numero, corta aca.
DO $$
BEGIN
  IF current_setting('tarifario.acta') = '' OR current_setting('tarifario.url') !~ '^https://' OR current_setting('tarifario.hash') !~ '^[0-9a-f]{64}$' THEN
    RAISE EXCEPTION 'Faltan el acta, el enlace https:// al documento publicado o su huella SHA-256 (64 caracteres en minúscula)';
  END IF;
  UPDATE catalogo.tarifario SET estado = 'BORRADOR'
   WHERE codigo = 'GENERAL' AND version = current_setting('tarifario.version')::int AND estado IN ('EN_PREAVISO', 'BORRADOR');
  IF NOT FOUND THEN
    RAISE EXCEPTION 'No hay una versión % de GENERAL en preaviso ni en borrador: no se cambió nada', current_setting('tarifario.version');
  END IF;
  UPDATE tarifas.cambio_tarifario c SET fecha_aviso = NULL
    FROM catalogo.tarifario t
   WHERE t.id = c.tarifario_nuevo_id AND t.codigo = 'GENERAL' AND t.version = current_setting('tarifario.version')::int
     AND c.fecha_aviso IS NOT NULL;
END $$;
SELECT id AS nueva FROM catalogo.tarifario WHERE codigo = 'GENERAL' AND version = :version \gset

-- 2 · Los precios que dice el acta. El archivo usa :'nueva' como tarifario_id y no lleva BEGIN, COMMIT ni ROLLBACK.
\i :cambios
\set ON_ERROR_STOP on
SELECT COALESCE(pg_current_xact_id_if_assigned()::text, '') = :'transaccion' AS misma \gset
\if :misma
\else
  DO $$ BEGIN RAISE EXCEPTION 'El archivo de cambios cortó la transacción: sáquele BEGIN, COMMIT y ROLLBACK'; END $$;
\endif
DELETE FROM tarifario_pendiente;

-- 3 · El tipo, los dias y los datos del documento nuevo. Un INCREMENTO o un NUEVO_CONCEPTO lleva preaviso; los otros dos, no.
DO $$
DECLARE v_id UUID; v_tipo TEXT := current_setting('tarifario.tipo'); v_dias INT := current_setting('tarifario.dias')::int; v_aviso BOOLEAN;
BEGIN
  v_aviso := v_tipo IN ('INCREMENTO', 'NUEVO_CONCEPTO');
  IF (v_aviso AND v_dias NOT BETWEEN 1 AND 90) OR (NOT v_aviso AND v_dias <> 0) THEN
    RAISE EXCEPTION '% lleva % días de preaviso, no %', v_tipo, CASE WHEN v_aviso THEN 'de 1 a 90' ELSE '0' END, v_dias;
  END IF;
  UPDATE catalogo.tarifario
     SET acta_aprobacion = current_setting('tarifario.acta'), url_publicacion = current_setting('tarifario.url'),
         hash_documento = current_setting('tarifario.hash'), publicado_en = now(), dias_preaviso = v_dias,
         aprobado_por = COALESCE(NULLIF(current_setting('tarifario.aprobado_por'), '')::uuid, aprobado_por),
         vigente_desde = now() + make_interval(days => v_dias)
   WHERE codigo = 'GENERAL' AND version = current_setting('tarifario.version')::int RETURNING id INTO v_id;
  UPDATE tarifas.cambio_tarifario
     SET tipo_cambio = v_tipo, requiere_preaviso = v_aviso, dias_preaviso = v_dias, publicado_en = now(),
         canal_aviso = current_setting('tarifario.canal'), usuarios_notificados = current_setting('tarifario.notificados')::int,
         aprobado_por = COALESCE(NULLIF(current_setting('tarifario.aprobado_por'), '')::uuid, aprobado_por)
   WHERE tarifario_nuevo_id = v_id;
  IF NOT FOUND THEN RAISE EXCEPTION 'Esa versión no tiene expediente de cambio: se publica desde el backoffice'; END IF;
END $$;

-- 4 · Que va a pasar. Corta si a la version le falta un precio que hoy existe, o si sube y no lleva preaviso.
SELECT c.codigo AS concepto, h.codigo AS hecho, c.metodo_calculo AS metodo, c.valor_fijo AS fijo, c.valor_porcentual AS porcentual, c.monto_minimo AS minimo,
       c.monto_maximo AS maximo, r.orden AS tramo, r.monto_base_desde AS desde, r.monto_base_hasta AS hasta, r.valor_fijo AS fijo_del_tramo,
       r.valor_porcentual AS porcentual_del_tramo
  FROM tarifas.concepto_tarifa c JOIN tarifas.catalogo_hecho_generador h ON h.id = c.hecho_generador_id
  LEFT JOIN tarifas.regla_tarifa r ON r.concepto_tarifa_id = c.id
 WHERE c.tarifario_id = :'nueva' AND c.activo ORDER BY h.codigo, c.orden_aplicacion, r.orden;
DO $$
DECLARE v_nueva RECORD; v_rige UUID; v_sube BOOLEAN; v_pierde TEXT;
BEGIN
  SELECT id, dias_preaviso INTO v_nueva FROM catalogo.tarifario WHERE codigo = 'GENERAL' AND version = current_setting('tarifario.version')::int;
  SELECT id INTO STRICT v_rige FROM catalogo.tarifario WHERE codigo = 'GENERAL' AND estado = 'VIGENTE';
  SELECT string_agg(h.codigo, ', ' ORDER BY h.codigo) INTO v_pierde
    FROM tarifas.fn_tar_sin_precio(tarifas.fn_tar_foto(v_rige), tarifas.fn_tar_foto(v_nueva.id), now()) AS p (hecho)
    JOIN tarifas.catalogo_hecho_generador h ON h.id = p.hecho AND h.activo;
  IF v_pierde IS NOT NULL THEN RAISE EXCEPTION 'A la versión le falta precio, para algún importe, en: %', v_pierde; END IF;
  v_sube := tarifas.fn_tar_sube_precio(tarifas.fn_tar_foto(v_rige), tarifas.fn_tar_foto(v_nueva.id), now());
  IF v_sube AND v_nueva.dias_preaviso = 0 THEN RAISE EXCEPTION 'La versión cobra más que la que rige: va como INCREMENTO, con su preaviso'; END IF;
  RAISE NOTICE '%', CASE WHEN v_sube THEN 'La versión cobra más que la que rige' ELSE 'La versión no cobra más que la que rige' END;
END $$;

-- 5 · El aviso: la base guarda esta hora y estos precios, y desde aca no se editan.
UPDATE tarifas.cambio_tarifario SET fecha_aviso = now() WHERE tarifario_nuevo_id = :'nueva';
UPDATE catalogo.tarifario SET estado = 'EN_PREAVISO' WHERE id = :'nueva' AND estado = 'BORRADOR';
SELECT t.codigo, t.version, t.estado, c.tipo_cambio, c.dias_preaviso, c.fecha_aviso, t.vigente_desde, t.acta_aprobacion, t.url_publicacion,
       c.precios_avisados IS NOT NULL AS precios_guardados
  FROM catalogo.tarifario t JOIN tarifas.cambio_tarifario c ON c.tarifario_nuevo_id = t.id WHERE t.id = :'nueva';

\if :guardar
COMMIT;
\echo Hecho.
\else
ROLLBACK;
\echo Era un ensayo: no se guardo nada. Para guardarlo, el mismo comando con -v confirmar=si.
\endif
