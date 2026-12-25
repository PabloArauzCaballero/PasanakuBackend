-- SOLO LECTURA. Precios nuevos en preaviso cuya fecha de aviso es la de la publicacion: se anotaba al publicar, sin saber si
-- alguien habia recibido el aviso (CU-34, corregido el 2026-12-25).
--   psql -v ON_ERROR_STOP=1 -f tarifarios_con_aviso_sin_constancia.sql
-- Se corre ANTES del despliegue que corrige el preaviso. Cero filas: se sigue.
-- Con alguna fila, decide Cumplimiento por cada una: o hay otra prueba de que se aviso, o se publica de nuevo. No se toca la
-- fecha a mano: el aviso verdadero no la pisa, y ese precio podria entrar sin que la gente lo sepa.
BEGIN TRANSACTION READ ONLY;
SELECT t.id, t.codigo, t.version, c.tipo_cambio, c.dias_preaviso, c.publicado_en, t.vigente_desde
  FROM tarifas.cambio_tarifario c JOIN catalogo.tarifario t ON t.id = c.tarifario_nuevo_id
 WHERE t.estado = 'EN_PREAVISO' AND c.requiere_preaviso AND c.fecha_aviso = c.publicado_en
 ORDER BY t.vigente_desde, t.id;
COMMIT;
