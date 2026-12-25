-- Solo lectura. Corre ANTES de aplicar el esquema: no usa las columnas nuevas.
--
-- El esquema agrega turno.entrega_id y turno.cobrado_por vacias y no las completa para atras: que entrega pago cada turno viejo no se
-- puede deducir sin adivinar. Por eso todos los turnos ya cobrados quedan sin ese dato. Si nadie se retiro del grupo no importa: no hay
-- nada que repartir. Si alguien se retiro o se retira despues, ese grupo no se reparte solo y lo revisa una persona.
-- Los que importan son los de retirados > 0.
SELECT g.id AS grupo_id, g.estado, count(*) AS turnos_sin_dato,
       (SELECT count(*) FROM grupos.participante p WHERE p.grupo_id = g.id AND p.estado = 'RETIRADO') AS retirados
  FROM grupos.grupo g JOIN grupos.turno t ON t.grupo_id = g.id
 WHERE t.estado = 'COBRADO'
 GROUP BY g.id, g.estado ORDER BY retirados DESC, g.id;
