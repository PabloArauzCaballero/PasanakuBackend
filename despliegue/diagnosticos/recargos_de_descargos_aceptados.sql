-- SOLO LECTURA. Recargos por mora de personas a las que YA les aceptaron el descargo o la apelacion por ese atraso (condicion 261).
--   psql "$BD" -X -v ON_ERROR_STOP=1 -f despliegue/diagnosticos/recargos_de_descargos_aceptados.sql
-- ANTES de actualizar dice cuantos va a tratar el despliegue, solo: garantia los publica en los primeros diez minutos y aportes los
-- aplica. Da cantidades y suma por moneda: ni personas ni identificadores.
--
--   SE_ANULA         impago: deja de deberse, sin mover plata (generar el recargo no deja asiento)
--   PARA_TESORERIA   pagado, entero o en parte: queda en Operacion > Pagos sin aplicar > Recargos por devolver. La suma es lo
--                    pagado que todavia no volvio
--   ESPERA_UN_PAGO   tiene un pago con saldo sin debitar: se resuelve solo cuando ese pago termina
--
-- DESPUES (a los 15 minutos): SE_ANULA y ESPERA_UN_PAGO en cero filas, y PARA_TESORERIA igual a lo que muestra la pantalla. Si
-- SE_ANULA sigue con filas, el aviso no llego: mirar Sistemas > Eventos (garantia.atraso_desestimado) y reprocesar; repetirlo no
-- hace el efecto dos veces. PARA_TESORERIA baja a medida que se devuelven.
-- row_security = off hace FALLAR la consulta si el rol no ve todas las filas, en vez de contar de menos en silencio.
\set ON_ERROR_STOP on
BEGIN TRANSACTION READ ONLY;
SET LOCAL row_security = off;
SET LOCAL statement_timeout = '60s';

WITH a_favor AS (
  SELECT DISTINCT r.obligacion_id
    FROM garantia.registro_incumplimiento r
   WHERE r.tipo IN ('APORTE_ATRASADO', 'APORTE_IMPAGO', 'APORTE_PARCIAL')
     AND (EXISTS (SELECT 1 FROM garantia.descargo_participante d WHERE d.registro_id = r.id AND d.estado = 'ACEPTADO')
          OR EXISTS (SELECT 1 FROM garantia.sancion s JOIN garantia.apelacion_sancion a ON a.sancion_id = s.id
                      WHERE s.registro_id = r.id AND a.estado = 'ACEPTADA'))
), pagos AS (
  SELECT p.obligacion_id, p.monto,
         COALESCE((SELECT h.estado_nuevo FROM aportes.historial_estado_pago h
                    WHERE h.pago_id = p.id ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1), p.estado) AS estado,
         COALESCE((SELECT sum(b.monto) FROM aportes.reembolso b
                    WHERE b.pago_id = p.id
                      AND COALESCE((SELECT h.estado_nuevo FROM aportes.historial_estado_reembolso h
                                     WHERE h.reembolso_id = b.id ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1), b.estado)
                          = 'EJECUTADO'), 0) AS devuelto
    FROM aportes.pago p
), recargos AS (
  SELECT o.moneda, o.estado, o.saldo_pendiente,
         EXISTS (SELECT 1 FROM pagos p WHERE p.obligacion_id = o.id AND p.estado = 'EN_PROCESO') AS espera,
         COALESCE((SELECT sum(p.monto - p.devuelto) FROM pagos p
                    WHERE p.obligacion_id = o.id AND p.estado IN ('ACREDITADO', 'CONCILIADO')), 0) AS por_devolver
    FROM aportes.obligacion_aporte o
    JOIN a_favor f ON f.obligacion_id = o.obligacion_origen_id
   WHERE o.tipo = 'RECARGO_MORA'
), filas AS (
  SELECT 'PARA_TESORERIA' AS que_pasa, moneda, por_devolver AS importe FROM recargos WHERE por_devolver > 0
  UNION ALL
  SELECT CASE WHEN espera THEN 'ESPERA_UN_PAGO' ELSE 'SE_ANULA' END, moneda, saldo_pendiente FROM recargos
   WHERE saldo_pendiente > 0 AND estado NOT IN ('ANULADO', 'CONDONADO', 'EXONERADO', 'PAGADO', 'CUBIERTO_POR_GARANTIA')
)
SELECT que_pasa, moneda, count(*) AS recargos, sum(importe) AS suma FROM filas GROUP BY 1, 2 ORDER BY 1, 2;

ROLLBACK;
