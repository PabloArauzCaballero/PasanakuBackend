-- Solo lectura, solo cantidades. Disoluciones, reemplazos y traspasos de cupo ya iniciados o hechos (condiciones 185 y 187).
-- La fila 5 (de E12) son los que una persona revisa antes de pagar ese turno.
SELECT 1 AS n, 'disoluciones iniciadas, sin cerrar' AS que, count(*) AS cuantas FROM garantia.disolucion_anticipada WHERE estado <> 'CERRADA'
UNION ALL SELECT 2, 'reemplazos iniciados, sin terminar', count(*) FROM garantia.reemplazo_participante WHERE estado NOT IN ('EJECUTADO', 'FALLIDO')
UNION ALL SELECT 3, 'votaciones abiertas, o aprobadas sin ejecutar', count(*) FROM grupos.acuerdo
 WHERE estado IN ('ABIERTO', 'APROBADO') AND tipo IN ('DISOLUCION_ANTICIPADA', 'DISOLUCION', 'ADMISION_REEMPLAZO', 'TRASPASO_CUPO')
UNION ALL SELECT 4, 'traspasos de cupo hechos', count(*) FROM grupos.traspaso_cupo WHERE revertido_en IS NULL
UNION ALL SELECT 5, 'traspasos hechos con el turno por cobrar', count(*) FROM grupos.traspaso_cupo c
 WHERE c.revertido_en IS NULL AND EXISTS (SELECT 1 FROM grupos.turno t WHERE t.cupo_id = c.cupo_id AND t.estado NOT IN ('COBRADO', 'ANULADO'))
ORDER BY 1;
