-- Precondicion SINTETICA (base desechable): dos restricciones vigentes sobre el expediente de ejemplo sembrado, una por
-- cargo, y una tercera sin expediente, que la pantalla no debe mostrar. Los disparadores se apagan solo en esta sesion.
SET session_replication_role = replica;
INSERT INTO garantia.lista_restriccion_interna (usuario_id, registro_origen_id, motivo, nivel_restriccion, incluido_en)
SELECT r.usuario_id, r.id, 'Precondicion sintetica ' || n, 'LIMITADO', now() - (n || ' hours')::interval
  FROM garantia.registro_incumplimiento r, generate_series(1, 2) n
 WHERE r.codigo_expediente = 'INC-DEMO-0001';
INSERT INTO garantia.lista_restriccion_interna (usuario_id, motivo, nivel_restriccion, incluido_en)
SELECT r.usuario_id, 'Precondicion sintetica sin expediente', 'OBSERVACION', now() - interval '1 hour'
  FROM garantia.registro_incumplimiento r WHERE r.codigo_expediente = 'INC-DEMO-0001';
