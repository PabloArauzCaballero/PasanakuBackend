-- T1 · retiros pedidos cuyo participante sigue ACTIVO (defecto de CU-65, corregido en #989). SOLO LECTURA.
-- Escrita y probada por la sesion T1 sobre el esquema de 5b391ffd8. Sin nombres, motivos ni importes.
-- Correr con el dueno de la base o con un rol que vea todas las filas. La primera fila lo comprueba.
BEGIN TRANSACTION READ ONLY;
SET LOCAL statement_timeout = '30s';
SELECT set_config('app.rol', 'BACKOFFICE', true) AS rol_de_sesion;

-- 0) Control: si "participantes_visibles" da 0, faltan permisos y el resto NO sirve.
SELECT current_user AS usuario_de_base,
       (SELECT count(*) FROM grupos.participante)     AS participantes_visibles,
       (SELECT count(*) FROM grupos.solicitud_retiro) AS retiros_pedidos;

-- 1) Conteo. "ya_liquidada": el servicio ya emitio el aviso de devolucion (no dice que se pagara). "sin_cupo": activo pero con el cupo liberado.
WITH afectados AS (
  SELECT s.id AS solicitud_id, s.estado AS estado_solicitud, s.solicitado_en,
         p.id AS participante_id, p.grupo_id, g.estado AS estado_grupo,
         NOT EXISTS (SELECT 1 FROM grupos.cupo c WHERE c.participante_id = p.id) AS sin_cupo
    FROM grupos.solicitud_retiro s
    JOIN grupos.participante p ON p.id = s.participante_id
    JOIN grupos.grupo g        ON g.id = p.grupo_id
   WHERE p.estado = 'ACTIVO'
     AND s.estado IN ('PENDIENTE', 'APROBADA')
     AND p.fecha_ingreso <= s.solicitado_en          -- descarta a quien volvio a entrar despues
)
SELECT count(DISTINCT participante_id)                                           AS participantes_afectados,
       count(DISTINCT grupo_id)                                                  AS grupos_afectados,
       count(DISTINCT participante_id) FILTER (WHERE estado_solicitud = 'APROBADA') AS ya_liquidada,
       count(DISTINCT participante_id) FILTER (WHERE sin_cupo)                   AS sin_cupo
  FROM afectados;

-- 2) Detalle, con tope de 500 filas. "pagos_despues": pago acreditado posterior al pedido. "cuotas_abiertas": se le sigue cobrando.
SELECT s.id AS solicitud_id, p.id AS participante_id, p.grupo_id, g.estado AS estado_grupo,
       s.estado AS estado_solicitud, s.solicitado_en::date AS pedido_el,
       NOT EXISTS (SELECT 1 FROM grupos.cupo c WHERE c.participante_id = p.id) AS sin_cupo,
       (SELECT count(*) FROM aportes.pago pg JOIN aportes.obligacion_aporte o ON o.id = pg.obligacion_id
         WHERE o.participante_id = p.id AND pg.estado = 'ACREDITADO' AND pg.fecha_hora_pago > s.solicitado_en) AS pagos_despues,
       (SELECT count(*) FROM aportes.obligacion_aporte o
         WHERE o.participante_id = p.id
           AND o.estado IN ('PENDIENTE', 'PAGADO_PARCIAL', 'VENCIDO', 'EN_MORA', 'REPROGRAMADO')) AS cuotas_abiertas
  FROM grupos.solicitud_retiro s
  JOIN grupos.participante p ON p.id = s.participante_id
  JOIN grupos.grupo g        ON g.id = p.grupo_id
 WHERE p.estado = 'ACTIVO' AND s.estado IN ('PENDIENTE', 'APROBADA') AND p.fecha_ingreso <= s.solicitado_en
 ORDER BY s.solicitado_en, s.id
 LIMIT 500;
ROLLBACK;
