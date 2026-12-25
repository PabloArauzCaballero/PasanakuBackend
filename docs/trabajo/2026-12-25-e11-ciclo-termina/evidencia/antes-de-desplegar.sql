-- Solo lectura. Qué grupos y personas toca el arreglo del ciclo (E11). La corre quien opera la base, antes de desplegar y
-- antes de encender ENTREGAS_COMPLETAR_TURNOS_HABILITADO. Devuelve identificadores y conteos: ningún dato de personas.

-- 1. Entregas confirmadas por el banco cuyo turno no figura cobrado. Es lo que marcaría el completado.
SELECT count(*) AS entregas_sin_marcar, count(DISTINCT e.grupo_id) AS grupos
  FROM entregas.entrega_fondo e JOIN grupos.turno t ON t.id = e.turno_id
 WHERE e.estado = 'ENTREGADA' AND t.estado <> 'COBRADO';

-- 2. Grupos que TERMINARÍAN al encender el completado: todos sus turnos ya se entregaron. Uno por fila.
SELECT g.id AS grupo_id, g.estado, g.num_periodos
  FROM grupos.grupo g
 WHERE g.estado IN ('CONFORMADO', 'ACTIVO', 'EN_CURSO') AND g.num_periodos =
       (SELECT count(DISTINCT e.turno_id) FROM entregas.entrega_fondo e WHERE e.grupo_id = g.id AND e.estado = 'ENTREGADA')
 ORDER BY g.id;

-- 3. Entregas que el completado NO podría aplicar: su período no está abierto. Tiene que dar 0; si no, avisar a E11.
SELECT e.id AS entrega_id, e.grupo_id, p.estado AS estado_del_periodo
  FROM entregas.entrega_fondo e LEFT JOIN grupos.periodo p ON p.id = e.periodo_id
 WHERE e.estado = 'ENTREGADA' AND (p.id IS NULL OR p.estado IN ('PROGRAMADO', 'CANCELADO'));

-- 4. Quien YA COBRÓ y después se retiró, a quien se le calculó una devolución que no corresponde.
SELECT s.id AS solicitud_id, s.estado, s.posicion, s.solicitado_en, max(e.fecha_entrega) AS cobro_en
  FROM grupos.solicitud_retiro s JOIN entregas.entrega_fondo e ON e.beneficiario_participante_id = s.participante_id
 WHERE e.estado = 'ENTREGADA' AND s.posicion = 'ACREEDORA'
 GROUP BY s.id ORDER BY s.solicitado_en;

-- 5. Devoluciones anunciadas que nadie pagó (el pago llega en otro PR). Cuántas y por cuánto, por moneda.
SELECT payload->>'momento' AS momento, payload->>'posicion' AS posicion, payload->>'moneda' AS moneda, count(*),
       sum((payload->>'monto')::numeric) AS total
  FROM grupos.evento_dominio WHERE tipo = 'grupos.retiro_liquidado' GROUP BY 1, 2, 3 ORDER BY 1, 2, 3;

-- 6. De las anteriores, las que salieron «al instante» de un grupo que ya había arrancado: se calcularon mal.
SELECT v.agregado_id AS solicitud_id, v.payload->>'grupoId' AS grupo_id, v.ocurrido_en
  FROM grupos.evento_dominio v
 WHERE v.tipo = 'grupos.retiro_liquidado' AND v.payload->>'momento' = 'INMEDIATO' AND v.payload->>'posicion' = 'ACREEDORA'
   AND EXISTS (SELECT 1 FROM grupos.periodo p WHERE p.grupo_id = (v.payload->>'grupoId')::uuid
                AND p.estado NOT IN ('PROGRAMADO', 'CANCELADO'))
 ORDER BY v.ocurrido_en;
