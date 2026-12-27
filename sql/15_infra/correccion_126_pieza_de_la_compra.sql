-- Condicion 126 · que se compro: las compras sin pieza toman la que tiene hoy su producto.
-- Generado por scripts/generar_ddl.py — no editar a mano.
--
-- No hay migraciones versionadas (docs/operacion/schema-changes.md): correccion con nombre explicito e
-- idempotente. Solo completa lo que falta; las compras nuevas ya guardan su pieza. Segunda corrida: 0 filas.
-- Lo que se corrigio ANTES de este cambio no quedo guardado en ningun lado: esa compra muestra lo corregido.
-- REVERSA: no hace falta. Sin la pieza, las consultas usan la del producto, como antes.

SET CONSTRAINTS ALL IMMEDIATE;
UPDATE publicidad.compra_a_aliado c
   SET pieza_creativa_id = p.pieza_creativa_id
  FROM publicidad.publicacion_comercial p
 WHERE p.id = c.publicacion_comercial_id AND c.pieza_creativa_id IS NULL;
SET CONSTRAINTS ALL DEFERRED;
