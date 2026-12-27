-- Consulta previa al esquema (R-TAR-02, R-TAR-03 y R-TAR-08): las filas con las que las reglas nuevas del tarifario no se pueden aplicar, o
-- con las que una version en preaviso no va a poder entrar sin otro aviso.
--   SUSTITUIDA_SIN_FECHA     no dice hasta cuando rigio: `ck_tarifario_sustituido_cerrado` no se puede crear.
--   CONCEPTO_REPETIDO        dos conceptos activos con el mismo hecho y orden: `uq_concepto_tarifa_hecho_orden` no se puede crear.
--   SUSTITUIDA_CON_FUTURO    dice que rige hasta una fecha que no llego: confunde cual fue la ultima que rigio, y la que rige no se podria cerrar.
--   REDONDEO_SIN_CENTAVO     menor que un centavo o no cae en centavos justos: `ck_politica_redondeo_centavo` no se puede crear.
--   AVISO_SIN_PRECIOS        ya se aviso con un preaviso, antes de que se guardaran los precios: si sube, se avisa otra vez. No frena.
--
-- SOLO LECTURA. No corrige nada: la fecha de cierre o cual concepto queda lo decide una persona, mirando que se cobro.
-- Uso, ANTES de aplicar el esquema:  psql -X -v ON_ERROR_STOP=1 -f tarifario_antes_del_esquema.sql
-- Devuelve una fila por caso y, al final, SEGUIR o PARAR.
BEGIN TRANSACTION READ ONLY;
-- Con un rol al que RLS le esconda filas, falla en vez de responder un «seguir» falso.
SET LOCAL row_security = off;

SELECT 'SUSTITUIDA_SIN_FECHA' AS caso, codigo, version, NULL AS detalle
  FROM catalogo.tarifario WHERE estado = 'SUSTITUIDO' AND vigente_hasta IS NULL
UNION ALL
SELECT 'SUSTITUIDA_CON_FUTURO', codigo, version, vigente_hasta::text
  FROM catalogo.tarifario WHERE estado IN ('SUSTITUIDO', 'ARCHIVADO') AND vigente_hasta > now()
UNION ALL
SELECT 'CONCEPTO_REPETIDO', t.codigo, t.version, h.codigo || ' orden ' || c.orden_aplicacion || ': ' || string_agg(c.codigo, ', ' ORDER BY c.codigo)
  FROM tarifas.concepto_tarifa c
  JOIN catalogo.tarifario t ON t.id = c.tarifario_id
  JOIN tarifas.catalogo_hecho_generador h ON h.id = c.hecho_generador_id
 WHERE c.activo
 GROUP BY t.codigo, t.version, h.codigo, c.orden_aplicacion HAVING count(*) > 1
UNION ALL
SELECT 'REDONDEO_SIN_CENTAVO', codigo, NULL, unidad_minima::text
  FROM tarifas.politica_redondeo WHERE unidad_minima < 0.01 OR mod(unidad_minima, 0.01) <> 0
 ORDER BY 1, 2, 3;

-- :ROW_COUNT lo pone psql: cuantas filas dio la consulta de arriba.
\set frenan :ROW_COUNT

SELECT 'AVISO_SIN_PRECIOS' AS caso, t.codigo, t.version, c.fecha_aviso, c.dias_preaviso
  FROM catalogo.tarifario t
  JOIN tarifas.cambio_tarifario c ON c.tarifario_nuevo_id = t.id
 WHERE t.estado = 'EN_PREAVISO' AND c.requiere_preaviso AND c.dias_preaviso > 0 AND c.fecha_aviso IS NOT NULL
   AND to_jsonb(c) ->> 'precios_avisados' IS NULL
 ORDER BY 2, 3;

SELECT CASE WHEN :frenan = 0 THEN 'SEGUIR' ELSE 'PARAR' END AS resultado, :frenan AS frenan;
ROLLBACK;
