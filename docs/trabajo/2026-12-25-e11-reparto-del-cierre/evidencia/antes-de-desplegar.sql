-- Solo lectura. Turnos cobrados de los que no se sabe con que entrega: si alguien se retira de esos grupos, al terminar no se reparte solo.
SELECT g.id AS grupo_id, g.estado, count(*) AS turnos_sin_dato,
       (SELECT count(*) FROM grupos.participante p WHERE p.grupo_id = g.id AND p.estado = 'RETIRADO') AS retirados
  FROM grupos.grupo g JOIN grupos.turno t ON t.grupo_id = g.id
 WHERE t.estado = 'COBRADO' AND (t.entrega_id IS NULL OR t.cobrado_por IS NULL)
 GROUP BY g.id, g.estado ORDER BY retirados DESC, g.id;
