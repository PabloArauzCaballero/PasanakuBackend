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

-- 5. Devoluciones de retiro anunciadas que nadie pagó (el pago llega en otro PR). Una por fila.
SELECT v.agregado_id AS solicitud_id, v.payload->>'grupoId' AS grupo_id, v.payload->>'momento' AS momento,
       v.payload->>'posicion' AS posicion, v.ocurrido_en
  FROM grupos.evento_dominio v
 WHERE v.tipo = 'grupos.retiro_liquidado' AND (v.payload->>'monto')::numeric > 0 ORDER BY v.ocurrido_en;

-- 6. De las anteriores, las que salieron «al instante» de un grupo que ya había arrancado: se calcularon mal.
SELECT v.agregado_id AS solicitud_id, v.payload->>'grupoId' AS grupo_id, v.ocurrido_en
  FROM grupos.evento_dominio v
 WHERE v.tipo = 'grupos.retiro_liquidado' AND v.payload->>'momento' = 'INMEDIATO' AND v.payload->>'posicion' = 'ACREEDORA'
   AND EXISTS (SELECT 1 FROM grupos.periodo p WHERE p.grupo_id = (v.payload->>'grupoId')::uuid
                AND p.estado NOT IN ('PROGRAMADO', 'CANCELADO'))
 ORDER BY v.ocurrido_en;

-- 7. Quien YA COBRÓ, sigue activo en un grupo sin terminar y hoy podría retirarse como si no hubiera cobrado.
SELECT e.beneficiario_participante_id AS participante_id, e.grupo_id
  FROM entregas.entrega_fondo e JOIN grupos.participante p ON p.id = e.beneficiario_participante_id
  JOIN grupos.grupo g ON g.id = e.grupo_id JOIN grupos.turno t ON t.id = e.turno_id
 WHERE e.estado = 'ENTREGADA' AND t.estado <> 'COBRADO' AND p.estado = 'ACTIVO'
   AND g.estado IN ('CONFORMADO', 'ACTIVO', 'EN_CURSO') ORDER BY 2, 1;

-- 8. Personas retiradas con cuotas vivas de períodos que vencieron DESPUÉS de irse (lo corrige el PR de aportes).
SELECT o.participante_id, o.grupo_id, count(*) AS cuotas_vivas, count(*) FILTER (WHERE o.estado IN ('VENCIDO', 'EN_MORA')) AS en_mora
  FROM aportes.obligacion_aporte o JOIN grupos.participante p ON p.id = o.participante_id
 WHERE p.estado = 'RETIRADO' AND o.tipo = 'APORTE_PERIODICO' AND o.estado NOT IN ('PAGADO', 'ANULADO')
   AND o.fecha_vencimiento > p.fecha_salida::date GROUP BY 1, 2 ORDER BY 2, 1;

-- 9. Turnos YA ENTREGADOS cuyo dueño después se fue: el cierre los daría por «sin dueño» (turno ANULADO, período CERRADO)
-- hasta que llegue el aviso del completado. Si da filas, desplegar con el cierre detenido (ver «Para desplegar»).
SELECT t.id AS turno_id, t.grupo_id, t.periodo_id
  FROM grupos.turno t JOIN grupos.cupo c ON c.id = t.cupo_id JOIN entregas.entrega_fondo e ON e.turno_id = t.id
 WHERE e.estado = 'ENTREGADA' AND t.estado <> 'COBRADO' AND c.estado = 'LIBRE' ORDER BY 2, 1;

-- 10. Entregas SIN TERMINAR a nombre de quien ya no es dueño del turno: el código nuevo no las ordena. Las que tengan una
-- orden viva hay que mirarlas antes de que el banco las confirme.
SELECT e.id AS entrega_id, e.grupo_id, e.estado, o.id AS orden_id, o.estado AS estado_de_la_orden
  FROM entregas.entrega_fondo e JOIN grupos.participante p ON p.id = e.beneficiario_participante_id
  LEFT JOIN entregas.orden_desembolso o ON o.entrega_id = e.id
 WHERE e.estado <> 'ENTREGADA' AND p.estado IN ('RETIRADO', 'EXPULSADO', 'REEMPLAZADO') ORDER BY 2, 1;
