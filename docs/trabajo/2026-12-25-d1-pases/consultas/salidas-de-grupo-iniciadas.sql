-- Solo lectura, solo cantidades. Disoluciones, reemplazos y traspasos de cupo ya iniciados o hechos (condiciones 185 y 187).
-- Estados revisados por E12. Sirve antes y despues del pase: lo cancelado despues deja de contarse.
SELECT 1 AS n, 'disoluciones en curso' AS que, count(*) AS cuantas FROM garantia.disolucion_anticipada WHERE estado IN ('INICIADA', 'CALCULADA')
UNION ALL SELECT 2, 'disoluciones hechas (revision a mano)', count(*) FROM garantia.disolucion_anticipada WHERE estado IN ('EJECUTADA', 'CERRADA')
UNION ALL SELECT 3, 'reemplazos en curso', count(*) FROM garantia.reemplazo_participante WHERE estado IN ('BUSCANDO', 'PROPUESTO', 'APROBADO')
UNION ALL SELECT 4, 'votaciones de disolucion abiertas', count(*) FROM grupos.acuerdo WHERE tipo = 'DISOLUCION_ANTICIPADA' AND estado = 'ABIERTO'
UNION ALL SELECT 5, 'votaciones de disolucion aprobadas, sin disolucion en el grupo', count(*) FROM grupos.acuerdo a
 WHERE a.tipo = 'DISOLUCION_ANTICIPADA' AND a.estado = 'APROBADO' AND NOT EXISTS (SELECT 1 FROM garantia.disolucion_anticipada d WHERE d.grupo_id = a.grupo_id)
UNION ALL SELECT 6, 'votaciones de traspaso abiertas', count(*) FROM grupos.acuerdo WHERE tipo = 'ADMISION_REEMPLAZO' AND estado = 'ABIERTO'
UNION ALL SELECT 7, 'votaciones de traspaso aprobadas, sin ejecutar', count(*) FROM grupos.acuerdo WHERE tipo = 'ADMISION_REEMPLAZO' AND estado = 'APROBADO'
UNION ALL SELECT 8, 'traspasos hechos', count(*) FROM grupos.traspaso_cupo WHERE revertido_en IS NULL
UNION ALL SELECT 9, 'traspasos hechos con el turno por cobrar (revision a mano)', count(*) FROM grupos.traspaso_cupo c
 WHERE c.revertido_en IS NULL AND EXISTS (SELECT 1 FROM grupos.turno t WHERE t.cupo_id = c.cupo_id AND t.estado NOT IN ('COBRADO', 'ANULADO'))
ORDER BY 1;
